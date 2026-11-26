# 用户级长期记忆（mem0）

> 用户级长期记忆统一落 mem0：显式记忆 `source=explicit`、自动画像 `source=profile`、
> 对话自动抽取 `source=auto`。会话原文、归档、`recall_history`、滚动摘要仍留在内置存储。
> 默认关闭；关闭时自动记忆不投递、显式记忆明确不可用、画像服务不装配。

## 1. 前置条件

- Python 3.10+。
- OpenAI 兼容的 LLM key 与 embedding key（默认 DeepSeek 抽取 + DashScope embedding：`deepseek-chat` + `text-embedding-v3`）。
- 无需 Docker / PostgreSQL：仓库内 `plugin-mem0-local/` 用 mem0ai + 嵌入式 Chroma（文件持久化）。

## 2. 启动本地服务

```powershell
cd plugin-mem0-local
copy .env.example .env    # 填写 MEM0_LLM_API_KEY / MEM0_EMBEDDER_API_KEY
.\start.ps1               # 自动建 venv、装依赖，监听 http://127.0.0.1:8888
```

本地服务端点：

| 方法 | 路径 | 说明 |
|---|---|---|
| `GET` | `/health` | 存活检查 |
| `POST` | `/memories` | 写入（`messages` / `user_id` / `agent_id` / `metadata` / `infer` / `expiration_date`） |
| `GET` | `/memories` | 列表（`user_id` / `agent_id` / `limit` / `show_expired`） |
| `GET` | `/memories/{id}` | 单条读取 |
| `PATCH` | `/memories/{id}` | 更新正文 / metadata / 过期日期（metadata 合并，不整体替换） |
| `DELETE` | `/memories/{id}` | 物理删除 |
| `POST` | `/search` | 检索（`query` / `user_id` / `agent_id` / `limit` / `memory_source`） |

环境变量（不落库、不提交）：

```bash
export MEM0_BASE_URL=http://127.0.0.1:8888
export MEM0_API_KEY=local-no-auth   # 本地服务不鉴权，填非空占位即可
```

`deerfect-server/src/main/resources/application-agent.yaml`：

```yaml
app:
  memory:
    profile-enabled: true    # 需同时 mem0.enabled=true 才装配画像服务/注入段
    profile-file: user-profile/user-profile.md   # 仅旧画像迁移输入
    mem0:
      enabled: true          # 用户级记忆总开关
      base-url: ${MEM0_BASE_URL:http://127.0.0.1:8888}
      api-key: ${MEM0_API_KEY:}
      search-enabled: true   # 自动记忆只读不写时关 write-enabled
      write-enabled: true
      top-k: 5
      max-chars: 1200
      connect-timeout-ms: 2000
      read-timeout-ms: 3000
    write-queue-size: 200    # 自动写入异步队列
    dedupe-capacity: 1024    # 同 turnId 去重窗口
```

也可用环境变量覆盖开关：`APP_MEMORY_MEM0_ENABLED=true`。

`mem0.enabled=true` 但 `base-url` / `api-key` / 数值配置缺失时，插件装配直接失败（错误信息不含密钥）。
`Mem0Config` 始终创建客户端，所以关闭 mem0 时应用仍可启动；只是显式记忆服务返回不可用，插件/注入段/画像不装配。

## 3. source 语义与注入顺序

| source | 写入方 | 用途 | 注入 |
|---|---|---|---|
| `explicit` | `remember` 工具 / CLI / `POST /api/memories` | 用户明确要求记住的事实 | order 140 显式记忆段 |
| `profile` | `UserProfileService` 定时提炼 | 模型推断的软偏好，按 key 合并 | order 150 画像段 |
| `auto` | `TurnPersistence` 成功轮异步投递 | 对话自动抽取的事实 | order 145 长期记忆段 |

冲突优先级：**显式记忆 > 长期记忆 > 画像 > 会话摘要**。

`Mem0Section` 的检索强制带 `memory_source=auto`，避免 explicit/profile 在两段重复注入。

应用 metadata 约定：

| key | 用途 |
|---|---|
| `memory_source` | `explicit` / `profile` / `auto` |
| `memory_status` | `active` / `deleted`（mem0 物理删除之外保留审计） |
| `memory_key` | 同 key 覆盖的稳定标签 |
| `memory_created_at` / `memory_updated_at` | 创建 / 更新时间（ISO-8601） |
| `memory_expires_at` | 精确过期时间；状态在 Java 读取时计算 |
| `memory_deleted_at` | 软删时间 |
| `origin` / `priority` / `session_id` / `legacy_id` | 来源、注入优先级与迁移信息 |

`created_at` / `updated_at` / `expires_at` / `deleted_at` 是 mem0 自身保留键，会被丢弃；应用侧统一使用
`memory_*` 前缀，避免时间字段丢失后列表排序与过期判定漂移。

## 4. 显式记忆验收

1. 对话里说：「记住：我的车牌是沪A12345」
2. 日志出现 `[memory] 已记住 id=... key=... source=user`
3. 新开会话问「我的车牌是什么？」：回答带沪A12345，order 140 段命中
4. `GET /api/memories?status=active` 能看到该条，`id` 为 mem0 字符串
5. 同 key 再说「记住：我的车牌是沪B00001」：旧条变 deleted，新条 active
6. `DELETE /api/memories/{id}`：软删保留审计，列表 `status=deleted` 可见

