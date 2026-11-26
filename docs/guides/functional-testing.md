# 功能测试说明

> 本文档介绍 Harness 各模块的功能测试内容：每个模块测什么、怎么测、边界在哪。
> 测试代码位于 `src/test/java`，与业务代码同步演进；本文以实际编码为准。
> 更新日期：2026-11-06。

***

## 一、总览

> 2026-11-12 全量实跑 1474 例（1 skip）：deerfect-api 52、deerfect-server 1082、channel-qq 85、channel-email 15、channel-feishu 152、deerfect-cli 30、wms-mcp-adapter 58。类数与逐类明细以各模块 `target/surefire-reports` 为准，下方表格为历史整理版本。

**入口与异常**

| 测试类 | 覆盖功能域 | 用例数 |
| --- | --- | --- |
| `ChatControllerTest` | 入口层 SSE HTTP 输出契约 | 2 |
| `HarnessControllerTest` | 管理接口（新建会话/切换会话 Agent） | 4 |
| `KnowledgeAdminControllerTest` | 知识库管理接口（列表/上传/删除/同步） | 12 |
| `GlobalExceptionHandlerTest` | 全局异常响应结构（含流式超限/断连） | 8 |
| `ModelQuotaExceptionTest` | 配额类硬错误识别与人话转换（402/403） | 6 |
| `ModelAuthExceptionTest` | 鉴权类硬错误识别（401） | 4 |
| `JavaHarnessApplicationTests` | Spring 容器冒烟（contextLoads） | 4 |
| `ContextCompositionControllerTest` | 会话上下文构成监控端点 | 2 |
| `SkillControllerTest` | 技能管理端点 | 1 |
| `MemoryControllerTest` | 显式记忆接口（状态过滤 / 来源固定 manual / 删除校验） | 7 |

**配置与安全**

| 测试类 | 覆盖功能域 | 用例数 |
| --- | --- | --- |
| `ChatTimeoutPropertiesTest` | 聊天超时配置绑定与兜底 | 4 |
| `ContextBudgetPropertiesTest` | 上下文预算配置（clamp / 0=不限） | 3 |
| `StreamConnectionLimiterTest` | 流式连接数上限计数 | 4 |
| `ClientAbortLogFilterTest` | 断连日志降噪过滤器 | 8 |
| `ApiTokenFilterTest` | 机器通道鉴权（X-API-Token 双通道） | 8 |
| `AuthControllerTest` | 口令登录/登出（失败限流锁定） | 8 |
| `AuthControllerFailureCleanupTest` | 登录失败计数按窗口清理（过期清除 / 锁定中保留） | 3 |
| `LoginStateStoreTest` | 登录态存储（滑动续期/吊销） | 6 |
| `ChatClientFactoryTest` | ChatClient 工厂 API Key 解析（yaml 映射/环境变量回退） | 5 |
| `LlmClientRegistryTest` | 按 model_id 缓存/失效/热替换（不按模型名查找） | 5 |
| `ModelResolverTest` | 路由成员顺序、禁用过滤、空路由 | 5 |
| `LlmAdminServiceTest` | 管理面校验、热更新失败、路由连通性分类 | 11 |
| `ThinkingSwitchChatModelTest` | 思考开关模型层注入（enable_thinking 显式声明优先） | 5 |
| `ArchitectureTest` | 分层依赖、LLM 表访问边界与客户端隔离守卫 | 8 |

**契约层（deerfect-api）**

| 测试类 | 覆盖功能域 | 用例数 |
| --- | --- | --- |
| `AgentServiceContractTest` | AgentService 端口行为契约 | 6 |
| `GoalStateMachineTest` | Goal 状态机迁移合法性 | 9 |
| `PortSignatureGuardTest` | 端口方法签名快照（防契约漂移） | 3 |
| `SessionServiceContractTest` | SessionService 端口契约（含内存替身） | 10 |
| `ViewDtoJsonContractTest` | 视图 DTO 的 JSON 序列化契约 | 12 |

**Service 层**

