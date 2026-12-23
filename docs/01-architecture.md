# 架构设计

## 1. 总览

```
                     REST /api/*(202 异步 + GET 轮询)
┌────────┐  工单/派单  ┌──────────────────────────────────────────┐
│ Hermes │ ──────────▶ │  Spring Boot 后端 (8700)                  │
│  主bot  │ ◀────────── │                                          │
└────────┘  整理后结果  │  Controller(RESTful) → Service → Store    │
┌────────┐             │       │                    ▲              │
│ Vue 前端│ ──────────▶ │       ▼                    │(JSON 文件)   │
│ (下轮)  │             │  ConversationService ──────┤ conversations│
└────────┘             │       ▲ 自动计时            │ .json        │
                       │  DispatchService ──────────┤ runs.json    │
                       │   ├─ ProcessRunner ─▶ hermes -p <bot> 子进程│
                       │   └─ StreamTailer ─▶ console.log + 内存缓冲│
                       │  WebLlmService ────────────┤ web-messages │
                       │   └─ Channel SPI ─▶ Playwright+系统Chrome  │
                       │        ├─ DeepSeekChannel(真实现)          │
                       │        └─ qwen/doubao(占位,待补)           │
                       └──────────────────────────────────────────┘
```

三条主链路:
- **派单**:Hermes `POST /api/runs`(202)→ 轮询 `GET /api/runs/{id}` 直到终态读 resultSummary
- **网页模型**:Hermes `POST /api/webllm/channels/{id}/messages`(202)→ 轮询消息资源拿 reply
- **对话计时**:两大模块在对话开始/结束时调 ConversationService 自动落盘,无需 Hermes 上报

## 2. 后端模块职责

| 包 | 类 | 职责 | 备注 |
|---|---|---|---|
| `config` | `AppProperties` | 全部自定义配置(hermes.tools.*) | 嵌套 WebLlm/Channel |
| `config` | `OpenApiConfig` | Swagger 文档信息 | /swagger-ui.html |
| `config` | `WebConfig` | 开发期 CORS(5173) | |
| `controller` | `TicketController` | 工单 CRUD(201/204) | 薄,直接调 service |
| `controller` | `RunController` | run 资源:POST 创建(202)/PATCH 取消/GET 轮询与产物 | |
| `controller` | `ConversationController` | 对话计时列表/详情/统计 | |
| `controller` | `WebLlmController` | 渠道清单/发消息(202)/session 开关 | |
| `controller` | `WebMessageController` | 消息轮询面 | |
| `service` | `TicketService` | 工单 CRUD + 状态流转 | updateStatus 供派单联动 |
| `service` | `DispatchService` | **派单状态机**:校验→起进程→跟踪→整理结果→联动 | 见 §4 |
| `service` | `ConversationService` | 对话开始/结束计时、统计;启动时收尾遗留 ONGOING | |
| `service` | `WebLlmService` | 渠道编排:每渠道单线程 worker、busy 校验、消息落盘 | 见 §5 |
| `dispatch` | `ProcessRunner` | ProcessBuilder 参数数组直调 exe、UTF-8 读流、kill 树 | PYTHONUTF8=1 |
| `dispatch` | `StreamTailer` | 按行读 stdout/stderr(UTF-8)→ ConsoleLog | 行缓冲 |
| `dispatch` | `ConsoleLog` | 全量落 console.log + 内存环形缓冲(5000 行) | 读写线程安全 |
| `webllm` | `Channel`(SPI) | 渠道接口:ask/openSession/closeSession | 新渠道=新实现类 |
| `webllm` | `PlaywrightManager` | 单例 Playwright;系统 Chrome channel;profile 持久化 | 免下载内核 |
| `webllm` | `DeepSeekChannel` | DeepSeek 网页:填输入框+回车→轮询回复稳定性 | 选择器集中常量 |
| `model` | Ticket/RunRecord/Conversation/WebMessage | 领域实体 | enums 带 @JsonValue |
| `store` | `AbstractJsonRepository` + 4 个子类 | 通用 JSON 仓储基类(锁+原子改名) | 迁 SQLite 只换实现 |
| `common` | Result/ErrorCode/BizException/GlobalExceptionHandler | 统一响应与 REST 状态码映射 | |

