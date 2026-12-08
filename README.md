# AI Review · 智能 AI 代码审查服务

> 基于 LLM（大语言模型）的自动化代码审查服务，接入 GitHub / GitLab / Gitea，对 PR / MR / Push 的代码变更进行 AI 评审，结果回写评论并推送至 IM 群，提供可视化审查大盘。

作者：**Sheldon**
协议：[Apache-2.0](LICENSE)

---

## ✨ 功能特性

- **多 Git 平台**：GitHub、GitLab、Gitea
- **多事件触发**：Pull Request / Merge Request / Push，以及评论 `/review` 指令手动重跑
- **多 LLM 厂商**：GLM（智谱）、OpenAI、DeepSeek、Qwen（通义千问），内置指数退避重试（网络异常 / 429 / 5xx）
- **多渠道通知**：钉钉、企业微信、飞书、自定义 Webhook
- **多语言审查**：Java / Python / PHP / Vue3 / Go / C / C++ / JS / TS / SQL 等 16 种文件类型，支持大 PR 分文件分批审查与行级评论（Inline Comment）
- **安全与幂等**：三平台 Webhook 签名校验、按 Commit SHA 幂等去重、glob 路径忽略规则、大盘与管理接口可选 HTTP Basic 鉴权
- **可视化大盘**：服务端分页 + 翻页控件、审查记录统计、趋势图表（Tailwind + Chart.js，支持暗色模式）
- **定时报告与运维**：按 Cron 定时生成审查日报（默认工作日 18:00），内置 Spring Boot Actuator 健康检查（`/actuator/health`）

## 🏗️ 架构

```
┌─────────────┐     Webhook      ┌──────────────────────────────┐
│ GitHub      │  ──────────────► │                              │
│ GitLab      │  (PR/MR/Push)    │      AI Review Server        │
│ Gitea       │                  │  ┌────────────────────────┐  │
└─────────────┘                  │  │ 1. 拉取代码变更 diff   │  │
                                 │  │ 2. 调用 LLM 审查       │  │
                                 │  │ 3. 回写 PR/MR 评论     │  │
                                 │  └────────────────────────┘  │
                                 └──────────┬───────────────────┘
                                            │
                          ┌─────────────────┼─────────────────┐
                          ▼                 ▼                 ▼
                   ┌────────────┐    ┌────────────┐    ┌────────────┐
                   │ PR/MR 评论 │    │ IM 通知    │    │ 可视化大盘 │
                   │ (回写平台) │    │ 钉钉/飞书  │    │ Web 页面   │
                   └────────────┘    │ 企微/Webhook│   └────────────┘
                                     └────────────┘
```

## 🛠️ 技术栈

| 层面 | 技术 |
|------|------|
| 框架 | Spring Boot 3.2.5 / Java 17 |
| 数据 | Spring Data JPA + MySQL（内置 SQLite 驱动可降级） |
| HTTP | OkHttp 4.12 |
| 配置 | SnakeYAML（`prompt_templates.yml` 提示词模板） |
| 前端 | 原生 HTML/JS + Tailwind CSS + Chart.js |

## 📁 项目结构

```
src/main/java/io/sheldon/ai/review/
├── AiReviewApplication.java     # 启动类（@EnableAsync @EnableScheduling）
├── controller/                  # Webhook / API（含分页）/ 报告 / 前端 控制器
├── webhook/                     # GitHub / GitLab / Gitea 处理器、签名校验、路径忽略、行级评论提取
├── llm/                         # LLM 客户端（OpenAI/GLM/DeepSeek/Qwen，含退避重试）+ 工厂
├── notifier/                    # 通知器（钉钉/企微/飞书/自定义 Webhook）
├── service/                     # 审查（含大 PR 分批审查与语言路由）与报告业务逻辑
├── repository/                  # JPA 仓储（含 commit_sha 幂等查询）
├── entity/                      # 审查记录实体
├── config/                      # 异步线程池 / Web 配置 / 大盘 Basic 鉴权过滤器
└── constants/                   # 常量
src/test/java/io/sheldon/ai/review/  # 单元测试与 Spring Boot 全链路集成回归测试
```

## 🚀 快速开始

### 方式一：本地运行

> 前置：JDK 17、Maven 3.6+、MySQL 8.x（可选，也可用 SQLite）

