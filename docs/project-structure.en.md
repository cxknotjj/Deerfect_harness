# Project Structure

> Full version of the README "Project Structure" section: multi-module layout plus the complete `server` module directory tree with per-file notes.

---

## Maven Modules

| Module | Responsibility | Depends on |
|---|---|---|
| `deerfect-api` | Shared contracts for channels and core: `contract.api` (callable ports), `contract.spi` (implementation SPIs), `contract.model` (port payloads), `view` (outward DTOs) | no reactor-internal deps |
| `deerfect-server` | Spring Boot main service, core implementation, fat-jar host | compile → `deerfect-api`; runtime → `channel-qq` |
| `channel-qq` | QQ channel (NapCat/OneBot 11): client / events / replies / persistence | compile → `deerfect-api` |
| `deerfect-cli` | Terminal client, pure HTTP + SSE | compile → `deerfect-api` |
| `wms-mcp-adapter` | Domain MCP adapter example | independent |

> Rule: core (`deerfect-server`) must not reference `channel.qq` at compile time (enforced by `com.dark:channel-qq:*:*:compile`); new channel output controls go through `ReplyPostProcessor` without touching core.

---

Classic layered architecture (Controller → Service → Mapper/Entity), with the domain model grouped under the `domain` parent package. The tree below is the **`deerfect-server` module** (`deerfect-server/src/main/java/com/dark/javaHarness/`):

<details>
<summary><b>📂 Click to expand the full directory tree</b></summary>