| 测试类 | 覆盖功能域 | 用例数 |
| --- | --- | --- |
| `ChatServiceImplTest` | 聊天用例编排（会话/记忆/SSE/路由/进度/会话 Agent 同步） | 47 |
| `AgentServiceImplTest` | Agent 执行路由与 Goal 生命周期 | 19 |
| `GoalServiceImplTest` | 启动清理僵尸 RUNNING 目标（保证 /resume 不被 409 拦截） | 7 |
| `SessionServiceImplTest` | 会话切换 Agent + 删除会话（软删/快照清理/渠道绑定端口清理） | 28 |
| `AgentConfigProviderTest` | agent 表配置读取（id→名称映射/模型+提示词） | 21 |
| `ProviderAdminServiceImplTest` | 供应商映射管理（新增/更新/热刷新） | 7 |
| `LlmRouteJudgeTest` | 主 Agent 前置判断（LLM 分流） | 18 |
| `RagPrefetcherTest` | RAG 入口预取 | 12 |
| `LlmCallRecorderTest` | LLM 调用观测（token 估算/异步落库/失败隔离） | 10 |
| `ObservabilityLogCleanerTest` | 观测表保留期清理 | 5 |
| `ObserveQueryServiceImplTest` | 观测查询收口（三表过滤/limit 收敛/id 倒序） | 6 |
| `GoalRetrySchedulerTest` | 失败 Goal 退避重投排期 | 5 |
| `MessageSenderRegistryTest` | 主动推送渠道路由（channel:target / 降级） | 7 |
| `ProviderRulesTest` | 服务商配置规则 | 4 |
| `ScheduleServiceImplTest` | 定时任务扫描 / cron 校验 / 推进 | 19 |
| `StaleGoalWatchdogTest` | 停滞 Goal 标记 FAILED | 3 |
| `DataRetentionCleanerTest` | 业务数据保留期（归档分批 / 目标级联删检查点 / 失败不抛） | 5 |
| `Mem0ClientTest` | mem0 REST 契约（search/add/list/get/update/delete、source 过滤、错误降级） | 11 |
| `Mem0MemoryServiceTest` | 显式记忆唯一实现（校验 / 同 key 覆盖 / 关闭降级） | 7 |
| `Mem0UserMemoryStoreTest` | mem0 仓储（metadata 映射 / 状态计算 / 软删 / legacy） | 6 |
| `Mem0ProfileStoreTest` | 画像视图渲染与确定性 diff（同 key 更新 / 删除 / 无 key 旧条目） | 7 |
| `Mem0LegacyMemoryImporterTest` | 旧 MySQL/画像文件迁移（legacy_id 幂等 / 空正文 / 仅空画像导入） | 5 |

**Agent 层（调用与编排）**

| 测试类 | 覆盖功能域 | 用例数 |
| --- | --- | --- |
| `AgentChatCallerTest` | 编排调用器（工具幻觉容错重试/异常透传） | 22 |
| `AgentChatCallerRetryTest` | 编排调用器失败自动重试（指数退避） | 5 |
| `AgentChatPipelineTest` | 流管道核（watchdog/帧记账/空响应防御） | 6 |
| `AgentRegistryTest` | Agent 注册表（表驱动自动注册/内部角色排除） | 10 |
| `AgentFactoryTest` | Agent 变体工厂（agentic 开关 → ReAct / ChatClient） | 2 |
| `GeneralAssistantAgentTest` | Agentic 路径回退（ChatClient）真·逐 token 透传契约 | 7 |
| `GeneralAssistantAgentScaffoldTest` | Agentic 路径回退装配脚手架 | 7 |
| `LlmCallObserverTest` | 调用观测值对象（估算标记/usage 帧） | 2 |
| `LlmErrorClassifierTest` | 4xx 客户端错误分类（连接池失效判定） | 4 |
| `LlmRequestLogAdvisorChainTest` | 请求日志 advisor 链 | 1 |
| `LlmRetryTest` | LLM 重试策略（可重试判定/退避/耗尽抛错） | 12 |
| `ProgressLineTest` | 进度行线协议编解码 | 4 |
| `MultiAgentGraphAgentTest` | Graph 编排路径多 Agent 编排 + 流式进度 + 记忆注入 + 断点续跑 | 43 |
| `BranchProgressListenerTest` | 并行分支钩子旁路（结局登记/串行发射） | 4 |
| `LeadOutputParserTest` | lead 拆解 JSON 解析（专家白名单/brief） | 13 |
| `ThinkingThrottleTest` | 子任务思考内容合帧节流 | 5 |
| `AgentScopeGeneralAgentTest` | Agentic ReAct 路径装配 | 3 |
| `CheckpointSelectorTest` | 断点续跑检查点选择 | 4 |
| `OrchestrationContractTest` | 编排端口契约 | 2 |
| `OrchestrationNodesResolvePacksTest` | 子节点工具包解析 | 5 |
| `OrchestrationStateTest` | 编排状态流转 | 2 |
| `ParallelOrchestrationEngineTest` | 并行编排引擎调度 | 4 |