## 3. 数据模型(落盘 JSON)

```
data/tickets.json       工单(bot/title/content/status/时间戳)
data/runs.json          运行记录(status/exitCode/logPath/replyPath/resultSummary/note)
data/runs/<runId>/      每次运行的工作目录:console.log + 子 bot 写的 reply.md
data/conversations.json 对话计时(type/channel/status/startedAt/finishedAt/durationMs/refId)
data/web-messages.json  网页消息(channelId/content/status/reply/error/durationMs)
data/browser/<渠道>/profile/  Playwright 持久化登录态(不进 git)
```

## 4. 派单状态机(DispatchService)

```
      POST /api/runs(校验:白名单 + 工单非 running + 同 bot 串行)
  PENDING ──────────────────────────────────────────────▶ RUNNING(工单同步置 RUNNING)
    ▲                                                        │
    │                            ┌───────────────────────────┼───────────┐
    │                       超时守护(240min)              进程退出        PATCH cancelled
    │                            ▼                           ▼           ▼
    │                       FAILED(强杀进程树)          exit=0 且 reply.md?
    │                                                       ┌─────┴─────┐
    │                                                    是 ▼        否 ▼
    │                                                  DONE        FAILED
    └───────────────── 重新派单(新 run,旧 run 留历史) ◀────────────────────┘
```

收尾统一 `finalizeRun`(CAS 幂等,超时/停止/退出三路并发只收尾一次):
记录 exitCode/finishedAt → 整理 resultSummary(reply.md 全文,缺失取日志尾部 50 行)
→ runs.json → 工单状态联动 → 对话计时 finish → 释放上下文。

## 5. 网页渠道(Channel SPI)

- **异步**:POST messages 立即返回(202);每渠道一个单线程 worker 同渠道串行执行 ask
- **ask 流程**(DeepSeek):navigate → 等 `#chat-input`(10s 超时=未登录→LOGIN_REQUIRED)
  → fill + Enter → 轮询最后一个回复块,连续 3 次文本不变视为生成完成
- **登录态**:launchPersistentContext(profile 目录)复用系统 Chrome;先 `POST .../session`
  打开可见浏览器人工登录一次,之后保持无头
- **扩展**:实现 `Channel` 接口 + 注册 Bean + application.properties 加开关即可,qwen/豆包占位已就绪

## 6. 关键设计决策

| 决策 | 理由 |
|---|---|
| REST 轮询而非 WebSocket | Hermes 侧 await 轮询最通用(curl 都能调);WS 实时流留给前端轮 |
| JSON 文件存储先行,不上 DB | MVP 单机单用户零运维;`AbstractJsonRepository` 抽象好,迁 SQLite 只换实现 |
| 每 JSON 一把锁 + 临时文件原子改名 | 单进程内线程安全;进程中断不留半截文件 |
| 同一 bot / 同一渠道串行 | 会话状态有顺序性,并发互相踩;拒绝并返回 409 而不是排队 |
| 返回快照而非实体引用 | 异步收尾线程会改写实体,调用方拿到的是受理时刻独立副本 |
| 进程参数数组直调 exe,不用 cmd /c | 免引号转义与中文编码地狱;PYTHONUTF8=1 兜 hermes 的 python 子进程 |
| Playwright 用系统 Chrome(channel=chrome) | 免下载 130MB 内核;profile 目录持久化登录态 |
| 对话自动计时而非 Hermes 上报 | HermesTools 是对话中转方,天然知道开始/结束时刻,零侵入 |

## 7. 前端结构(下一轮实现,预留)

| 文件 | 职责 |
|---|---|
| `views/TicketsView.vue` | 工单列表 + 新建/编辑 + 派单按钮(调 POST /api/runs) |
| `views/LiveView.vue` | 运行卡片 + 输出流(轮询 log?fromLine= 追加) |
| `views/HistoryView.vue` | run 历史 + log/reply 查看 |
| `views/WebLlmView.vue` | 渠道清单 + 发消息/收回复 |
| `views/ConversationsView.vue` | 对话耗时统计图表 |
| `api/index.js` | axios 实例,统一拦截 `{code,msg,data}` |