```bash
# 1. 准备配置（复制环境变量模板并填入密钥）
cp .env.example .env
# 编辑 .env，至少配置一个 LLM API Key 和一个 Git 平台 Token

# 2. 启动（二选一）
./scripts/run.sh          # Unix
scripts\run.bat           # Windows
# 或直接用 Maven
mvn spring-boot:run
```

服务默认监听 **http://localhost:5002**。

### 方式二：Docker 单容器

```bash
docker build -t ai-review .
docker run -d -p 5002:5002 \
  --env-file .env \
  -e DB_URL=jdbc:mysql://<你的MySQL地址>:3306/ai_review \
  ai-review
```

### 方式三：Docker Compose 一键启动（含 MySQL）

```bash
docker compose up -d
```

这将同时启动 `app` 和 `mysql` 两个容器，零配置即可运行。

## ⚙️ 配置说明

所有配置通过**环境变量**注入，完整清单见 [`.env.example`](.env.example)。核心配置项：

### LLM 配置（默认 GLM）

| 环境变量 | 说明 | 默认值 |
|----------|------|--------|
| `LLM_PROVIDER` | LLM 厂商：`glm` / `openai` / `deepseek` / `qwen` | `glm` |
| `GLM_API_KEY` | 智谱 API Key | — |
| `OPENAI_API_KEY` | OpenAI API Key | — |
| `DEEPSEEK_API_KEY` | DeepSeek API Key | — |
| `QWEN_API_KEY` | 通义千问 API Key | — |
| `LLM_MAX_RETRIES` / `LLM_RETRY_BACKOFF_MS` | LLM 限流/5xx 指数退避重试次数与基础间隔（ms） | `3` / `1000` |

### Git 平台配置

| 环境变量 | 说明 |
|----------|------|
| `GITHUB_ACCESS_TOKEN` | GitHub 访问令牌 |
| `GITHUB_WEBHOOK_SECRET` | GitHub Webhook 签名密钥（可选，配置后校验 `X-Hub-Signature-256`） |
| `GITLAB_ACCESS_TOKEN` / `GITLAB_URL` | GitLab 令牌与实例地址 |
| `GITLAB_WEBHOOK_SECRET` | GitLab Webhook Secret Token（可选，配置后校验 `X-Gitlab-Token`） |
| `GITEA_ACCESS_TOKEN` / `GITEA_URL` | Gitea 令牌与实例地址 |
| `GITEA_WEBHOOK_SECRET` | Gitea Webhook 签名密钥（可选，配置后校验 `X-Gitea-Signature`） |

### 审查配置

| 环境变量 | 说明 | 默认值 |
|----------|------|--------|
| `SUPPORTED_EXTENSIONS` | 支持审查的文件扩展名 | `.java,.py,.php,.vue,.go,...` |
| `REVIEW_IGNORE_PATHS` | 忽略的文件路径（glob，逗号分隔） | `package-lock.json,dist/**,...` |
| `PUSH_REVIEW_ENABLED` | 是否审查 Push 事件 | `false` |
| `MERGE_REVIEW_ONLY_PROTECTED_BRANCHES_ENABLED` | 仅审查受保护分支 | `false` |
| `REVIEW_MAX_TOKENS` | 单批审查最大 token（超出自动分文件分批） | `10000` |
| `REVIEW_INLINE_COMMENTS_ENABLED` | 是否发表行级评论（Inline Comment） | `true` |
| `REVIEW_MAX_INLINE_COMMENTS` | 单次最大行级评论条数 | `10` |

### 数据库配置

| 环境变量 | 说明 | 默认值 |
|----------|------|--------|
| `DB_URL` | JDBC 连接串 | `jdbc:mysql://localhost:3306/ai_review...` |
| `DB_USER` / `DB_PASSWORD` | 数据库账号 | `root` / `root` |
| `DB_DRIVER` / `DB_PLATFORM` | 驱动与方言 | MySQL |

> JPA 已开启 `ddl-auto=update`，首次启动会自动建表；`data/ai_review.sql` 为结构参考。

### 安全与运维配置

| 环境变量 | 说明 | 默认值 |
|----------|------|--------|
| `DASHBOARD_USERNAME` / `DASHBOARD_PASSWORD` | 可选：大盘与管理接口 HTTP Basic 鉴权凭据（留空不启用） | — |
| `HTTP_INSECURE_SKIP_VERIFY` | 是否跳过 LLM HTTPS 主机名校验（仅限自签证书） | `false` |

> 服务内置 Spring Boot Actuator 健康检查端点：`GET /actuator/health`。

## 📡 Webhook 接入

在 Git 平台配置 Webhook 指向：