**Advisor 与 Prompt**

| 测试类 | 覆盖功能域 | 用例数 |
| --- | --- | --- |
| `ContextAssemblingAdvisorTest` | 上下文组装（过滤/归一化/token 预算） | 12 |
| `PromptBudgetAdvisorTest` | 静态 prompt 预算（超限尾部截断+截断标记） | 8 |
| `LlmRequestLogAdvisorTest` | 请求日志拦截器 | 3 |
| `PromptAssemblerTest` | system 提示词分段组装（固定次序/优先级） | 19 |
| `MemoryPolicyTest` | 会话记忆注入的角色策略（lead/general 注入，其余不注入） | 8 |
| `SkillManagerTest` | skill 装配管理（索引段/热重载） | 22 |
| `SkillRepositoryTest` | skill 文件仓库（front-matter 解析） | 19 |
| `ToolLazyManagerTest` | 工具 Schema 延迟加载（轻量包装/同请求自愈） | 13 |
| `ActiveGoalSectionProviderImplTest` | 活跃目标段渲染 | 3 |
| `ContextCompositionAdvisorChainTest` | 上下文构成 advisor 链 | 1 |
| `ContextCompositionAdvisorTest` | 上下文构成快照采集 | 1 |
| `ContextCompositionCalculatorTest` | 分段 token 占比计算 | 2 |
| `ContextCompositionStoreTest` | 上下文构成内存快照 | 4 |
| `TokenEstimatorTest` | token 估算口径 | 2 |

**知识库与记忆**

| 测试类 | 覆盖功能域 | 用例数 |
| --- | --- | --- |
| `KnowledgeRetrieverTest` | 检索注入（混合检索/出处渲染/降级） | 31 |
| `KnowledgeServiceImplTest` | 增量摄取/删除/分页/检索 | 38 |
| `KnowledgeDocumentScannerTest` | 知识目录扫描 | 7 |
| `MarkdownChunkerTest` | 段落感知切分 | 7 |
| `KnowledgeBm25IndexTest` | BM25 内存索引 | 11 |
| `KnowledgeDirectoryWatcherTest` | 目录监听自动摄取（防抖） | 7 |
| `UserProfileServiceTest` | 用户画像增量提炼（消息游标 / 按 key 合并 / mem0 同步失败不推进） | 14 |
| `UserProfileSectionProviderTest` | 画像段注入 | 5 |
| `RecallHistoryToolsTest` | recall_history 工具（scope / 关键词 / ID / 预算） | 9 |
| `SessionHistoryArchiveServiceTest` | 归档检索（会话内 / 跨会话 / 排序 / 上限） | 6 |
| `SessionSummaryServiceTest` | 会话滚动摘要（游标增量合并 / 失败不推进 / 空输出跳过） | 8 |
| `ExplicitMemorySectionProviderTest` | 显式记忆段注入（角色过滤 / 截断 / 优先级提示） | 6 |
| `Mem0SectionTest` | 长期记忆段（仅召回 auto / 截断 / 空段 / 插件缺失降级） | 6 |

**工具层**

| 测试类 | 覆盖功能域 | 用例数 |
| --- | --- | --- |
| `ToolAssignmentsTest` | 工具分配表（双通道/最小权限） | 17 |
| `DefaultToolDecoratorsTest` | 默认装饰链装配 | 2 |
| `SkillMetaToolDecoratorTest` | load_skill 元工具 | 3 |
| `ToolDecorationContextTest` | 装饰上下文 | 1 |
| `ToolLazyLoadDecoratorTest` | 懒加载装饰器 | 2 |
| `ToolBudgetDecoratorTest` | 工具预算装饰器 | 5 |
| `ToolCallBudgetTest` | 工具调用硬预算（超限拦截，返回引导文本） | 7 |
| `ToolCallTracerTest` | 工具调用事件追踪（装饰/schema 透传） | 22 |
| `ToolObservationDecoratorTest` | 工具观测装饰器 | 3 |
| `McpToolProviderTest` | MCP 工具懒连接与失败降级 | 17 |
| `McpConfigParserTest` | MCP 配置解析与 URL 日志脱敏 | 4 |
| `WebToolsTest` | 网页抓取工具 | 16 |
| `SandboxToolProviderTest` | 沙箱探活自愈与工具面重建（无 Docker 不阻塞请求线程） | 17 |
| `EdgeTtsClientTest` | Edge TTS 子进程调用（超时 / 并发） | 8 |
| `FileNameRulesTest` | 文件名安全规则 | 5 |
| `InMemoryVoiceArtifactStoreTest` | 语音工件内存存储 | 4 |
| `SandboxGuardsTest` | 沙箱路径归一化与危险命令拦截 | 12 |
| `TextSanitizerTest` | 文本清洗 | 9 |
| `TextToSpeechToolsTest` | text_to_speech 工具入口 | 7 |
| `MemoryToolsTest` | remember / forget / list_memories（多命中不删 / 参数校验） | 11 |

