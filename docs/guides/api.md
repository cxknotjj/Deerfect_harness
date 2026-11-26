# REST 接口

> 全部 REST 端点、知识库管理页与 RAG 问答说明。

---

**聊天**

| 方法 | 路径 | 说明 |
|---|---|---|
| `POST` | `/api/chat` | 💬 同步聊天：`{"message":"你好","agentId":1}` |
| `POST` | `/api/chat/stream` | 📺 流式聊天（SSE）：同请求体，逐 token 推送 |
| `POST` | `/api/chat/resume?goalId=` | 🔁 复杂编排断点续跑，响应格式与 `/stream` 一致 |
| `GET` | `/api/chat/goal-status?goalId=` | 🔎 查询单个 goal 的执行状态 |

**会话与 Agent**

| 方法 | 路径 | 说明 |
|---|---|---|
| `GET` | `/api/harness/agents` | 🧩 已注册的 Agent 列表 |
| `GET` | `/api/harness/sessions?page=&size=` | 📋 会话分页列表（默认 page=1 / size=10） |
| `POST` | `/api/harness/sessions?name=` | 🆕 新建会话（可选 `name`），返回 sessionId/name |
| `DELETE` | `/api/harness/sessions/{sessionId}` | 🗑 删除会话（软删 + 快照清理，调用日志与 goal 保留） |
| `POST` | `/api/harness/sessions/{sessionId}/agent?agentId=` | 🎭 切换会话绑定的 Agent |
| `GET` | `/api/harness/sessions/{sessionId}/messages` | 📜 会话历史消息（无历史返回空列表） |

**记忆**

| 方法 | 路径 | 说明 |
|---|---|---|
| `GET` | `/api/memories?status=&limit=` | 🧠 显式记忆列表（mem0 `source=explicit`）：`status=active`（默认）/ `expired` / `deleted`；mem0 关闭时返回空列表 |
| `GET` | `/api/memories/plugin?limit=` | 🧠 mem0 插件记忆页只读视图：共享作用域的显式 + 画像原始记录，返回 `enabled/reachable/items/limit/truncated`；`limit` 最大 200 |
| `POST` | `/api/memories` | 🧠 记住一件事（body：`content` 必填，`key` / `expiresAt` 可选；同 key 软删旧记录后新增，来源记为 `manual`）；mem0 关闭时返回明确不可用错误 |
| `DELETE` | `/api/memories/{id}` | 🧠 忘掉一条记忆（`id` 为 mem0 字符串标识；软删保留审计，不再注入；不存在返回 400） |

**目标与定时任务**

| 方法 | 路径 | 说明 |
|---|---|---|
| `POST` | `/api/harness/submit?agent=&objective=` | 📤 提交一个异步目标（「现在跑一次」） |
| `GET` | `/api/harness/goals` | 🎯 目标（含聊天记录）与状态 |
| `GET` | `/api/harness/goals/{id}` | 🎯 查询单个目标状态 |
| `GET` | `/api/harness/goals/active?sessionId=` | 📌 会话当前活跃的长期目标（无目标返回空列表） |
| `POST` | `/api/harness/goals/active` | 📌 登记长期目标（body：`sessionId` + `objective`，每轮注入 system） |
| `POST` | `/api/harness/goals/{id}/complete` | ✅ 标记长期目标完成（只接受 ACTIVE，重复完成 400） |
| `GET` | `/api/schedules` | ⏰ 定时任务列表 |
| `POST` | `/api/schedules` | ⏰ 新建定时任务（body：`objective` / `agentName` / `cron` / `notifyChannel`；cron 为 Spring 六段表达式，间隔须 ≥30 秒） |
| `DELETE` | `/api/schedules/{id}` | ⏰ 删除定时任务（已触发的 goal 不受影响） |

**观测与监控**

| 方法 | 路径 | 说明 |
|---|---|---|
| `GET` | `/api/llm-calls?sessionId=&limit=` | 🧮 LLM 调用观测：耗时 / token / 成败（默认 50 条） |
| `GET` | `/api/tool-calls?sessionId=&limit=` | 🔧 工具调用观测 |
| `GET` | `/api/kb-retrievals?sessionId=&limit=` | 📚 RAG 检索观测 |
| `GET` | `/api/monitor/context?sessionId=` | 📊 最近一次请求的上下文构成快照（内存 30 分钟 TTL 优先，未命中回退 `context_composition_log` 最近一条；均无 404） |
| `GET` | `/api/monitor/context/history?sessionId=&limit=20` | 🗂️ 会话快照历史（新→旧，limit 收敛 [1,100]；坏行跳过） |
| `GET` | `/api/monitor` | 📈 运行时指标快照（与 `/actuator/prometheus` 同源） |

