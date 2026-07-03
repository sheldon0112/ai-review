# 贡献指南 · CONTRIBUTING

感谢你愿意为 **AI Review** 贡献力量！本指南说明开发环境、代码规范与提交流程。

## 🔧 开发环境

| 依赖 | 版本 |
|------|------|
| JDK | 17 |
| Maven | 3.6+ |
| MySQL | 8.x（可选，开发期可降级为 SQLite） |
| Node | 仅在改前端 `static/` 时需要（CDN 引入，无构建步骤） |

```bash
git clone <repo-url>
cd ai-review
cp .env.example .env   # 填入至少一个 LLM Key 和 Git Token
mvn spring-boot:run     # 访问 http://localhost:5002
```

## 🌿 分支策略

- `main` —— 始终可发布的稳定分支
- `feature/<短描述>` —— 新功能分支，如 `feature/azure-openai`
- `fix/<短描述>` —— 缺陷修复分支，如 `fix/webhook-payload`
- `chore/<短描述>` —— 杂项（依赖升级、文档等）

分支从 `main` 拉出，完成后通过 **Pull Request / Merge Request** 合回 `main`。

## 📝 提交信息规范（Conventional Commits）

```
<type>(<scope>): <subject>
```

| type | 用途 |
|------|------|
| `feat` | 新功能 |
| `fix` | 缺陷修复 |
| `docs` | 文档变更 |
| `style` | 代码格式（不影响逻辑） |
| `refactor` | 重构（非 feat / fix） |
| `perf` | 性能优化 |
| `test` | 测试相关 |
| `chore` | 构建 / 依赖 / 配置 |
| `ci` | CI 流水线 |

示例：
```
feat(llm): 新增 Azure OpenAI 客户端
fix(webhook): 修复 Gitea PR 同步事件未触发审查
docs(readme): 补充 Docker 部署说明
```

## 📦 代码约定

- **Java 17 特性可用**：record、switch 表达式、文本块、`var`（局部变量）。
- **遵循现有分包结构**：`controller / service / repository / entity / config / ...`，不要引入新顶层包而未经讨论。
- **Lombok** 已引入，优先使用 `@Slf4j`、`@Data` / `@Getter`，避免手写样板代码。
- **依赖注入**：构造器注入优先（便于测试）；现有代码用 `@Autowired` 字段注入的，新代码不必强行改造。
- **配置外部化**：所有可变配置走环境变量（`application.yml` 的 `${VAR}` 占位符），禁止硬编码密钥。
- **日志**：使用 SLF4J（`@Slf4j`），关键操作（webhook 入口、LLM 调用、通知发送）需打印 `info` 日志；不要把密钥写进日志。

## 🧪 测试

```bash
mvn clean verify      # 编译 + 单元测试
```

新增 / 修复功能时，请补充对应测试用例。

## ✅ PR / MR 清单

提交前自检：

- [ ] 本地 `mvn clean verify` 通过
- [ ] 新增配置项已同步到 `.env.example` 与 `application.yml`
- [ ] 未提交任何密钥 / `.env` / `target/` 产物
- [ ] 提交信息符合 Conventional Commits
- [ ] 涉及接口变更时已更新 `README.md`

## 🤝 反馈与讨论

- 大改动（新厂商接入、架构调整）请先开 Issue 讨论方案再动手
- 安全漏洞请勿公开 Issue，优先私下联系作者

再次感谢你的贡献！