**QQ 渠道（channel/qq）**

| 测试类 | 覆盖功能域 | 用例数 |
| --- | --- | --- |
| `OneBotEventServiceImplTest` | 事件处理（自消息过滤/@ 触发/限频/会话绑定/分段） | 44 |
| `OneBotEventControllerSignatureTest` | 上报端点签名校验 | 5 |
| `NapCatApiClientImplTest` | NapCat HTTP 客户端 | 11 |
| `EmojiRepliesTest` | 表情包匹配与发送 | 8 |
| `ChannelEventPolicyTest` | 渠道事件准入规则 | 4 |
| `CommandParserTest` | QQ 指令解析 | 4 |
| `MessageDedupCacheTest` | 上报消息去重 | 3 |
| `SentMessageTrackerTest` | 已发送消息追踪（防自回环） | 4 |


**CLI 与 WMS 适配器**

| 测试类 | 覆盖功能域 | 用例数 |
| --- | --- | --- |
| `CallerTokenFilterTest` | WMS 适配器调用方 token 校验 | 6 |
| `ResumeStateStoreTest` | CLI 断点续跑状态读写 | 4 |
| `TerminalInputTest` | CLI 输入（无 TTY 降级） | 5 |
| `TerminalRendererTest` | CLI 流式 Markdown 渲染 | 19 |
| `WmsRestClientTest` | WMS 只读 REST 客户端 | 13 |
| `WmsToolListGuardTest` | WMS 工具白名单守卫 | 4 |
| `WmsToolsTest` | WMS 语义工具集 | 20 |

**合计：1474 个用例（2026-11-12 全量实跑，1 skip；分模块见「总览」）。下方明细表为历史整理版本，类数/用例数以 surefire 报告为准。除 `JavaHarnessApplicationTests` 需本机 MySQL 外，其余不依赖真实 DB/外网。**

***

## 二、运行方式

```bash
# 功能测试说明
mvn -s .mvn/settings.xml test

# 功能测试说明
mvn -s .mvn/settings.xml test -Dtest=MultiAgentGraphAgentTest

# 功能测试说明
mvn -s .mvn/settings.xml test -Dtest=ChatServiceImplTest#streamReactive_shouldMapProgressRowToProgressEvent
```

IDEA 中直接点测试方法旁的绿色按钮即可；报告输出在 `target/surefire-reports/`。

***

## 三、分模块说明

> 本节只展开**代表性模块的核心用例**（非全量清单）：全量以「一、总览」表和 surefire 报告为准，新增用例请先同步总览表。

### 1. `LlmRouteJudgeTest` —— 主 Agent 前置判断

验证「路径判定」这个核心薄环：规则短路 → 灰区 LLM 返回富 JSON（`route/confidence/workstreams/deliverables/reason`）→ 置信度策略收敛，最终决定走 Agentic 还是 Graph 编排（内部枚举 `SIMPLE` / `COMPLEX`）。

