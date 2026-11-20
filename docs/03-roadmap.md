# 里程碑与协作模式

## 协作模式（2026-11-20 老大定）

- **代码：老大写**（VSCode 打开 `D:\AI\agentFile\hermesFile\hermesTools`）
- **我（default）：** 环境/脚手架支援、代码审查、排障、终审、文档维护
- 审查方式：老大某模块写完 → 说一句"审查 M1"→ 我读代码 + 本地跑 build/启动 + 逐条报问题 + 讲设计点
- 排障方式：报错贴给我，我给定位+修法（我修只在我明确说"我直接改"时发生）

## 里程碑

### M1：脚手架 + 工单 CRUD（验收：前端增删改查工单，刷新后数据还在）
- [ ] 后端：Spring Boot 骨架 + 包结构 + `Ticket` 模型 + `JsonFileStore` + `TicketController/Service`
- [ ] 前端：Vite 骨架 + Element Plus + 路由 + 布局（侧边栏+主区）+ `TicketsView` 列表/表单
- [ ] 打通 CORS + Vite proxy
- 验收命令：`./mvnw spring-boot:run` 起后端 → `pnpm dev` 起前端 → 页面建一张工单 → `data/tickets.json` 里有 → 刷新页面还在

### M2：派单 + 实时流（核心，验收：浏览器里看着子 bot 一个字一个字吐）
- [ ] `ProcessRunner` + `StreamTailer`（UTF-8、按行、双线程读 stdout/stderr）
- [ ] `DispatchService` 状态机（§4）+ 同 bot 串行校验
- [ ] `DispatchWebSocketHandler` + 前端 `ws/index.js` + `OutputStream` 组件
- [ ] `LiveView` 任务卡片
- 验收：ping 工单（正文就一句"回复 OK 两个字母，不要别的"）→ 点派单 → LiveView 实时出流 → 进程退出 → 状态 done

### M3：历史 + 报告（验收：关掉页面再开，历史 run 的 log/reply 都能看）
- [ ] `RunHistoryService` + `RunController`（log 带 offset 补拉）
- [ ] 工单里写死"完成必须把报告写到 `<run 工作目录>/reply.md`"的模板段落
- [ ] `HistoryView`
- 验收：M2 的 ping run 出现在历史里，log 完整，reply 显示（没写则标 failed 并展示 note）

### M4：收尾 + 简历化
- [ ] `BotsView`（只读）
- [ ] README 完善（启动、截图、架构图）
- [ ] 简历描述 + 面试问答稿（为什么文件存储/为什么原生 WS/进程管理怎么做的）
- [ ] （可选）Dockerfile + 一键启动脚本

### 以后再加（不进 MVP）
- run 队列（同 bot 排队）、定时工单、116 状态面板（nvidia-smi 拉取）、多机派单、登录鉴权（上局域网再说）

## 进度记录

| 里程碑 | 状态 | 完成日 |
|---|---|---|
| 计划+文档 | ✅ | 2026-11-20 |
| M1 | ⬜ | |
| M2 | ⬜ | |
| M3 | ⬜ | |
| M4 | ⬜ | |
