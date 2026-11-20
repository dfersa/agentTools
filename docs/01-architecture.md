# 架构设计

## 1. 总览

```
┌──────────────┐   REST /api/*    ┌─────────────────────────────┐
│  Vue 3 前端   │ ───────────────▶ │  Spring Boot 后端 (8700)      │
│  (5173 dev)  │ ◀─────────────── │                             │
└──────┬───────┘   JSON 响应       │  Controller → Service ──┐   │
       │                          │           ▲              │   │
       │  WebSocket /ws/dispatch  │           │              ▼   │
       │ ◀═══════════════════════ │  WsHandler ◀── StreamTailer │
       │  实时 stdout/stderr/exit  │                          │   │
       └──────────────────────────│  ProcessRunner ──────────┘   │
                                  │        │                     │
                                  │        ▼ spawn               │
                                  │  hermes -p <bot> chat -q …  │
                                  │        │                     │
                                  │        ▼ 落盘                │
                                  │  data/runs/<id>.log/.reply.md│
                                  │  data/tickets.json          │
                                  └─────────────────────────────┘
```

数据流一句话：**工单落 JSON → 点派单 → 后端起子进程 → 流式 tail 进程输出 → 一份写 log 文件、一份经 WebSocket 推前端 → 进程退出 → 校验 reply.md → 状态置 done/failed → 历史可查**。

## 2. 后端模块职责

| 包 | 类 | 职责 | 备注 |
|---|---|---|---|
| `config` | `WebSocketConfig` | 注册 `/ws/dispatch` 端点 | 原生 WebSocket，不上 STOMP（杀鸡不用牛刀，面试也更好讲） |
| `config` | `CorsConfig` | 开发期放行 5173 | 生产同源部署后不需要 |
| `controller` | `TicketController` | 工单 CRUD | 薄，直接调 service |
| `controller` | `DispatchController` | 派单 / 停止 | 触发 service |
| `controller` | `RunController` | 历史 / log / reply 查询 | |
| `controller` | `BotController` | 子 bot 清单 | MVP 静态列表即可 |
| `service` | `TicketService` | 工单增删改查 + 状态流转 | |
| `service` | `DispatchService` | **核心**：校验 → 起进程 → 跟踪 → 收尾 | 状态机见 §4 |
| `service` | `RunHistoryService` | run 记录读写 | |
| `service` | `BotRegistry` | bot 名 → 是否可派 | MVP：winbot/code 白名单 |
| `dispatch` | `ProcessRunner` | `ProcessBuilder` 封装：起进程、UTF-8 读流、kill 树 | Windows kill 要 `destroyForcibly` + 处理子进程树 |
| `dispatch` | `StreamTailer` | 把进程输出切成行 → 写 log + 推 WebSocket | 行缓冲，别按字节推 |
| `ws` | `DispatchWebSocketHandler` | 维护 runId → 会话集合，广播事件 | 客户端断线不影响进程，重连后走 REST 补拉 |
| `model` | `Ticket` / `RunRecord` / `BotInfo` | 纯数据类（record 或 POJO） | 见 §3 |
| `store` | `Storage`（接口）/ `JsonFileStore` | 持久化抽象 | 迁 SQLite 时只换实现，controller/service 不动 |

## 3. 数据模型

```java
// Ticket 工单
record Ticket(
  String id,          // UUID
  String bot,         // winbot / code / ...（白名单校验）
  String title,       // 短标题
  String content,     // 自包含任务书正文
  String status,      // pending | running | done | failed | cancelled
  Instant createdAt,
  Instant updatedAt
)

// RunRecord 一次执行
record RunRecord(
  String id,          // UUID
  String ticketId,
  String bot,
  int pid,
  String status,      // running | done | failed | cancelled
  Instant startedAt,
  Instant finishedAt, // nullable
  Integer exitCode,   // nullable
  String logPath,     // data/runs/<id>.log
  String replyPath,   // data/runs/<id>.reply.md（子 bot 按工单要求写回）
  String note         // 失败原因等
)
```

## 4. 派单状态机（DispatchService 核心）

```
            点派单（校验：bot 白名单 + 该 bot 无 running run）
  pending ──────────────────────────────────────────────▶ running
    ▲                                                        │
    │                                                        │ 进程退出
    │                                          ┌─────────────┴─────────────┐
    │                                          ▼                           ▼
    │                                     exit=0 且 reply 存在        其他情况
    │                                          ▼                           ▼
    │                                       done                      failed
    │                                          ▲                           │
    └────────────────── 重新派单（新 run，旧 run 留历史）◀───────────────────┘
  运行中点"停止" → destroyForcibly → cancelled（reply 可有可无）
```

收尾动作（无论哪个终态）：记录 exitCode/finishedAt → 写 runs.json → WebSocket 推 `exit` 事件 → 刷新工单状态。

## 5. 进程管理要点（Windows）

- `ProcessBuilder(List.of("hermes", "-p", bot, "chat", "-q", ticketContent, "-Q"))`
- **stdout/stderr 各开一个 daemon 线程读**，`InputStreamReader(in, StandardCharsets.UTF_8)`
- 停止：`process.destroyForcibly()`；Windows 上 hermes 可能带子进程，需要 `taskkill /PID <pid> /T /F` 兜底（`ProcessBuilder` 起 `cmd` 执行）
- 工作目录：`data/runs/<id>/`（子 bot 的落盘文件自然归到这里附近）
- 超时护栏：单 run 上限 4 小时，到点自动 stop + 标 failed（可配置）

## 6. 前端结构

| 文件 | 职责 |
|---|---|
| `views/TicketsView.vue` | 工单列表 + 新建/编辑（bot 下拉、标题、正文）+ 派单/停止按钮 |
| `views/LiveView.vue` | 运行中任务卡片：状态徽章 + 输出流（自动滚底 + 暂停滚动） |
| `views/HistoryView.vue` | run 历史表格，点开看完整 log（等宽字体）和 reply 报告 |
| `views/BotsView.vue` | bot 清单 + 各自 running 状态（MVP 只读） |
| `ws/index.js` | 单例 WebSocket：连接 `/ws/dispatch`，按 runId 分发事件，断线 3s 重连（指数退避，最多 30s） |
| `components/OutputStream.vue` | 输出流渲染：按行追加，超过 5000 行裁头部（内存护栏） |
| `api/index.js` | axios 实例，baseURL `/api`，统一拦截 `{code,msg,data}` |

## 7. 关键设计决策（为什么这么选）

| 决策 | 理由 |
|---|---|
| 文件存储先行，不上 DB | MVP 单机单用户，JSON 够用且零运维；`Storage` 接口留好，迁 SQLite 是 1 天的活 |
| 原生 WebSocket 而非 STOMP/SockJS | 需求只是"服务端→客户端推流"，STOMP 是协议层冗余；原生 API 面试讲得清 |
| 断线走 REST 补拉，不做消息队列 | 进程输出全量落 log 文件，重连后 `GET /api/runs/{id}/log?from=offset` 补齐，简单可靠 |
| 同一 bot 串行 | 两个同名 profile 会话并发会互相踩记忆/文件；MVP 直接禁，后面要并行再上 run 队列 |
| 不引入 Lombok | 学习项目，显式写构造/getter，看懂字节码级别的东西 |