**配置、鉴权与渠道**

| 方法 | 路径 | 说明 |
|---|---|---|
| `GET` / `POST` / `PUT` | `/api/admin/providers` | 🔌 供应商管理：列表 / 新增 / 修改（写操作先校验再热更新） |
| `GET` / `POST` / `PUT` | `/api/admin/models` | 🧠 模型部署管理（能力与默认参数） |
| `GET` / `POST` / `PUT` | `/api/admin/routes` | 🗺️ 路由与成员优先级管理 |
| `POST` | `/api/admin/routes/{id}/test` | 🩺 路由成员连通性测试（逐成员返回延迟与错误分类） |
| `GET` / `PUT` | `/api/admin/agents` | 🤖 Agent 配置：列表 / 整行保存（描述、路由、工具、思考/内部/状态） |
| `PUT` | `/api/admin/agents/{id}/route` | 🔗 仅调整 Agent 绑定的路由 |
| `GET` | `/api/skills` | 🧰 已注册技能列表 |
| `POST` | `/api/auth/login` | 🔐 口令登录（换 HttpOnly Cookie） |
| `GET` | `/api/auth/me` | 🔐 当前登录态 |
| `POST` | `/api/auth/logout` | 🔐 登出 |
| `POST` | `/onebot/event` | 🤖 QQ 渠道 OneBot 11 上报端点（`channel-qq` 模块，NapCat 调用） |

> [!IMPORTANT]
> **管理面鉴权**：`app.security.api-token`（请求头 `X-API-Token`）与 `app.security.password`（登录 Cookie）配任意一个即启用，过滤器覆盖全部 `/api/**`——包括 `/api/admin/**` 与 `/api/admin/routes/{id}/test`。
> 两者都为空时管理面**不鉴权**，仅适合本机；对外部署请设置口令，并把 `app.security.require-configured` 设为 `true`，缺口令会直接启动失败而不是静默裸奔。
> 目前管理面没有内置限流，`/routes/{id}/test` 会真实调用上游模型，请只在可信网络暴露。

**知识库**

| 方法 | 路径 | 说明 |
|---|---|---|
| `POST` | `/api/knowledge/sync` | 📚 知识库增量摄取：扫描 knowledge/ 目录，mtime 变更文档重嵌入，并清理磁盘已删文档的孤儿向量 |
| `GET` | `/api/knowledge/documents?page=&size=` | 📚 知识库摄取台账分页 |
| `GET` | `/api/knowledge/search?q=&kb=&full=&topK=&minScore=&fusionMinScore=` | 📚 调试检索：检索命中片段与相关度（不注入 prompt）；`full=true` 额外返回片段原文；`topK`/`minScore`/`fusionMinScore` 可选，按本次请求覆盖检索参数 |
| `GET` | `/api/knowledge/search-config` | 📚 调试检索当前生效参数（`topK`/`minScore`/`fusionMinScore`/`hybridEnabled`） |
| `POST` | `/api/knowledge/upload` | 📚 multipart 上传 .md/.txt（≤1MB，可选 `kb` 表单字段归库），只落盘不摄取，重名覆盖 |
| `DELETE` | `/api/knowledge/documents/{name}` | 📚 删除指定知识文档（向量 chunk + 台账） |

> 定时任务与长期目标的差别：`/api/schedules` 是「到点自己开始」（一次触发产生一个 goal），
> `/goals/active` 是「记住要长期推进」（每轮对话注入 system，手动标记完成）。

> [!NOTE]
> `agentId` 可选（对应 agent 表主键）：为空走默认 Agent（general）。
> 知识库端点需 `app.knowledge.enabled=true`（默认 true）且配置好 pgvector/嵌入端点；未启用时返回 503。
> 知识库另有单文件 Web 管理页：浏览器打开 **`http://localhost:8080/knowledge.html`**（台账/删除/同步/上传/调试检索，未启用时展示降级指引）。

### 📚 知识库问答（RAG）

把文档放进 `knowledge/` 目录（`.md` / `.txt`，支持 front-matter `title:`），摄取后路径 A/B 回答自动检索注入，带【出处N】内联引用与来源尾注。触发是组装 prompt 前的旁路检查，五层条件任一不满足即静默降级、主链路零感知。

> [!TIP]
> 多知识库与 agent 绑定、目录监听 / BM25 混合检索等增强配置见 **[`docs/guides/knowledge-rag.md`](knowledge-rag.md)**；决策流程与时序图见 [`docs/data-flow.md` 5i 节](../data-flow.md#5i-rag-知识检索注入数据流prompt-组装前旁路)。


---

[⬅ 返回 README](../../README.md)