```text
deerfect-server/src/main/java/com/dark/javaHarness/
├── JavaHarnessApplication.java   # Spring Boot entry (@MapperScan("com.dark.javaHarness.mapper") scans core only; channel mappers are scanned by channel-qq itself)
├── controller/                   # Presentation layer: REST endpoints + SSE streaming
│   ├── ChatController.java       # Chat endpoints (/api/chat, /stream, /resume, /goal-status)
│   ├── HarnessController.java    # Management endpoints (agents / submit / goals / sessions / session-bound agent)
│   ├── KnowledgeAdminController.java # Knowledge-base management (document list / upload / delete / incremental sync)
│   ├── LlmCallController.java    # LLM call observability queries (/api/llm-calls)
│   ├── ToolCallController.java   # Tool-call observability queries (/api/tool-calls)
│   └── KbRetrievalController.java # RAG retrieval observability queries (/api/kb-retrievals)
├── service/                      # Business layer (interfaces + impl/)
│   ├── GoalService.java          # Goal ledger (AgentService/SessionService/ChatService/SessionBindingCleaner ports live in deerfect-api)
│   ├── RouteJudge.java           # Main-agent routing decision (SIMPLE / COMPLEX)
│   ├── AgentConfigProvider.java  # Reads agent runtime config (model name from route primary member)
│   └── impl/                     # Implementations (AgentServiceImpl / ChatServiceImpl / SessionServiceImpl / SseEncoder etc.)
│       ├── ChatServiceImpl.java  # Chat facade (only chat/streamReactive/resume dispatch)
│       ├── ChatTurnExecutor.java / ChatStreamPipeline.java  # Sync execution / streaming & SSE
│       ├── RouteDecider.java / TurnPersistence.java / ReplyDecorator.java  # Routing & prefetch join / session persistence / reply decoration
│       ├── SessionSnapshotStore.java  # Session snapshot store: single-row JSON read / append / trim / archive / serialize-retry / FOR UPDATE lock
│       ├── SessionHistoryArchiveService.java  # Archive search backend for recall_history (current = session-scoped / all = cross-session, time-desc)
│       ├── ScheduleServiceImpl.java / GoalRetryScheduler.java  # Cron dispatch to goals / backoff retry of failed goals
│       └── route/                # LlmRouteJudge (main-agent routing decision) / LlmSemanticTriggerJudge (channel semantic trigger)
├── advisor/                      # Spring AI Advisor interceptors (cross-cutting agent-flow management)
│   ├── ContextAssemblingAdvisor.java  # Context assembly: filter / token-budget truncation / role normalization
│   └── PromptBudgetAdvisor.java  # Prompt section budgets (history / user / tool-result truncation)
├── config/                       # Application configuration
│   ├── GoalExecutorConfig.java   # Execution pools: goal-exec- background goal pool + mvc-async- MVC async slot
│   ├── ContextBudgetProperties.java  # Unified context budget config (app.context.*; yaml is the single source of numbers)
│   ├── knowledge/                # RAG knowledge-base wiring
│   │   ├── KnowledgeProperties.java  # RAG knowledge-base config carrier (app.knowledge.*)
│   │   └── KnowledgeConfig.java      # Knowledge-base wiring: vector datasource / embedding model / PgVectorStore (conditional + lazy connections)
│   ├── datasource/               # Datasource & MyBatis-Plus wiring
│   │   ├── PrimaryDataSourceConfig.java  # Explicit primary (MySQL) datasource declaration (@Primary; Flyway/MyBatis ownership with multiple datasources)
│   │   └── MybatisPlusConfig.java    # MyBatis-Plus configuration (pagination etc.)
│   └── agent/                    # Agent configuration & assembly
│       ├── ChatAgentConfig.java      # Registers agent beans + orchestration checkpoint store
│       ├── ChatClientFactory.java    # Builds OpenAI-compatible ChatClient per provider + endpoint
│       └── ThinkingSwitchChatModel.java  # Injects thinking switch when default_params.thinking_mode=off
├── prompt/                       # Prompt assembly pipeline (shared by both paths)
│   ├── PromptAssembler.java      # Five-section system prompt (role / tool index / discipline / output / skill)
│   ├── MemoryPolicy.java         # Per-role session-memory injection matrix
│   ├── SkillManager.java / SkillRepository.java  # Markdown skill library assembly (injected on demand)
│   ├── ToolLazyManager.java      # Two-phase lazy tool-schema loading (lightweight index → expand_tool)
│   └── PromptSection.java / SkillSectionProvider.java  # Section model and skill extension point
├── mapper/                       # Data access: MyBatis-Plus mappers
│   └── AgentMapper / GoalMapper / SessionMapper / SessionMessageMapper / ModelProviderMapper
│       / LlmCallLogMapper / ToolCallLogMapper / KbRetrievalLogMapper / McpServerLogMapper / KbDocumentMapper
│       (the OneBot session-binding mapper lives in the channel-qq module)
├── domain/                       # Domain model (parent package)
│   ├── RouteDecision.java        # Routing decision enum (SIMPLE / COMPLEX)
│   ├── LlmCallLog.java           # Observability record of one LLM call (latency/tokens/outcome)
│   ├── KbRetrievalLog / McpServerLog / ToolCallLog  # Remaining observability records
│   └── entity/                   # DB entities (agent / goal / session_message / llm_provider / llm_model / llm_route / observability log tables)
├── enums/                        # Shared constants: AgentConstants (GoalStatus → contract.model, SseProtocol → view)
├── exception/                    # Global exception handling (@RestControllerAdvice, uniform {code, message})
├── agent/                        # Agent abstractions, orchestration & LLM calls
│   ├── Agent.java / AgentRegistry.java    # Agent interface and registry
│   ├── AgentFactory.java           # Agent variant factory (agentic switch → ReAct / ChatClient; registry only routes)
│   ├── AgentScopeGeneralAgent.java # Agentic path: AgentScope ReAct reasoning-action loop
│   ├── agentic/                    # Agentic path adapters
│   │   ├── AgentScopeModelFactory.java  # Agent route primary member → AgentScope OpenAI-compatible Model
│   │   └── SpringAiToolBridge.java      # Spring AI ToolCallback → AgentScope ToolBase (MCP/sandbox reuse)
│   ├── GeneralAssistantAgent.java  # Agentic path fallback: ChatClient single-model chat (true token-by-token stream)
│   ├── AgentChatCaller.java        # LLM call lifecycle facade (call/stream retry loops, cancellation interception, observation recording)
│   ├── AgentChatPipeline.java      # Streaming pipeline core (streamAttempt/streamCore/tokenStream + watchdog idle timeout / frame accounting / empty-response guards)
│   ├── CallContext.java            # Observation value object (llm_call_log parameter bundling, shared by call/stream)
│   ├── CallSpecAssembler.java      # Role-based assembly policy (MemoryPolicy injection / maxTokens tiers / attachment list)
│   ├── AgentRequestSpecFactory.java  # Shared request-assembly factory (system / memory injection / tool decoration / output tier)
│   ├── LlmRetry.java               # LLM call retry policy
│   ├── RagPrefetcher.java          # RAG entry prefetch pool (shared by entry & orchestration; KB binding resolution)
│   ├── ProgressLine.java           # Progress line wire protocol (MARK+stage+SEP+detail) codec
│   └── BranchProgressListener.java # Subtask outcome broadcaster (shared with Graph)
├── graph/                        # Graph orchestration path (Lead → parallel experts → aggregation)
│   ├── MultiAgentGraphAgent.java   # Graph facade (execute/stream/resume entries; engine in engine/ParallelOrchestrationEngine)
│   ├── OrchestrationNodes.java     # Orchestration node impls (lead/subtask/aggregate + predict* bridges + streaming aggregation guard)
│   ├── LeadOutputParser.java       # Lead decomposition JSON parsing (subtask count + expert dispatch whitelist)
│   ├── OrchestrationBudget.java    # Orchestration budget ledger (AtomicLong shared accounting + degradation note)
│   ├── MultiAgentStreamPipeline.java  # Orchestration streaming pipeline (progress lines → SSE events)
│   ├── ThinkingThrottle.java       # Thinking-delta frame throttle
│   └── engine/                     # OrchestrationEngine / ParallelOrchestrationEngine / OrchestrationState / EngineEvent
├── state/                        # Execution state and checkpoint/resume
│   ├── OrchestrationStage.java / OrchestrationCheckpoint.java / CheckpointSelector.java
│   └── persistence/              # OrchestrationCheckpointStore / OrchestrationCheckpointEntity
├── observability/                # Observability (recorders + queries + request logging)
│   ├── LlmCallRecorder / KbRetrievalRecorder / McpServerRecorder  # Async persistence of the three observation tables
│   ├── LlmCallObserver / LlmRequestLogAdvisor  # Call-side accounting and request-start logging
│   ├── ObserveQueryService / ObserveQueryServiceImpl  # Unified three-table queries (controllers never touch mappers)
│   ├── ObservabilityLogCleaner  # Observation-table retention (llm/tool/kb/mcp, 90d default)
│   └── DataRetentionCleaner  # Business-data retention (archive / terminal goals + cascaded checkpoints, 180d default)
├── validation/                   # Pure rules (stateless, no DB access)
│   ├── FileNameRules.java        # Upload filename / size / kb naming
│   └── ProviderRules.java        # provider / apiUrl / model-name format
├── knowledge/                    # RAG knowledge base
│   ├── KnowledgeDocumentScanner.java  # Knowledge directory scan (.md/.txt, front-matter titles, bad files skipped)
│   ├── MarkdownChunker.java      # Paragraph-aware splitting (~700 chars + overlap, pure function)
│   ├── KnowledgeService(Impl).java  # Incremental ingestion (mtime compare, delete-then-write) / delete / paging / search
│   └── KnowledgeRetriever.java   # Retrieval injector: user text → top-k hits → 【出处N】knowledge section (budget-truncated)
├── channel/qq/                   # Moved out to the standalone `channel-qq` module (NapCat/OneBot 11, conditional on napcat.enabled)
├── memory/                       # User-level long-term memory (mem0 is the only store) + session summary
│   ├── UserProfileService.java   # Incremental extraction from idle sessions → key-merged patch → Mem0ProfileStore (no local file writes)
│   ├── UserProfileSectionProviderImpl.java  # Profile section injected into general/lead system prompts (order 150)
│   ├── SessionSummaryService.java  # Rolling summary of trimmed turns, cursor-based incremental merge (P2-3)
│   ├── MemoryWriteDispatcher.java  # Async dispatch after successful turns (single thread + bounded queue + turnId dedupe)
│   ├── ExplicitMemorySectionProviderImpl.java  # Explicit-memory section (order 140, before long-term/profile)
│   └── mem0/                     # mem0 user-memory implementation (client/store/service/profile/migration/order-145 section)
├── deerfect-cli/                  # Moved out to the standalone `deerfect-cli` module (`deerfect-cli/src/main/java/com/dark/javaHarness/cli`, pure HTTP to 8080)
└── tool/                         # Tools
    ├── WebTools.java             # Web fetch facade (fetchUrl: fetch + 30-min content cache + query-relevant clipping)
    ├── HtmlToMarkdown.java / ContentRelevance.java  # Noise removal / main-content Markdown extraction / query-intent clipping
    ├── SandboxToolProvider.java  # Container-level sandbox tools (Python/Shell/file + browser; bounded lazy init, graceful degradation)
    ├── McpToolProvider.java / McpConfigParser.java  # MCP tool access (multi-server lazy connect, failure isolation) / mcp-config.json parsing
    ├── McpServerTools.java       # Demo tools exposed by the in-process MCP server (Streamable-HTTP /mcp)
    ├── ToolAssignments.java      # Tool assignment table: per-expert toolsets (dual-channel injection, least privilege)
    ├── ToolCallBudget.java / ToolCallTracer.java    # Tool count/result hard budget / start-stop progress lines
    ├── ToolCallbackDecorator.java / ToolDecorationContext.java  # Pluggable decorator interface & context (Ordered chain)
    ├── ToolObservationDecorator.java / ToolBudgetDecorator.java / ToolLazyLoadDecorator.java / SkillMetaToolDecorator.java  # Default decorator chain (observation 100 → budget 200 → lazy-load 300 → meta-tool 400)
    ├── DefaultToolDecorators.java  # Default decorator-chain factory (single source of truth; new decorator = new class + one registration line)
    ├── TokenEstimator.java       # Project-wide token estimation standard
    ├── builtin/history/RecallHistoryTools.java  # recall_history: archive retrieval by keyword / message id (scope=current|all)
    ├── builtin/memory/MemoryTools.java  # remember / forget / list_memories: explicit memory read-write
    └── DemoTools.java            # Demo toolset (time / calculator / weather)
```

