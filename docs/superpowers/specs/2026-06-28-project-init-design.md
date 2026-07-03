# 设计方案：ai-review 项目工程化初始化

- **日期**：2026-06-28
- **状态**：已确认（待实现）
- **作者**：ZCode 协作设计

## 一、背景与目标

当前 `ai-review` 项目是一个基于 Spring Boot 3.2.5 的 **AI 代码审查服务**，已有完整源码（`src/main/java/...`、`src/main/resources/...`），但缺少标准工程化文件：无 `.gitignore`、无 `README`、无 Docker 配置、无 CI 流水线、未初始化 git 仓库。

**目标**：将现有"裸源码"项目补齐为符合工程化标准、可一键部署运行、可团队协作的代码仓库。

## 二、硬性约束

| 约束 | 说明 |
|------|------|
| 不动 git | 用户明确要求：不执行 `git init`、不 commit、不触碰任何版本控制操作 |
| 不改源码 | 不修改任何现有 `src/`、`pom.xml`、`data/` 文件 |
| 技术对齐 | Java 17、Spring Boot 3.2.5、端口 5002、数据库名 `ai_review` |
| 环境变量 | 所有变量名严格匹配 `application.yml` 中的 `${VAR}` 占位符 |

## 三、用户决策（来自 brainstorming 澄清）

1. **文件范围**：全部都要（基础工程 + 部署运行 + 开发规范 + CI）
2. **开源协议**：Apache-2.0
3. **CI 平台**：GitHub Actions + GitLab CI（两者都要）
4. **Docker**：compose 内置 MySQL 服务
5. **Git**：不要动 git

## 四、方案选择

考虑三种初始化粒度：

| 方案 | 内容 | 结论 |
|------|------|------|
| 最小化 | 仅 .gitignore + README | 不满足"全部都要"需求 |
| **标准工程化（采用）** | 文档 + 规范 + Docker + CI + 脚本 | 覆盖全部勾选类别，文件各司其职 |
| 企业级增强 | 额外加 Helm/K8s/SonarQube | 过度设计，YAGNI |

## 五、文件清单（共 13 个文件）

```
ai-review/
├── .gitignore                    # 忽略 target/、密钥、IDE、OS、日志
├── .editorconfig                 # 统一缩进/换行/编码
├── .env.example                  # 全量环境变量模板（含说明）
├── LICENSE                       # Apache-2.0 协议全文
├── README.md                     # 项目说明（功能/架构/配置/部署）
├── CONTRIBUTING.md               # 贡献流程与代码规范
├── Dockerfile                    # 多阶段构建（构建→运行，精简镜像）
├── docker-compose.yml            # app + MySQL + 健康检查 + 数据卷
├── .dockerignore                 # 加速构建上下文
├── scripts/
│   ├── run.sh                    # Unix 启动脚本
│   └── run.bat                   # Windows 启动脚本
├── .github/workflows/
│   └── ci.yml                    # GitHub Actions（编译+测试）
└── .gitlab-ci.yml                # GitLab CI（编译+测试）
```

## 六、关键设计决策

### A. 基础工程文件
- **`.gitignore`**：覆盖 Java/Maven（`target/`、`*.jar`）、敏感配置（`.env`、`*.log`）、IDE（`.idea/`、`.vscode/`、`*.iml`）、OS（`.DS_Store`）。
- **`README.md`**：基于真实源码编写——架构图、真实 API 端点（`/review/webhook`）、多 LLM 支持列表、基于 `application.yml` 的配置表、Quick Start 三种方式（本地/Docker/Compose）。
- **`LICENSE`**：Apache-2.0 标准全文，版权署名沿用源码原作 `binghe`。

### B. 部署运行文件
- **`Dockerfile`**：多阶段构建（`maven:3.9-eclipse-temurin-17` 构建 → `eclipse-temurin:17-jre` 运行），暴露 5002 端口。
- **`docker-compose.yml`**：两个服务——`mysql`（`mysql:8.0`，预初始化 `ai_review` 库，数据卷持久化）+ `app`（依赖 mysql 健康检查后启动，通过 `DB_*` 连接）。`docker compose up` 即可零配置运行。
- **`.env.example`**：从 `application.yml` 反推的完整环境变量清单（端口、DB、4 个 LLM、3 个 Git 平台、4 个通知渠道、审查开关），每项配中文注释。
- **`.dockerignore`**：排除 `target/`、`.git`、`data`、IDE 文件。

### C. 开发规范文件
- **`.editorconfig`**：Java 4 空格、YAML/前端 2 空格、UTF-8、LF 换行。
- **`CONTRIBUTING.md`**：分支策略、Conventional Commits、PR 流程、Java 17 + Spring Boot 3 代码约定。

### D. CI 流水线
- **`.github/workflows/ci.yml`**：GitHub Actions——JDK 17、`mvn -B verify`、Maven 依赖缓存。
- **`.gitlab-ci.yml`**：GitLab CI——Maven 镜像、`mvn verify`、`.m2` 缓存。

### E. 脚本
- **`scripts/run.sh` / `run.bat`**：检测 JDK → `mvn spring-boot:run`。

## 七、验收标准

1. 13 个文件全部生成到正确目录位置
2. 所有环境变量名与 `application.yml` 占位符一一对应
3. Docker 配置可零配置启动（`docker compose up`）
4. 不执行任何 git 操作，不修改任何现有源码
5. 文件内容符合各自类别的设计预期

## 八、不包含的范围（Out of Scope）

- 不执行 `git init` / commit
- 不生成 Helm/K8s/SonarQube 等企业级配置
- 不修改现有源码与 `pom.xml`
- 不安装依赖或运行构建（仅生成文件）
