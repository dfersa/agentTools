# hermesTools

Web 化的 Agent 派单与监控平台（前后端分离）。

核心闭环：**写工单 → 一键派给子 bot（`hermes -p <bot>`）→ 浏览器实时看输出流 → 收报告、存历史**。

## 技术栈

| 层 | 选型 | 版本 |
|---|---|---|
| 后端 | Java + Spring Boot | 17 / 3.3.x |
| 构建 | Maven Wrapper（系统 Maven 损坏，用项目自带 mvnw） | 3.9.x |
| 前端 | Vue 3 + Vite | 3.5 / 5.x |
| UI | Element Plus | 2.x |
| 实时通道 | 原生 WebSocket（spring-boot-starter-websocket + 浏览器 WebSocket） | — |
| 包管理 | pnpm | 10.x |
| 存储 | MVP 用 JSON 文件存储；预留 `Storage` 接口，后续可迁 SQLite/MyBatis | — |

端口：**后端 8700**，前端 dev 5173（Vite 把 `/api` 代理到 8700）。
> 8080/8082/8083/8084/8090 已被 27B/视频/ASR/Harness 占用，别碰；8700 如冲突改 `application.yml` + `vite.config.js` 两处。

## 目录结构

```
hermesTools/
├─ backend/                      Spring Boot
│  ├─ pom.xml
│  ├─ mvnw / mvnw.cmd / .mvn/    Maven Wrapper
│  ├─ data/                      运行时数据（tickets.json / runs/）
│  └─ src/main/java/com/hermes/tools/
│     ├─ HermesToolsApplication.java
│     ├─ config/                 WebSocketConfig, CorsConfig
│     ├─ controller/             Ticket / Dispatch / Run / Bot
│     ├─ service/                TicketService, DispatchService, RunHistoryService, BotRegistry
│     ├─ dispatch/               ProcessRunner（子进程管理）, StreamTailer
│     ├─ ws/                     DispatchWebSocketHandler, WsEvent
│     ├─ model/                  Ticket, RunRecord, BotInfo
│     └─ store/                  JsonFileStore（实现 Storage 接口）
├─ frontend/                     Vue 3
│  ├─ vite.config.js             proxy: /api → http://localhost:8700
│  └─ src/
│     ├─ api/index.js            axios 实例
│     ├─ ws/index.js             WebSocket 连接管理 + 自动重连
│     ├─ router/index.js         工单 / 实时 / 历史 / 舰队
│     ├─ views/                  TicketsView, LiveView, HistoryView, BotsView
│     └─ components/             OutputStream, TicketForm, StatusBadge
└─ docs/                         架构 / API / 路线图
```

## 快速开始（你执行，我审查）

### 0. 项目初始化
```bash
cd /d/AI/agentFile/hermesFile/hermesTools
git init
```

### 1. 后端脚手架
```bash
# start.spring.io 生成（含 Maven Wrapper）；国内慢就挂代理 127.0.0.1:2080
curl -x http://127.0.0.1:2080 https://start.spring.io/starter.zip \
  -d type=maven-project -d language=java -d javaVersion=17 \
  -d groupId=com.hermes -d artifactId=hermes-tools \
  -d name=hermes-tools -d packageName=com.hermes.tools \
  -d dependencies=web,websocket \
  -o backend.zip
unzip backend.zip -d tmp && mv tmp/* backend/ && rmdir tmp && rm backend.zip
cd backend && ./mvnw -v    # wrapper 自动下载 Maven，首次 1-2 分钟
```
> 生成的样板类（HelloController 之类）删掉，按 README「目录结构」建包。

### 2. 前端脚手架
```bash
cd /d/AI/agentFile/hermesFile/hermesTools
pnpm create vite frontend --template vue     # 慢就: npm_config_registry=https://registry.npmmirror.com pnpm create vite frontend --template vue
cd frontend
pnpm add element-plus axios
```

### 3. 跑起来
```bash
# 终端 A
cd backend && ./mvnw spring-boot:run
# 终端 B
cd frontend && pnpm dev
# 浏览器 http://localhost:5173
```

## 文档

- [架构设计](docs/01-architecture.md)
- [API 与 WebSocket 协议](docs/02-api.md)
- [里程碑与协作模式](docs/03-roadmap.md)

## 本机环境（2026-11-20 实测）

| 项 | 状态 |
|---|---|
| JDK 17.0.15（OpenJDK Microsoft） | ✅ 已装 |
| Node 22.14.0 / npm 10.9.2 / pnpm 10.22.0 | ✅ 已装 |
| 系统 Maven | ❌ 损坏（ClassNotFoundException: Launcher）→ **不修，用 mvnw** |
| hermes CLI | ✅ 在 PATH（`D:\AI\agent\hermes\hermes-agent\.hermes\bin\hermes`） |
| 子 bot 模型 | local 27B（116:8080），所有 profile 共用，派单时别占满上下文 |

## 已知坑（写代码前必看）

1. **Windows 子进程编码**：`ProcessBuilder` 读 stdout/stderr 必须显式按 UTF-8 解码，否则中文变乱码（Windows 默认 GBK）。
2. **参数传中文**：`hermes -p <bot> chat -q <工单内容>` 用 `ProcessBuilder` 参数数组直传（**不要** `cmd /c` 拼命令行），天然免引号地狱。
3. **27B 首 token 慢**：prefill 几秒到几十秒，前端流式 UI 要显示"等待首个 token"，别以为卡死。
4. **子 bot 会话隔离**：每次派单是独立会话，工单内容必须自包含（环境+任务+验收），别写"上次说的那个"。
5. **并发**：MVP 阶段同一 bot 同时只允许 1 个运行中的 run（前端禁用按钮 + 后端校验），避免两个 winbot 会话打架。
