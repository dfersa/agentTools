# 里程碑与协作模式

## 协作模式（2026-11-21 更新）

- **后端主体：由 ZCode 代理编写**（本轮一次性完成三大模块），用户验收
- 用户负责：网页渠道人工登录、真 hermes CLI 联调、验收反馈
- 审查方式：说一句"审查 XX"→ 读代码 + 跑测试 + 逐条报问题

## 里程碑

### M1：脚手架 + 工单 CRUD ✅（2026-11-20/21，含 TicketServiceTest 5 例）
- [x] Spring Boot 4.2 骨架 + 包结构 + `Ticket` + JSON 仓储 + Controller/Service
- [ ] 前端（推迟到 M6）

### M2：对话计时 + 派单 + 网页渠道（2026-11-21 后端全量完成）
- [x] **monitor**：Conversation 计时/统计/重启收尾（`/api/conversations`）
- [x] **dispatch**：ProcessRunner/StreamTailer/ConsoleLog + 状态机（done/failed/cancelled/超时）+ 同 bot 串行 + reply.md 输出要求段 + 结果整理 resultSummary
- [x] **webllm**：Channel SPI + PlaywrightManager（系统 Chrome）+ DeepSeekChannel + qwen/豆包占位 + 每渠道串行 worker
- [x] **REST 化**：201/202/204/PATCH、HTTP 状态码映射、Location、快照返回
- [x] **Swagger**：springdoc 3.2.0（`/swagger-ui.html`，Boot4+Jackson3 兼容）
- [x] **测试 30 例全绿**（派单 7 / 网页 8 / 对话 9 / 工单 5 / 上下文 1），FakeHermesMain 真 Java 子进程覆盖中文解码与全部状态机分支
- [ ] 真实 hermes CLI 联调（hermes.exe 参数模板已配好,跑一张真工单）
- [ ] DeepSeek 网页真机联调（先 POST .../session 人工登录）

### M3：前端（下一轮）
- [ ] Vue3 + Element Plus 骨架 + 工单/运行/对话/网页渠道页面
- [ ] 实时输出流（轮询 log?fromLine= 或补 WS）

### M4：收尾 + 简历化
- [ ] README 完善（启动、截图、架构图）
- [ ] 面试问答稿（REST 异步模式/进程管理/浏览器自动化/SPI 扩展）

### 以后再加（不进 MVP）
- run 队列（同 bot 排队）、定时工单、qwen/豆包渠道真实现、多机派单、登录鉴权、SQLite 迁移

## 进度记录

| 里程碑 | 状态 | 完成日 |
|---|---|---|
| 计划+文档 | ✅ | 2026-11-20 |
| M1 后端 | ✅ | 2026-11-20 |
| M2 后端(对话计时/派单/网页渠道/REST/Swagger) | ✅ | 2026-11-21 |
| M2 联调(真 hermes/真网页) | ⬜ | |
| M3 前端 | ⬜ | |
| M4 收尾 | ⬜ | |