| 用例 | 验证点 |
| --- | --- |
| `plan_whenLlmReturnsGraph_shouldKeepGraph` | 返回 `{"route":"graph",...}` → 判定 Graph 路径 |
| `plan_whenLlmReturnsAgentic_shouldReturnAgentic` | 返回 `agentic` → 判定 Agentic 路径 |
| `plan_whenMessageShort_shouldShortCircuitToAgentic` | ≤12 字短消息 → 规则短路 Agentic，**不发起 LLM 调用** |
| `plan_whenMultiWorkstreamPhrase_shouldShortCircuitToGraph` | 多工作流措辞 → 规则短路 Graph，**不发起 LLM 调用** |
| `plan_whenEnglishParallelPhrase_shouldShortCircuitToGraph` | 英文并行措辞（separately/for each 等）→ 规则短路 Graph |
| `plan_whenLlmGraphWithEnoughWorkstreamsAndConfidence_shouldKeepGraph` | Graph + ≥2 工作流 + 置信度达标 → 保持 Graph，字段完整透出 |
| `plan_whenGraphConfidenceBelowThreshold_shouldCollapseToAgentic` | Graph 但置信度 <0.75 → 收敛 Agentic（FALLBACK） |
| `plan_whenGraphConfidenceAtLoweredThreshold_shouldKeepGraph` | 置信度 0.78（新阈值区间）→ 保持 Graph |
| `plan_whenWorkstreamsNearDuplicates_shouldCollapseToAgentic` | 近重复工作流（空格/标点差异）去重后 <2 → 收敛 Agentic |
| `plan_whenGraphHasSingleWorkstream_shouldCollapseToAgentic` | Graph 但工作流 <2 → 收敛 Agentic（FALLBACK） |
| `plan_whenLlmReturnsInvalidJson_shouldFallbackAgentic` | 非 JSON 输出 → 兜底 Agentic |
| `plan_whenCallThrows_shouldFallbackAgenticAndDropPool` | LLM 调用抛异常 → 兜底 Agentic，丢弃黑洞连接池 |
| `plan_whenMessageBlank_shouldReturnAgenticWithoutCall` | 消息为空 → 直接 Agentic，**不发起 LLM 调用** |

**核心设计**：任何失败都兜底 Agentic——「宁可轻量，不阻塞请求」；Graph 只在「多工作流 + 高置信度」时启用。

### 2. `MultiAgentGraphAgentTest` —— Graph 编排路径

mock `AgentCatalog` / `ModelResolver` / `LlmClientRegistry` 与 `ChatClient` 固定 content（lead 固定返回两条子任务的 JSON），整图执行不真实出网。

| 用例 | 验证点 |
| --- | --- |
| `execute_shouldBuildGraphAndReturnFinalAnswer` | 同步路径：引擎执行返回最终回答非空 |
| `execute_returnsNonEmptyForAggregate` | 聚合节点把子任务结果汇总为最终回答并原样返回 |
| `executeStreamReactive_emitsProgressRowsAndContent` | 流式路径：进度行（`MARK` 前缀）与内容行混合发射，两类都有 |
| `executeStreamReactive_streamsStageEventsInOrder` | **阶段时序断言**：首行=「编排」→ 存在「拆解」→ ≥2 条「子任务完成」（钩子补齐并行分支，且都在最终回答之前）→ 内容行前紧邻「聚合」，流以最终回答收尾 |

**难点覆盖**：「子任务完成」事件靠 `BranchProgressListener` 在引擎取到结果后逐条播报；时序用例专门防回归。

### 3. `ProgressLineTest` —— 进度行线协议

| 用例 | 验证点 |
| --- | --- |
| `encode_isProgress_shouldBeTrue` | encode 产物以 MARK 开头，被识别为进度行 |
| `encode_decode_shouldRoundTrip` | encode → decode 往返还原 stage/detail |
| `isProgress_shouldBeFalseForPlainContent` | 普通内容 token 不误判为进度行 |
| `decode_shouldReturnNullForPlainContent` | 解码普通内容返回 null（不抛异常） |

### 4. `ChatServiceImplTest` —— 聊天用例编排

覆盖 `/api/chat` 与 `/api/chat/stream` 的完整业务规则。

**会话建档与记忆写回：**

| 用例 | 验证点 |
| --- | --- |
| `chat_withoutSessionId_shouldCreateNewSession` | 无 sessionId → 自动建档，`newSession=true` |
| `chat_withSessionId_shouldReuseSession` | 带 sessionId → 复用不重复建档 |
| `chat_syncSuccess_shouldWriteBackContext` | 同步成功后 user/assistant 写回 `session_messages` |
| `chat_failure_shouldNotWriteBackContext` | FAILED 不污染多轮记忆 |
| `streamReactive_success_shouldWriteBackContext` | 流式成功后同样写回（收集完整回复后统一写入） |
| `streamReactive_onError_shouldNotWriteBackContext` | 流式出错不写回 |

**SSE 契约与分流：**

