# specs 归档

保存已完成的 spec。新归档按 Spec Kit 格式放 `NNN-slug/`（`spec.md` / `plan.md` / `tasks.md` / `research.md` / `contracts/`）。

## 新归档（Spec Kit）

| 目录 | 标题 | 结论 | 归档日期 |
| --- | --- | --- | --- |
| `001-plugin-mem0-memory` | 插件机制与 mem0 长期记忆 | 已实施；本地 mem0 服务（plugin-mem0-local）+ 插件扩展点，应用级跨会话召回验证通过 | 2026-11-24 |
| `002-mem0-user-memory` | 用户级长期记忆统一到 mem0 | 已实施；显式/画像收敛到 mem0，删除 MySQL 实现与画像文件运行时读写，legacy_id 幂等迁移；全量 verify + pytest + 前端测试通过 | 2026-11-25 |
| `003-mem0-memory-page` | Web mem0 插件记忆页 | 已实施；记忆页改为插件共享作用域只读检查台，来源/状态/搜索/metadata + 显式新增软删；全量 verify 与 26 条 Chrome e2e 通过 | 2026-11-25 |

## 历史归档（旧格式，30 份）

旧流程产物，目录名即主题，每份含 `spec.md` / `tasks.md` / `checklist.md`；结论以各自 `spec.md` 开头为准。

- `add-delete-session`
- `add-ds-harness-ui-replica`
- `add-dynamic-subagent-briefs`
- `add-history-message-time`
- `add-kb-retrieval-log`
- `add-qq-emoji-replies`
- `add-rag-bypass-timeout-prefetch`
- `add-self-contained-web-mvp`
- `add-stream-limit-and-complex-fallback`
- `add-subagent-tool-packs`
- `add-subtask-rag-prefetch`
- `add-tavily-web-search-mcp`
- `add-thinking-pass-through`
- `add-tool-call-mcp-logging`
- `add-tool-calls-query-endpoint`
- `add-trace-attempt-token-stats`
- `add-trace-observability-columns`
- `add-turn-trace-observability`
- `add-web-ui-features`
- `add-wms-mcp-adapter`
- `enhance-knowledge-base`
- `fix-config-defaults`
- `fix-optimization-review`
- `least-privilege-tool-assignment`
- `refactor-agent-chat-caller`
- `refactor-maven-multi-module`
- `refactor-multi-agent-graph-agent`
- `refactor-tool-decorator-chain`
- `register-route-judge-agent`
- `unify-token-budget`
