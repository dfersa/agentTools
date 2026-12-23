# API 文档(REST)

> 调试入口:启动后打开 <http://localhost:8700/swagger-ui.html>(springdoc 3.x,Boot 4 兼容)。
> 本文与代码同步维护;HTTP 状态码反映真实结果,响应体保持统一 Result 结构。

## 0. 约定

### 统一响应结构

```json
{ "code": 0, "msg": "操作成功", "data": { } }
```

`code=0` 成功;非 0 失败(见错误码表)。HTTP 状态码按 REST 语义返回:
200 查询/变更成功、201 资源已创建(带 Location)、202 已受理异步处理中(带 Location)、
204 成功无响应体、400 参数/请求错误、404 资源不存在、409 状态冲突、500 服务端错误。

### 异步交互模式(派单 / 网页消息共用)

```
1. POST 创建任务资源           → 202 Accepted + Location: /api/{资源}/{id}
2. GET /api/{资源}/{id} 轮询    → status=running/... (Hermes await 循环,建议 1-3s 间隔)
3. status 翻终态               → 结果已整理好放在响应字段里
   (run: resultSummary / reply 接口;webMessage: reply 字段)
```

## 1. 工单 Ticket

| 方法 | 路径 | 状态码 | 说明 |
|---|---|---|---|
| GET | `/api/tickets?status=` | 200 | 工单列表,可按状态过滤 |
| POST | `/api/tickets` | 201 + Location | 创建 `{bot, title, content}` |
| GET | `/api/tickets/{id}` | 200 | 详情 |
| PUT | `/api/tickets/{id}` | 200 | 编辑(running 不可) |
| DELETE | `/api/tickets/{id}` | 204 | 删除(running 不可) |

## 2. 运行 Run(派单子 bot)

| 方法 | 路径 | 状态码 | 说明 |
|---|---|---|---|
| POST | `/api/runs` | 202 + Location | 由工单创建一次运行,`{ticketId}`;立即返回 status=running |
| GET | `/api/runs?ticketId=&status=` | 200 | 运行列表 |
| GET | `/api/runs/{id}` | 200 | **await 轮询面**:status 翻终态后 resultSummary 即整理好的结果 |
| PATCH | `/api/runs/{id}` | 200 | 状态变更,仅支持 `{ "status": "cancelled" }`(停止进程树) |
| GET | `/api/runs/{id}/log?fromLine=&maxLines=` | 200 | 控制台日志片段(断点续读) |
| GET | `/api/runs/{id}/reply` | 200 | 子 bot 报告 reply.md 全文;404 若缺失 |

状态机:`RUNNING → DONE(exit=0 且有 reply.md)/ FAILED / CANCELLED`;同 bot 串行(运行中再次派单 409);超时(run-timeout-minutes)自动停止判 FAILED。

## 3. 对话计时 Conversation

凡经 HermesTools 调度的对话(子 bot run、网页消息往返)自动开始/结束计时,无需手动上报。

| 方法 | 路径 | 状态码 | 说明 |
|---|---|---|---|
| GET | `/api/conversations?type=&limit=` | 200 | 列表(按开始时间倒序);type=`subbot_dispatch`/`web_llm` |
| GET | `/api/conversations/{id}` | 200 | 详情(startedAt/finishedAt/durationMs) |
| GET | `/api/conversations/stats` | 200 | 分类型统计:次数、ongoing/completed/failed/cancelled、总时长、平均时长 |

## 4. 网页端大模型 WebLLM

| 方法 | 路径 | 状态码 | 说明 |
|---|---|---|---|
| GET | `/api/webllm/channels` | 200 | 渠道清单(implemented/enabled/busy) |
| POST | `/api/webllm/channels/{channelId}/messages` | 202 + Location | 发消息 `{content}`,立即返回 status=running |
| GET | `/api/webllm/messages/{id}` | 200 | **await 轮询面**:终态后 reply 即回复文本(FAILED 看 error) |
| POST | `/api/webllm/channels/{channelId}/session` | 200 | 打开可见浏览器供人工登录(登录态持久到 profile) |
| DELETE | `/api/webllm/channels/{channelId}/session` | 204 | 关闭会话 |

渠道现状:DeepSeek 已实现;`qwen`/`doubao` 为占位(404/400 未实现),按 `Channel` SPI 补全即可。同渠道串行(处理中再发 409 CHANNEL_BUSY)。

## 5. 错误码

| code | HTTP | 含义 |
|---|---|---|
| 40000 | 400 | 参数错误 |
| 40001 | 400 | bot 不在白名单 |
| 40002 | 409 | 工单当前状态不允许该操作 |
| 40003 | 409 | 该 bot 已有运行中的任务 |
| 40004 | 400 | 渠道未就绪(未实现/未启用) |
| 40005 | 409 | 该渠道已有未完成的消息 |
| 40006 | 409 | 渠道未登录或登录态失效 |
| 40400 | 404 | 资源不存在 |
| 40401 | 404 | 报告不存在(reply.md 缺失) |
| 40402 | 404 | 运行记录不存在 |
| 40403 | 404 | 渠道不存在 |
| 50000 | 500 | 服务器内部错误 |
| 50001 | 500 | 进程拉起失败 |
| 50002 | 500 | 消息发送/等待回复失败 |

## 6. Hermes 典型调用时序

```
派单:  POST /api/tickets → 201
       POST /api/runs {ticketId} → 202 + Location
       loop GET /api/runs/{id} → status==done → resultSummary 即报告

网页:  GET /api/webllm/channels → 挑 ready 渠道
       POST /api/webllm/channels/deepseek/messages → 202 + Location
       loop GET /api/webllm/messages/{id} → status==done → reply 即回复

复盘:  GET /api/conversations/stats → 每次对话的耗时画像
```

## 7. DAG 任务看板(契约 dag-contract.md v1)

> 契约文件:`D:\AI\agentFile\hermesFile\dag-contract.md`。Java 引擎=唯一写入方+业务逻辑;
> 看板(Python 插件 `dag_board` 工具 action=live)从 `GET /api/dag` 拉取渲染。
> **本节端点返回裸 JSON(无 Result 包装)**——契约规定响应体即 dag.json / {ok,...},
> Python 端直接 json.loads,跨系统契约优先于内部约定。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/dag` | 全量读取:响应体=完整 dag.json(stats 由 Java 重算) |
| GET | `/api/dag/stream` | SSE 事件流:node.state/node.comment/node.result/node.update/task.state/task.done,标准 SSE 帧,30s 注释帧心跳 |
| POST | `/api/dag/commands` | 六命令:interrupt/arbitrate/redispatch/addComment/pause/resume;响应 `{ok,node,status}` 或 `{ok:false,error}` |

命令状态机(非法命令返回 ok:false 不改状态):
- `interrupt` 仅 running|pending → interrupted + ruling 消息
- `arbitrate` 仅 arbitration → owner 落定 + running + attempts+1
- `redispatch` 仅 failed|interrupted → pending + attempts+1 + result 清空
- `addComment` 追加 note 消息;`pause`/`resume` 任务级状态

数据面:`hermes.tools.dag.file-path`(默认 `D:/AI/agentFile/hermesFile/dag-kanban/dag.json`),原子写(tmp+rename),半截文件重试一次。时间戳全链路 +08:00(`JacksonTimezoneConfig` 锚定东八区)。