| 用例 | 验证点 |
| --- | --- |
| `streamReactive_emitsSseTokensAndMeta` | 逐 token `data:` → `data: [DONE]` → `event: meta` 收尾顺序 |
| `streamReactive_onError_emitsErrorEvent` | 出错改发 `event: error` + `meta.status=FAILED`，调用方不悬挂 |
| `chat_shouldInvokeMainAgentRouteJudge` | 同步入口确实经过 RouteJudge 分流 |
| `streamReactive_shouldInvokeMainAgentRouteJudge` | 流式入口同样经过分流 |
| `streamReactive_withAgentId_shouldRouteByAgentId` | 显式 agentId 优先于路由结果 |

**进度流式化（Graph 编排体验）：**

| 用例 | 验证点 |
| --- | --- |
| `streamReactive_shouldMapProgressRowToProgressEvent` | 进度行 → `event: progress` + `data: {"stage":..,"detail":..}`，且**不计入**会话摘要 |

**路由策略与降级：**

| 用例 | 验证点 |
| --- | --- |
| `streamReactive_routingGraphOverride_shouldOrchestrateWithoutJudge` | 显式 `routing=graph` → 不询问判定器直接编排，meta 透出 `path=graph` / `source=OVERRIDE` |
| `streamReactive_routingAgenticOverride_shouldDirectAnswer` | 显式 `routing=agentic` → general 直答，meta 透出 `source=OVERRIDE` |
| `streamReactive_boundAgentWithGraphOverride_shouldStaySingleAgent` | 绑定专属 Agent 忽略 graph，保持单 Agent（meta `source=BOUND_AGENT`） |
| `streamReactive_agenticExhausted_shouldNotEscalateToGraph` | Agentic 链路不升级 Graph：正常收尾，meta 保持 `path=agentic` |
| `streamReactive_agenticFails_shouldNotEscalateAndEmitError` | Agentic 失败不升级 Graph，错误原样透出（error 事件 + meta 仍为 agentic） |

### 5. `AgentServiceImplTest` —— Agent 路由与 Goal 生命周期

| 用例 | 验证点 |
| --- | --- |
| `executeStreamReactive_emitsTokensAndSucceeds` | goal 创建 → RUNNING → SUCCEEDED 全链路 |
| `executeStreamReactive_onError_marksFailed` | Agent 抛错 → goal 标记 FAILED |

### 6. `ContextAssemblingAdvisorTest` —— 上下文组装

纯函数式单测，覆盖组装三步（filterNoise / normalizeRoles / trimToBudget）：

| 用例 | 验证点 |
| --- | --- |
| `assemble_filtersEmptyMessages` | 空消息与系统占位噪声被丢弃 |
| `assemble_systemPlacedFirst` | system 消息置顶 |
| `assemble_mergesConsecutiveSameRole` | 连续同角色消息交替化（保留最后一条） |
| `assemble_trimsOldMessagesByTokenBudget_keepsRecent` | 超 token 预算从最旧逐条丢弃，保 system + 最近消息 |
| `assemble_underBudget_preservesAll` | 未超预算不动原文 |
| `assemble_preservesModelOptions` | 重建 Prompt 时 model 参数等 options **不被丢失** |

### 7. 配置与注册表

`AgentConfigProviderTest`（agent 表查询）：

| 用例 | 验证点 |
| --- | --- |
| `findAgentNameById_hit / miss / null` | 按 agentId 查名称：命中 / 未命中 / 空参 → Optional.empty |
| `getAgentConfig_hit_shouldReturnModelAndPrompt` | 命中行返回 model + prompt |
| `getAgentConfig_miss_shouldReturnEmpty` / `nullModelShouldBeBlankToNull` | 未查到返回 empty；DB 空串/null 归一化 |

`LlmClientRegistryTest`（按部署模型 id → ChatClient 注册表）：

| 用例 | 验证点 |
| --- | --- |
| `get_registeredModel_shouldHit` | 已注册模型按 id 命中对应客户端 |
| `get_unknownModel_shouldThrow` | 未知 id 直接报错，不回退默认客户端 |
| `invalidate_rebuildsOnNextGet` | 失效后下一次 get 重建（连接池可替换） |

### 8. `ChatControllerTest` —— HTTP 输出层契约

| 用例 | 验证点 |
| --- | --- |
| `stream_eachElementEndsWithNewline` | Flux 每个元素末尾带 `\n`，序列化后每元素独立成行，CLI 可按行解析 |
| `stream_preservesElementOrder` | 元素发射顺序不变 |