mem0 关闭时：`POST /api/memories` / `remember` 返回明确不可用错误；`GET /api/memories` 返回空列表。

## 5. 画像验收

1. 开启 `profile-enabled` 与 `mem0.enabled`，等待一个空闲会话超过 `profile-idle-minutes`
2. 下一轮扫描日志出现 `[memory-profile] 会话 N 增量提炼完成`
3. `system prompt` 的画像段来自 mem0 `source=profile` 渲染，不再读取 `user-profile.md`
4. mem0 同步失败时日志 `mem0 画像同步失败，跳过游标推进`，下轮重试；不会写回本地文件

## 6. 旧数据迁移

启动就绪后 `Mem0LegacyMemoryImporter` 异步执行：

- MySQL `memory` 表：以旧主键作为 metadata `legacy_id`，重复启动只补缺失；旧行不删除。
- 本地 `user-profile.md`：仅当 mem0 没有任何 profile 条目时导入，之后只作为迁移输入，不再运行时读写。
- 迁移失败只告警，下次启动重试；MySQL 表暂不 drop，避免迁移失败丢数据。

验证幂等：连续重启两次，日志第二次新增 `explicit 0 条`。

## 7. 关闭与故障降级

`mem0.enabled=false` 重启：

- 自动记忆不写入、order 145 段不装配；
- 显式记忆接口仍装配但明确不可用/空；
- 画像服务与画像段不装配；
- 会话级快照/摘要/归档不受影响。

停掉 mem0 服务后发起对话：用户仍收到正常回答；日志出现 `[memory] ... result=error`，
单轮额外等待不超过 `read-timeout-ms`。

## 8. 排障

| 现象 | 排查 |
|---|---|
| 启动报配置错误 | `mem0.enabled=true` 时 `base-url` / `api-key` / 数值是否为空 |
| 日志 401 | `MEM0_API_KEY` 是否为该实例有效 key |
| 永远无召回 | `search-enabled`、该 `user_id` 是否已有 `source=auto` 记录 |
| 写入重复 | 确认只经 `TurnPersistence.writeBackBoth` 投递；检查 `dedupe-capacity` |
| 同 key 覆盖后出现两条 active | 日志 `op=update result=error`：RestClient 的 PATCH 是否被 `HttpURLConnection` 拒绝；本项目用 JDK HttpClient 且固定 HTTP/1.1 |
| 列表时间每次都在变 | 检查读到的 metadata 是否为 `memory_created_at`；旧键 `created_at` 会被 mem0 丢弃 |
| 显式记忆 400 | mem0 是否关闭、内容是否超 1000 字、key 是否超 64 字 |
| 画像段为空 | `profile-enabled` 与 `mem0.enabled` 是否同时为 true、mem0 是否有 profile 条目 |
| 迁移无新增 | `legacy_id` 是否已存在；查 `[memory-migration]` 日志 |
| 记忆页显示「插件暂不可达」 | 确认 8888 `/health`；后端日志 `op=list result=error` |
| 记忆页记录时间为「时间未知」 | 旧记录没有 `memory_created_at`（mem0 曾丢弃 `created_at`），属展示兜底，不影响状态 |
| 画像行没有删除按钮 | 预期：画像由系统维护，手工删除会被下一轮提炼重建 |
| CLI 用户串记忆 | `cli` / `anonymous` 是共享标识，需要区分用户标识 |
| Chroma 不支持 keyword search | 正常：Chroma 只做语义检索，BM25 混合检索被关闭 |
| spaCy 未安装 | 可选优化，不影响写入/召回；需要时 `pip install mem0ai[nlp]` |

## 9. 与内置记忆的边界

- 会话级：快照、滚动摘要、归档与 `recall_history` 依赖精确上下文与裁剪游标，继续留在内置 MySQL/快照。
- 用户级：显式事实、画像、自动抽取统一落 mem0，不再使用 MySQL `memory` 表或本地画像文件作为运行时权威。
- mem0 自存数据，本项目不新增数据库迁移；`memory` 表仅保留为迁移源。

## 10. Web mem0 插件记忆页

入口：`/memory`。页面读取 `GET /api/memories/plugin?limit=200`，后端再调 mem0 共享作用域
`user_id=default&agent_id=shared`，浏览器不直连 8888。

页面能力：

- 概览：总记录 / 显式 / 画像 / 生效条数。
- 三个视图：记忆时间线（全部）、长期记忆（显式）、事实库（画像）；切换后左侧列表与右侧详情同步。
- 时间线按写入日期分组，选中记录后右侧显示记忆详情。
- 状态筛选：全部 / 生效 / 已过期 / 已删除；搜索正文、`memory_key` 或会话号（英文不区分大小写）。
- 详情展示来源、状态、key、创建时间、优先级、会话、原始 `metadata` 和上下文注入预览。
- 显式记录：可新增、软删；软删后只在「已删除」状态可见。
- 画像记录：只读，不显示删除入口。
- 右下角显示插件状态、作用域、读取上限与最近刷新时间；读取上限 200，记录达到上限时提示截断。

`enabled=false`（mem0 关闭）时页面显示未启用说明并禁用写入；`reachable=false`（服务不可达）显示错误，
不会把空列表伪装成「没有记忆」。
