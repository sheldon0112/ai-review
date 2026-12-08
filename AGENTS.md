# Repository Guidelines

## 项目结构与模块组织

本项目是基于 Java 17 与 Spring Boot 的 AI 代码审查服务。后端源码位于 `src/main/java/io/sheldon/ai/review/`，按职责分为 `controller`、`service`、`repository`、`entity`、`webhook`、`notifier` 与 `llm` 等包。运行配置、提示词模板和静态前端分别位于 `src/main/resources/application.yml`、`prompt_templates.yml` 与 `static/`。数据库结构参考在 `data/ai_review.sql`，启动脚本在 `scripts/`，部署文件位于仓库根目录。目前尚无 `src/test/`；新增测试时应镜像生产代码的包结构。

## 构建、测试与开发命令

- `cp .env.example .env`：创建本地配置文件，并填写数据库、Git 平台与 LLM 凭据。
- `./scripts/run.sh`：在 Unix 环境加载 `.env` 并启动服务；Windows 使用 `scripts/run.bat`。
- `mvn spring-boot:run`：直接以开发模式运行，默认访问 `http://localhost:5002`。
- `mvn clean verify`：编译、执行测试并完成 Maven 校验；CI 使用同一命令。
- `docker compose up -d`：启动应用与 MySQL；`docker compose down` 用于停止服务。

## 编码风格与命名约定

遵循 `.editorconfig`：Java、Properties 与 Shell 使用 4 空格，YAML、JSON、JavaScript、CSS 和 HTML 使用 2 空格；统一 UTF-8、LF 与文件末尾换行。Java 类型使用 `PascalCase`，方法和变量使用 `camelCase`，常量使用 `UPPER_SNAKE_CASE`。保持现有分包结构；依赖注入优先使用构造器。可使用 Lombok 减少样板代码，但不要顺手重构无关代码。所有可变配置通过环境变量注入，禁止硬编码密钥或将其写入日志。

## 测试指南

项目已引入 `spring-boot-starter-test`。测试文件放入 `src/test/java`，包路径与被测类一致，类名使用 `*Test`，测试方法应描述行为与预期，例如 `shouldRejectUnsignedWebhook()`。修复缺陷时先添加可复现问题的测试；新增服务或控制器逻辑时覆盖正常路径与关键失败路径。提交前运行 `mvn clean verify`，不虚构或降低现有测试要求。

## 提交与 Pull Request 规范

当前 Git 历史较少，最近提交使用批量描述；新提交应遵循 `CONTRIBUTING.md` 规定的 Conventional Commits，例如 `feat(llm): 新增模型客户端`、`fix(webhook): 校验签名`。分支使用 `feature/<描述>`、`fix/<描述>` 或 `chore/<描述>`。Pull Request 应说明改动目的、验证命令及配置影响，关联相关 Issue；前端页面变化需附截图，接口或配置变化需同步更新 `README.md` 与 `.env.example`。不得提交 `.env`、密钥、数据库凭据或 `target/` 构建产物。
