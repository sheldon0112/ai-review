# AI Review · 智能 AI 代码审查服务

> 基于 LLM（大语言模型）的自动化代码审查服务，接入 GitHub / GitLab / Gitea，对 PR / MR / Push 的代码变更进行 AI 评审，结果回写评论并推送至 IM 群，提供可视化审查大盘。

作者：**Sheldon**
协议：[Apache-2.0](LICENSE)

---

## ✨ 功能特性

- **多 Git 平台**：GitHub、GitLab、Gitea
- **多事件触发**：Pull Request / Merge Request / Push
- **多 LLM 厂商**：GLM（智谱）、OpenAI、DeepSeek、Qwen（通义千问）
- **多渠道通知**：钉钉、企业微信、飞书、自定义 Webhook
- **多语言审查**：Java / Python / PHP / Vue / Go / C / C++ / JS / TS / SQL 等 16 种文件类型
- **可视化大盘**：审查记录统计、趋势图表（Tailwind + Chart.js，支持暗色模式）
- **定时报告**：按 Cron 定时生成审查报告（默认工作日 18:00）
- **灵活配置**：支持路径忽略规则（glob）、按 Commit SHA 幂等去重、大 PR 分文件分批审查、行级评论（Inline Comment）及 PR/MR 评论 `/review` 指令重跑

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
├── controller/                  # Webhook / API / 报告 / 前端 控制器
├── webhook/                     # GitHub / GitLab / Gitea Webhook 处理器
├── llm/                         # LLM 客户端（OpenAI/GLM/DeepSeek/Qwen）+ 工厂
├── notifier/                    # 通知器（钉钉/企微/飞书/自定义 Webhook）
├── service/                     # 审查与报告业务逻辑
├── repository/                  # JPA 仓储
├── entity/                      # 审查记录实体
├── config/                      # 异步线程池 / Web 配置
└── constants/                   # 常量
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
- MR / PR 审查记录列表与详情
- 审查评分、新增/删除行数统计
- 趋势图表（支持亮色 / 暗色主题）

## 🧪 开发

```bash
mvn clean verify        # 编译 + 测试
mvn spring-boot:run     # 本地运行
```

详见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 📄 协议

本项目基于 [Apache License 2.0](LICENSE) 开源。
