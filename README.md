<div align="center">

[简体中文](README.md) | [English](README_EN.md)

</div>

<div align="center">

<img src="deerfect-web/public/deerfect-mark.png" width="88" alt="Deerfect Harness" />

# Deerfect Harness

**让多个 AI 专家替你干活：任务发进来，自动拆解、并行执行、汇总交付。**

[![Java](https://img.shields.io/badge/Java-25-007396?logo=openjdk\&logoColor=white)](https://openjdk.org/projects/jdk/25/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.x-6DB33F?logo=springboot\&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring AI](https://img.shields.io/badge/Spring%20AI-2.0.x-6DB33F?logo=spring\&logoColor=white)](https://spring.io/projects/spring-ai)
[![License](https://img.shields.io/badge/license-MIT-green)](./LICENSE)
[![Tests](https://img.shields.io/badge/tests-1302-brightgreen?logo=junit5\&logoColor=white)](#-运行测试)

*Agentic 单 Agent 自主执行 · Graph 多 Agent 编排 · 全程流式可视化*

🔗 **在线浏览**：http://deerfect.me/Deerfect_harness/

</div>

**项目定位**：个人agent助手，并非coding agent

## 为什么需要它？

- 直接调对话 API：多 Agent 编排要自己写循环、人工多轮搬运中间结果
- 通用编排框架（LangChain 等）：从零画图写代码，沙箱隔离、会话记忆、知识库还得自己拼
- 本项目把这些都做成开箱即用：**数据库里配两行就能跑**，拆解 → 专家并行 → 汇总全自动，连"模型失控""烧 token""子任务失败连坐"这些坑都提前铺好了护栏

## 核心亮点

### 🧠 双路径执行：Agentic 与 Graph 编排

- **按任务形态判定路径**：先规则短路（多工作流措辞 → Graph、短消息 → Agentic），灰区再由轻量 LLM 输出 `route` / `confidence` / `workstreams`，Graph 需 ≥2 个可独立且互不重叠的工作流（近重复项先去重）且置信度 ≥0.75（内部枚举 `SIMPLE` / `COMPLEX` 分别对应两条路径）
- **降级策略**：Agentic 链路不升级 Graph（迭代耗尽按 maxIters 的整理结果返回「部分完成」或兜底话术）；Graph 编排失败先在编排层简化（聚合失败用子任务结果汇总），仍失败再降级单 Agent 重答一次
- **显式路径开关**：请求体 `routing`（auto / agentic / graph），Web 控制台「路径」下拉与 CLI `/routing` 同源；判定结果经 `meta.route` 透出并在消息头显示路径徽标
- **Graph 编排**：编排目标拆成结构化任务书（目标 / 背景 / 约束 / 交付物四要素），子任务并发执行，聚合节点汇成成稿
- **专家团开箱即用**：researcher / coder / analyst / writer 四类通用专家 + 领域专员（如 WMS 仓储专员，10 个只读中文语义工具）；agent 表里加一行就是新专家，改库即生效
- **失败不连坐**：单个子任务失败写占位跳过，聚合照常进行——一个专家翻车不拖垮整张图

### 👁 全程流式可视化

- **真·逐 token SSE**：回答边生成边上屏，编排各阶段实时进度行
- **思考内容透传**：模型的思考 delta 实时折叠展示，lead / 子任务 / 聚合按身份归组——"谁在想什么"一目了然
- **工具行归属**：每次工具调用的参数摘要与耗时挂在发起它的子 agent 名下，多子任务交错流式也不乱
- **四张观测表**：LLM 调用（耗时 / token / 重试轮次）、工具调用、RAG 检索、MCP 连接事件全部落库，Web 轨迹页可查
- **运行指标与结构化日志**：`/actuator/prometheus` 暴露 SSE 活跃连接、首 token / route-judge P95、LLM 错误率、Graph 降级率与 token 用量；日志为 JSON，`traceId` 经 MDC 贯穿请求（见 [docs/ops.md](docs/ops.md)）

### 🛡 预算护栏与自愈

- **上下文预算体系**：lead 拆解 / 聚合 / 工具结果注入分段裁剪，输出按角色分档封顶——长任务不炸上下文、不烧爆 token
- **工具硬上限**：单次调用工具次数与结果注入总量双重钳制，防模型循环空转
- **子任务双闸**：数量上限（默认 4）+ 墙钟超时（默认 10 分钟），到点写占位跳过
- **断连自愈**：流空闲看门狗 + 死连接丢池重建 + 逐通道重试（路由判定 / 编排子任务 / 直答全覆盖），空闲后第一发不再黑洞挂死
- **断点续跑**：长编排中断后从检查点继续，已完成的子任务不重跑

### 📚 知识与记忆

- **混合检索 RAG**：pgvector 向量召回 + BM25 关键词召回，双路 RRF 融合排序，回答自动附知识出处
- **会话记忆**：多轮上下文自动组装与预算裁剪
- **用户画像**：空闲会话按消息游标**增量**提炼偏好（按 key 合并后同步 mem0 `source=profile` 并渲染画像视图），注入直答与编排，长青会话的新偏好不再丢
- **历史归档召回**：被预算裁掉的消息转存归档，`recall_history` 用 `scope=all` 可跨会话按关键词找回，并标注来源会话
- **显式记忆**：说「记住…」就落 mem0 `source=explicit` 并跨会话注入，说「忘掉」就软删；与画像冲突时以你明说的为准

### 🔌 开放接入与安全

- **MCP 工具生态**：多 server 配置（stdio / HTTP）、按 server 懒连接与故障隔离，兼容 Claude/Cursor 的 `mcp-config.json`
- **三种入口**：REST API（同步 / 流式）、Claude Code 风格终端 CLI、QQ 机器人（NapCat）
- **Docker 沙箱**：模型生成的代码只在容器里跑，宿主机零暴露
- **登录鉴权**：口令换 HttpOnly Cookie，机器客户端走 `X-API-Token`，连续失败限流锁定
- **独立领域适配范例**：[wms-mcp-adapter](./wms-mcp-adapter) 把已有 WMS 系统包装成只读 MCP server——最小权限、审计字段黑名单、分页钳制

## 快速开始

**1️⃣ 准备**：JDK 25+、Maven 3.8+、MySQL 8.x（Web 控制台另需 Node 22.12+），建一次库（表结构启动时自动创建）：

```sql
CREATE DATABASE IF NOT EXISTS harness DEFAULT CHARACTER SET utf8mb4;
```

**2️⃣ 构建并启动主服务**：

```bash
mvn -DskipTests install
java -jar deerfect-server/target/deerfect-server-0.0.1-SNAPSHOT.jar
```

**3️⃣ 开始对话**——三选一：

```bash
# Web 控制台（推荐：会话管理 / 思考折叠 / 轨迹观测全都有）
cd deerfect-web && npm install && npm run dev   # 打开 http://localhost
```

```bash
# 终端 CLI
mvn -pl deerfect-cli -Pcli compile exec:exec
```

```bash
# 直接 curl
curl -s -X POST http://localhost:8080/api/chat \
  -H "Content-Type: application/json" \
  -d '{"message":"你好"}'
```

> \[!TIP]
>
> - 启动时校验被引用供应商的凭证：未配 Key 会在启动时给出明确错误（LLM 绑定校验，见 [设计文档](./docs/design/2026-11-12-llm-provider-model-routing.md) §8.1）；配 DashScope / DeepSeek 等服务商的 Key 见 **[`docs/guides/setup.md`](./docs/guides/setup.md)**
> - 启动时设置环境变量 `APP_PASSWORD=你的口令` 即开启登录鉴权（不设置则跳过登录）
> - 不想装环境？Docker 三件套一键起：**[`docs/guides/docker-deploy.md`](./docs/guides/docker-deploy.md)**
> - 国内网络可追加 `-s .mvn/settings.xml` 走阿里云镜像（会改用项目内 `.mvn-repo/` 仓库，首次全量重新下载）
> - Windows 本机用 `scripts/run-win.bat` 前，需把 `JAVA_HOME` 指向 JDK 25（PATH 上的旧 JDK 会编译失败）；批处理不会加载 `.env.local`，API Key 请用 `setx` 设为用户环境变量，详见 **[`docs/guides/setup.md`](./docs/guides/setup.md)**

## 效果展示

**仪表盘 · 运行概览（活跃会话 / 调用与 token 用量趋势 / 周期对比）**

![仪表盘](./docs/images/ui-dashboard.png)

**对话 · 流式回答与 Markdown 渲染（分组导航 / 会话列表 / 路由与 Agent 选择）**

![对话](./docs/images/ui-chat.png)

**轨迹视图 · 调用链可观测（LLM 与工具调用耗时、token 记账、耗时分布）**

![轨迹视图](./docs/images/ui-trace.png)

**运行监控 · 指标看板（调用量 / 首 token P95 / 资源占用 / 渠道分布）**

![运行监控](./docs/images/ui-monitor.png)

**终端 CLI · Claude Code 风格（命令帮助着色 / 回合小结 / 流式 Markdown）**

![终端 CLI](./docs/images/cli.png)

**QQ 机器人 · 指令交互、表情包与语音（NapCat 接入）**

![QQ 机器人](./docs/images/qq-channel.jpg)

## 📖 文档

| 文档                                                                             | 内容                                                 |
| ------------------------------------------------------------------------------ | -------------------------------------------------- |
| **入门**                                                                         | <br />                                             |
| [`docs/overview.md`](./docs/overview.md)                                       | 项目总说明（定位 / 边界 / 技术栈 / 模块图 / 不可违反的原则）              |
| [`docs/guides/setup.md`](./docs/guides/setup.md)                               | 本地部署详解（数据库 / API Key / 启动脚本 / agent 服务商核对）         |
| [`docs/guides/docker-deploy.md`](./docs/guides/docker-deploy.md)               | Docker 三件套部署（构建 / ACR 拉取 / 离线部署）                   |
| [`docs/guides/models.md`](./docs/guides/models.md)                             | 多模型与多服务商接入                                         |
| [`docs/guides/first-run-audit.md`](./docs/guides/first-run-audit.md)           | 首次使用流程规则与走查记录                                      |
| **架构**                                                                         | <br />                                             |
| [`docs/architecture.md`](./docs/architecture.md)                               | 架构总览与数据流                                           |
| [`docs/project-structure.md`](./docs/project-structure.md)                     | 服务端目录树（[EN](./docs/project-structure.en.md)）       |
| [`docs/data-flow.md`](./docs/data-flow.md)                                     | 数据流详解                                              |
| [`docs/tech-stack.md`](./docs/tech-stack.md)                                   | 技术栈明细与扩展方向                                         |
| **功能指南**                                                                       | <br />                                             |
| [`docs/guides/api.md`](./docs/guides/api.md)                                   | REST 接口全表与知识库管理页                                   |
| [`docs/guides/cli.md`](./docs/guides/cli.md)                                   | CLI 命令                                             |
| [`docs/guides/knowledge-rag.md`](./docs/guides/knowledge-rag.md)               | RAG 知识库配置（[EN](./docs/guides/knowledge-rag.en.md)） |
| [`docs/guides/mcp-tools.md`](./docs/guides/mcp-tools.md)                       | MCP 工具接入                                           |
| [`docs/guides/wms-mcp.md`](./docs/guides/wms-mcp.md)                           | WMS 仓储查询 MCP 适配（独立 adapter、只读工具集）                  |
| [`docs/guides/qq-channel.md`](./docs/guides/qq-channel.md)                     | QQ 机器人接入                                           |
| [`docs/guides/resume.md`](./docs/guides/resume.md)                             | 断点续跑                                               |
| **协议与规范**                                                                      | <br />                                             |
| [`docs/guides/sse-protocol.md`](./docs/guides/sse-protocol.md)                 | SSE 流式协议（[EN](./docs/guides/sse-protocol.en.md)）   |
| [`docs/guides/coding-conventions.md`](./docs/guides/coding-conventions.md)     | 编码与目录约定（命名 / 错误体 / 日志 / 测试 / 前端样式）              |
| [`docs/guides/commit-convention.md`](./docs/guides/commit-convention.md)       | 提交规范（Conventional Commits）                         |
| [`docs/guides/context-optimization.md`](./docs/guides/context-optimization.md) | 上下文优化与 Token 预算策略                                  |
| **测试与演进**                                                                      | <br />                                             |
| [`docs/guides/functional-testing.md`](./docs/guides/functional-testing.md)     | 测试全景                                               |
| [`docs/design/README.md`](./docs/design/README.md)                             | 设计文档索引（ADR）：类型 / 状态 / 结论 / 替代方案                    |

> 完整文档索引与存档目录（设计文档 design/、报告 reports/、历史 spec archive/specs/）见 **[`docs/index.md`](./docs/index.md)**。

## 技术架构

Maven 多模块 + 独立前端，每个模块的职责与目录结构见各自 README：

| 模块 | 定位 | 依赖方向 |
| --- | --- | --- |
| [`deerfect-api`](./deerfect-api/README.md) | 契约层：调用型端口、实现型 SPI、端口载荷、对外 DTO | 不依赖任何实现模块 |
| [`deerfect-server`](./deerfect-server/README.md) | Spring Boot 主服务、core 实现、fat jar 宿主 | compile → `deerfect-api`；runtime → `channel-*` |
| [`channel-qq`](./channel-qq/README.md) | QQ 渠道（NapCat / OneBot 11），双向 | compile → `deerfect-api` |
| [`channel-email`](./channel-email/README.md) | 邮件渠道，只出不进 | compile → `deerfect-api` |
| [`channel-feishu`](./channel-feishu/README.md) | 飞书：群 webhook（出）+ 应用长连接（双向） | compile → `deerfect-api` |
| [`deerfect-cli`](./deerfect-cli/README.md) | 终端客户端，纯 HTTP + SSE | compile → `deerfect-api` |
| [`deerfect-web`](./deerfect-web/README.md) | Vue 3 前端控制台，独立构建部署（不在 Maven 反应堆内） | 只通过 HTTP 访问 `deerfect-server` |
| [`wms-mcp-adapter`](./wms-mcp-adapter/README.md) | WMS 只读 MCP 适配范例，独立进程 | 独立 |

`deerfect-server` 以 **runtime** scope 装配 `channel-*`，core 编译期看不到任何渠道代码（`maven-enforcer-plugin` 守护）；渠道输出控制走通用 `ReplyPostProcessor` SPI。核心链路：`ChatController` 入口 → `RouteJudge` 在两条执行路径间分流 → **Agentic 路径**（AgentScope ReAct，单 Agent 自主推理-行动，工具经 Spring AI 桥接）或 **Graph 编排路径**（自研并行引擎：Lead → 专家并行 → Aggregator）→ 统一出口。

架构图与数据流细节见 **[`docs/architecture.md`](./docs/architecture.md)** 与 **[`docs/data-flow.md`](./docs/data-flow.md)**。

## 🧪 运行测试

单元测试基于 JUnit 5 + Mockito，**除** **`JavaHarnessApplicationTests`** **的 contextLoads 需本机 MySQL 外，不依赖真实数据库 / 网络 / API Key**；用例数以各模块 `target/surefire-reports` 与 [functional-testing.md](./docs/guides/functional-testing.md) 为准：

```bash
mvn test
```

> \[!NOTE]
> `JavaHarnessApplicationTests` 是 `@SpringBootTest`，会尝试连接本机 MySQL；无数据库环境下单独运行该类可能因连接失败报错（其余业务测试不受影响）。测试全景见 [`docs/guides/functional-testing.md`](./docs/guides/functional-testing.md)。

## 🤝 贡献

欢迎提 Issue 与 PR：问题描述请带复现步骤与日志；提交 PR 前请跑通 `mvn test`。

## 📄 许可证

[MIT](./LICENSE) © 2026 cxknotjj

## 🙏 参考与致谢

- 🦌 [Deer-Flow](https://github.com/bytedance/deer-flow)（字节跳动）— 多 Agent 编排范式与专家角色划分
- ⌨️ [Claude Code](https://github.com/anthropics/claude-code)（Anthropic）— CLI 终端交互设计
- 🐳 [DeepSeek](https://github.com/deepseek-ai) — Agent 工具库设计与最小权限思路

***

<div align="center">

**⭐ 如果这个项目对你有帮助，欢迎点个 Star！**

Made with ☕ and ❤️ by Deerfect Harness contributors

</div>