```
POST http://<你的服务器>:5002/review/webhook
```

- **GitHub**：Header `X-GitHub-Event`（`pull_request` / `push` / `issue_comment` 支持 `/review` 重跑）
- **GitLab**：Payload `object_kind`（`merge_request` / `push` / `note` 支持 `/review` 重跑）
- **Gitea**：Header `X-Gitea-Event`（`push` / `pull_request` / `issue_comment` 支持 `/review` 重跑），可同时带 `X-Gitea-Token` / `X-Gitea-Instance`

## 📊 可视化大盘

启动后访问 `http://<服务器>:5002/`，可查看：
- MR / PR 与 Push 审查记录列表（支持服务端分页、每页条数切换与多维筛选）
- 审查评分、新增/删除行数统计（平均分基于全量筛选结果计算）
- 趋势图表（支持亮色 / 暗色主题）

## 🔥 核心增强能力说明

### 1. 安全与鉴权
- **三平台 Webhook 签名校验**：配置 `GITHUB_WEBHOOK_SECRET` / `GITLAB_WEBHOOK_SECRET` / `GITEA_WEBHOOK_SECRET` 后，自动使用常量时间比对校验 `X-Hub-Signature-256`、`X-Gitlab-Token` 与 `X-Gitea-Signature`，非法或缺失签名直接返回 `401 Unauthorized`（留空则打印警告并放行，兼容本地调试）。
- **大盘与管理接口可选 Basic 鉴权**：同时配置 `DASHBOARD_USERNAME` 与 `DASHBOARD_PASSWORD` 后，自动保护 `/`、`/index.html`、`/api/**` 与 `/review/daily_report`，同时放行 `/review/webhook` 与 `/actuator/health`。
- **HTTPS 主机名校验**：默认开启标准 HTTPS 主机名校验，仅当内网使用自签证书时可配置 `HTTP_INSECURE_SKIP_VERIFY=true`。

### 2. 智能审查体验增强
- **路径忽略规则（glob）**：通过 `REVIEW_IGNORE_PATHS` 配置逗号分隔的 glob 规则（支持 `*`、`**`、`?`），默认过滤 `package-lock.json`、`yarn.lock`、`*.min.js`、`dist/**`、`node_modules/**` 等自动生成或依赖产物。
- **按 Commit SHA 幂等去重**：审查记录持久化 `commit_sha`，同一项目相同提交不会在常规 Webhook 事件下重复审查与重复入库；同时过滤 PR 修改标题（`edited`）与 MR 合并（`merge`）等无效触发。
- **大 PR 分文件分批审查**：当 diff 超过 `REVIEW_MAX_TOKENS * 4` 字符时，不再粗暴丢弃后半段文件，而是按 `diff --git` 边界拆分并贪心打包为多个不超限批次分别调用 LLM，最终合并输出各批审查意见与综合平均分。
- **行级评论（Inline Comment）**：自动解析 Unified Diff 的有效新文件行号，从 AI 报告汇总表（兼容 6 列通用表与 7 列 Vue3 表）提取精准定位的建议，并回写到 GitHub / GitLab / Gitea 对应代码行（可通过 `REVIEW_INLINE_COMMENTS_ENABLED` 与 `REVIEW_MAX_INLINE_COMMENTS` 控制）。
- **`/review` 指令强制重跑**：在 GitHub / GitLab / Gitea 的 PR/MR 评论中发送独立行 `/review`（不区分大小写），即可绕过 Commit SHA 去重与分支过滤，强制重新执行完整代码审查。

### 3. 稳定性与运维可观测性
- **LLM 指数退避重试**：遇到网络 `IOException`、`HTTP 429` 限流或 `5xx` 服务端错误时自动指数退避重试（`LLM_MAX_RETRIES=3`、`LLM_RETRY_BACKOFF_MS=1000`）；`4xx` 参数/鉴权错误直接失败不重试。
- **健康检查**：内置 Spring Boot Actuator，仅对外暴露 `GET /actuator/health` 端点，方便容器探针与监控接入。
- **自动化回归测试**：覆盖签名校验、路径忽略、行级评论解析、大 PR 分批审查、分页鉴权、LLM 重试及 Spring Boot + SQLite 全链路集成回归测试。

## 🧪 开发

```bash
mvn clean verify        # 编译 + 测试
mvn spring-boot:run     # 本地运行
```

详见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 📄 协议

本项目基于 [Apache License 2.0](LICENSE) 开源。