### 9. `JavaHarnessApplicationTests` —— 冒烟

`contextLoads()`：Spring 容器全量装配通过（含 MySQL 连接、MyBatis Mapper、各配置 Bean），是最基本的一票否决项。

### 10. `LlmCallRecorderTest` —— LLM 调用观测落库

验证观测旁路的三条契约：估算口径、异步落库、失败隔离。

| 用例 | 验证点 |
| --- | --- |
| `estimateTokens_mixedText_followsAdvisorConvention` | 中英文混合 token 估算与 `ContextAssemblingAdvisor` 同口径（中文 1 token、其它 (长度+3)/4） |
| `record_insertsEntityAsynchronously` | record 后异步落库，字段映射正确（SYNC/OK/total/estimated/duration） |
| `record_mapperFailure_neverThrowsToCaller` | Mapper 抛异常不影响调用方（观测失败永不阻塞主链路） |

***

## 四、测试基建约定

- **mock 边界**：数据库经 H2/spring-test 或 mock Mapper 规避真实依赖；LLM 一律 mock `ChatClient` 返回固定 content——单测不真实出网、结果确定可重复。
- **分层结构**：单元测试为主（Agent/Advisor/Service 层行为），`JavaHarnessApplicationTests` 提供容器级冒烟。
- **防回归重点**：钩子方案的两个踩坑（merge 后关闸死锁、并行线程并发发射丢事件）由 `executeStreamReactive_streamsStageEventsInOrder` 的时序断言兜住；「宁可轻量」的路径判定兜底语义由 `LlmRouteJudgeTest` 六个失败分支覆盖。
- **命名规约**：`方法_条件_期望结果`（如 `judge_whenCallThrows_shouldFallbackSimple`），失败信息一眼定位功能点。
- **覆盖率门禁（jacoco）**：`report` / `check` 绑在 `verify` 上，阈值是各模块 `jacoco.line.minimum` 的
  行覆盖率，取「实测值下方约 2 个点」，**具体数值以各模块 `pom.xml` 为准**。只跑 `test` 能过、
  `verify` 红就是跌破模块阈值——报告在 `target/site/jacoco/index.html`，日志会打印实际值与阈值。
  调整时先跑 `verify` 看实际值，确认下降合理后再改模块属性；**不要放宽规则本身**。命令见
  [dev.md](../dev.md) 的「Maven 常用命令」。

***

## 五、功能 ↔ 测试覆盖矩阵

| 业务功能 | 对应测试 |
| --- | --- |
| 主 Agent 前置路径判定（Agentic / Graph，内部枚举 SIMPLE/COMPLEX + 兜底） | `LlmRouteJudgeTest`、`ChatServiceImplTest.chat/streamReactive_shouldInvokeMainAgentRouteJudge` |
| Agentic 路径对话（上下文注入 + 记忆多轮；含 ChatClient 回退） | `ChatServiceImplTest`（会话/写回）、`ContextAssemblingAdvisorTest`、`AgentScopeGeneralAgentTest` |
| Graph 编排路径（拆解→并行→聚合） | `MultiAgentGraphAgentTest.execute_*` |
| Graph 编排路径实时进度推送 | `MultiAgentGraphAgentTest.executeStreamReactive_*`、`ProgressLineTest`、`ChatServiceImplTest.streamReactive_shouldMapProgressRowToProgressEvent` |
| SSE 对外契约（token/DONE/meta/error 按序） | `ChatServiceImplTest.streamReactive_*`、`ChatControllerTest` |
| 多 Agent 显式指定与回退 | `AgentServiceImplTest` |
| agent/model 双表配置驱动 | `AgentConfigProviderTest`、`LlmClientRegistryTest` |
| LLM 调用观测（耗时/token 账本） | `LlmCallRecorderTest` |
| 观测表保留期清理 | `ObservabilityLogCleanerTest` |
| 观测查询接口（三张观测表读取口径收口） | `ObserveQueryServiceImplTest` |
| 渠道会话绑定清理（core ↔ 渠道端口解耦） | `SessionServiceImplTest.deleteSession_*`、`OneBotEventServiceImplTest` |
| 登录鉴权（口令/token 双通道） | `AuthControllerTest`、`ApiTokenFilterTest`、`LoginStateStoreTest` |