</details>

> [!NOTE]
> **Layer responsibilities**: `controller` handles REST/SSE and carries no business logic; `service` orchestrates the core logic (interfaces separated from implementations); `mapper` / `domain.entity` handle database reads, writes and mapping. Runtime concerns live in dedicated packages: `agent` (Agentic executor), `graph` (Graph orchestration), `state` (checkpoint/resume), `observability` (observation persistence and queries), `validation` (pure rules).


## Database Migrations (Flyway, V1–V11)

`deerfect-server/src/main/resources/db/migration/` — applied automatically at startup. **Never edit an applied script**: a changed checksum blocks startup until `flyway repair` (or a manual checksum fix in `flyway_schema_history`).

| Version | Purpose |
| --- | --- |
| V1 | Initial schema (sessions / goals / agents / observability tables) |
| V2 | Nailong TTS tool config |
| V3 | `session_message_archive` (sink for budget-trimmed messages) |
| V4 | `goal.last_progress_at` |
| V5 | `recall_history` tool assignment |
| V6 | `goal.channel` |
| V7 | `agent_schedule` cron table |
| V8 | `schedule.notified_at` push idempotency marker |
| V9 | Goal retry columns (`agent_name` / `retry_count` / `next_retry_at`) |
| V10 | Incremental profile distillation (`profile_extracted_at` / `last_extracted_message_id` replaces the one-shot lock) |
| V11 | `idx_archive_time(archived_at, id)` for `scope=all` cross-session time-desc recall |
| V12 | `session_summary` rolling conversation summary (cursor `covered_message_id`) |
| V13 | `memory` explicit-memory table (key / content / source / expires_at / soft delete) + `memory` tool group for general/lead |
| V14 | `delivery_outbox` delivery outbox (PENDING/SENT/DEAD, per-hop attempts + claim lease; failures retried and auditable) |

---

[⬅ Back to README](../README.md)
