# API 与 WebSocket 协议

## 统一响应格式

```json
{ "code": 0, "msg": "ok", "data": { } }
```

`code=0` 成功；非 0 失败，`msg` 为人话错误。HTTP 状态码：200（业务失败也 200，看 code）/ 400 参数错 / 404 资源不存在 / 500 服务端。

## REST

### Bot

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/bots` | bot 清单 `[{name, desc, running: bool}]`（MVP 静态白名单 + 实时 running 状态） |

### Ticket

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/tickets?status=` | 工单列表，可按状态过滤 |
| POST | `/api/tickets` | 新建 `{bot, title, content}` → 返回完整 Ticket（status=pending） |
| GET | `/api/tickets/{id}` | 详情 |
| PUT | `/api/tickets/{id}` | 编辑（仅 pending/终态可编，running 不可） |
| DELETE | `/api/tickets/{id}` | 删除（running 不可删） |

### Dispatch / Run

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/tickets/{id}/dispatch` | 派单 → 返回 RunRecord。校验失败 code=40001（bot 已有 running run）等 |
| POST | `/api/runs/{id}/stop` | 停止运行中的 run |
| GET | `/api/runs?ticketId=&status=` | run 历史 |
| GET | `/api/runs/{id}/log?from=0` | 输出流（从字符偏移 from 开始，用于断线补拉） |
| GET | `/api/runs/{id}/reply` | reply.md 报告（不存在返回 code=40401） |

### 错误码

| code | 含义 |
|---|---|
| 40001 | 该 bot 已有运行中的任务 |
| 40002 | 工单状态不允许此操作（如 running 中编辑/删除） |
| 40401 | 报告不存在（进程退了但子 bot 没写 reply → 视为 failed） |
| 50001 | 起进程失败（hermes 不在 PATH 等） |

## WebSocket

端点：`ws://localhost:8700/ws/dispatch`（前端经 Vite 代理可写 `ws://localhost:5173/ws/dispatch`，代理配置 `ws: true`）

### 客户端 → 服务端

```json
{ "type": "subscribe",  "runId": "..." }
{ "type": "unsubscribe", "runId": "..." }
```
不 subscribe 则收不到该 run 的事件。

### 服务端 → 客户端

```json
{ "type": "stdout", "runId": "...", "line": "……", "ts": 1763712345678 }
{ "type": "stderr", "runId": "...", "line": "……", "ts": 1763712345678 }
{ "type": "exit",   "runId": "...", "exitCode": 0, "ts": 1763712345678 }
{ "type": "done",   "runId": "...", "replyPath": "data/runs/<id>.reply.md", "ts": ... }
{ "type": "failed", "runId": "...", "note": "exitCode=1 且无 reply", "ts": ... }
```

约定：
- 一行一个事件（`StreamTailer` 按行切），**不要**按 chunk 推半行。
- 连接建立后客户端对每个 running 的 run 发一次 `subscribe`（前端进 LiveView 时做）。
- 断线期间的事件不补推——重连后先 `GET /api/runs/{id}/log` 全量补齐再 subscribe 增量。

## 前端页面 ↔ 接口对照

| 页面 | 用到的接口 |
|---|---|
| TicketsView | tickets CRUD + dispatch + stop |
| LiveView | WebSocket + runs 状态轮询兜底（5s 一次 GET /api/runs?status=running，防 WS 漏事件） |
| HistoryView | runs 列表 + log + reply |
| BotsView | bots |
