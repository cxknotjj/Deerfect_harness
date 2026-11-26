# ADR：用户级长期记忆统一到 mem0

- 日期：2026-11-25
- 状态：Accepted
- derived-from: `specs/002-mem0-user-memory`

## 背景

项目此前有三套用户级记忆：

- MySQL `memory` 表：显式记忆，支持 key 覆盖、过期、软删。
- 本地 `user-profile/user-profile.md`：模型提炼的画像，定时增量合并。
- mem0 `source=auto`：对话自动抽取，作为 order 145 长期记忆段。

三套存储各有独立生命周期，显式记忆与画像的注入顺序靠 prompt 文案维持，运维也需要同时备份数据库与文件。
mem0 已具备 `add/get_all/get/update/delete` 与 metadata，足以承载用户级条目，但不能接管会话原文、归档和滚动摘要。

## 决策

1. 用户级长期记忆统一落 mem0，用 metadata `memory_source` 区分：
   - `explicit`：用户明确要求记住的事实，保留 key 覆盖、过期、删除、优先级。
   - `profile`：自动提炼的偏好，保留确定性 key 合并与画像视图。
   - `auto`：对话自动抽取，保持不变。
2. 删除 MySQL `MemoryServiceImpl` / `MemoryMapper` / `MemoryEntity` 与本地画像文件运行时读写；
   `MemoryService` 只保留 `Mem0MemoryService` 一个实现。
3. mem0 关闭时：
   - 显式记忆 `remember` 抛可读 `IllegalArgumentException`，读方法返回空/0/false，不回退旧实现；
   - 画像服务与画像段不装配；
   - 自动记忆插件/段不装配；
   - 应用仍可启动。
4. 旧数据迁移：`Mem0LegacyMemoryImporter` 启动就绪后异步执行，MySQL 主键作为 `legacy_id` 幂等；
   本地画像文件仅在 mem0 profile 为空时导入。MySQL `memory` 表暂不 drop，保留为迁移源。
5. 检索隔离：`Mem0Section` 只召回 `source=auto`，显式记忆与画像分别由 order 140/150 段注入，避免重复。
6. Web「记忆」页经后端 `GET /api/memories/plugin` 读取 mem0 共享作用域，不直连 8888；显式保留补录/软删，
   画像只读；页面状态与 metadata 由后端统一映射。

## 后果

- 正面：用户级记忆只有一个存储与一套元数据；重启/备份/排障只需关注 mem0；显式记忆与画像可以互相独立演进。
- 代价：mem0 成为硬依赖才能使用显式记忆与画像；本地 Chroma 数据需要纳入备份；迁移脚本需要保留一段时间。
- 不再保留兼容层：旧 MySQL 写入路径与画像文件写盘路径直接删除，符合仓库“重构期不留兼容层”的约定。

## 实现约束（2026-11-25 真机联调补充）

- mem0 会丢弃 metadata 中的 `created_at` / `updated_at` / `expires_at` / `deleted_at` 保留键；应用统一改用
  `memory_created_at` / `memory_updated_at` / `memory_expires_at` / `memory_deleted_at`，否则时间字段丢失后
  列表排序与过期判定会漂移。
- 软删走 `PATCH /memories/{id}`：`SimpleClientHttpRequestFactory` 基于 `HttpURLConnection` 不支持 PATCH，
  必须用 JDK HttpClient 并固定 HTTP/1.1（mem0/uvicorn 不支持 h2c upgrade）。
- 同 key 覆盖前先核对 active 条数；软删成功数不足时中止写入，避免同一 key 出现两条 active。
- 容器内同时存在知识库的 `vectorJdbcTemplate`，迁移器必须按名注入主库 `primaryJdbcTemplate`，不能按类型注入。

## 被否决的方案

- **保留 MySQL 作为 fallback**：会造成双写/双读与状态不一致，用户已明确只保留 mem0。
- **把会话原文/摘要迁入 mem0**：依赖精确消息 ID、裁剪游标与归档事务，mem0 的语义检索不适合。
- **让 mem0 自动 infer 显式记忆**：会把用户声明改写/合并，无法保证 key、过期与删除语义；显式写入固定 `infer=false`。
- **画像继续写本地文件**：文件与 mem0 会出现两个权威源，画像注入与提炼游标无法保持一致。
