# Codebase Memory MCP：Windows 与 macOS 使用教程

> 本文核对日期：2026 年 7 月 19 日。教程基于项目官方 `main` 分支说明及当时最新版本 `v0.9.0` 整理。

`codebase-memory-mcp` 会解析代码库并构建本地知识图谱，再通过 MCP 向 AI 编程助手提供架构、调用链、依赖关系和变更影响等信息。它也可以脱离 MCP 客户端，通过命令行直接调用工具。

## 一、使用前准备

### 支持的平台

| 系统 | 支持架构 | 推荐终端 |
|---|---|---|
| Windows 10/11 | x86_64、ARM64 | PowerShell 5.1+ / PowerShell 7 |
| macOS | Intel、Apple Silicon | Terminal / iTerm2 / zsh |

### 推荐配置

- Git，用于管理和识别代码仓库。
- 一个支持 MCP 的 AI 编程客户端；如果暂时没有，也可以只使用 CLI。
- 待分析项目的本地绝对路径。
- 可选：浏览器，用于打开 3D 知识图谱界面。

### 安全提示

官方安装脚本会下载预编译二进制文件，并尝试自动配置已检测到的 AI 编程客户端。建议先下载并检查脚本，再执行安装。

如果不希望安装器修改客户端配置，可以使用：

```text
--skip-config
```

安装完成后再手动把二进制程序配置到自己的 MCP 客户端中。

---

## 二、Windows 安装与使用

### 2.1 下载并检查安装脚本

打开 PowerShell：

```powershell
Invoke-WebRequest `
  -Uri "https://raw.githubusercontent.com/DeusData/codebase-memory-mcp/main/install.ps1" `
  -OutFile "$env:TEMP\codebase-memory-install.ps1"

notepad "$env:TEMP\codebase-memory-install.ps1"
```

检查完成后关闭记事本。

### 2.2 安装标准版本

```powershell
Unblock-File "$env:TEMP\codebase-memory-install.ps1"
& "$env:TEMP\codebase-memory-install.ps1"
```

默认安装路径为：

```text
%LOCALAPPDATA%\Programs\codebase-memory-mcp\codebase-memory-mcp.exe
```

例如：

```text
C:\Users\你的用户名\AppData\Local\Programs\codebase-memory-mcp\codebase-memory-mcp.exe
```

安装器会把该目录加入用户级 `PATH`，同时尝试配置检测到的 MCP 客户端。

安装结束后，**关闭并重新打开 PowerShell 和 AI 编程客户端**。

### 2.3 安装带 3D 可视化界面的版本

如果需要查看交互式代码知识图谱，安装 UI 版本：

```powershell
& "$env:TEMP\codebase-memory-install.ps1" --ui
```

标准版本和 UI 版本使用相同的命令名，不需要同时安装。

### 2.4 验证安装

重新打开 PowerShell 后执行：

```powershell
Get-Command codebase-memory-mcp
codebase-memory-mcp --version
codebase-memory-mcp install --status
```

成功标准：

- `Get-Command` 能找到可执行文件。
- `--version` 能输出版本号。
- `install --status` 能列出已检测和已配置的 MCP 客户端。

如果当前终端仍找不到命令，可先直接验证完整路径：

```powershell
& "$env:LOCALAPPDATA\Programs\codebase-memory-mcp\codebase-memory-mcp.exe" --version
```

### 2.5 通过 MCP 客户端使用

打开需要分析的项目，然后在支持 MCP 的 AI 编程客户端中输入：

```text
使用 codebase-memory-mcp 索引当前项目。
```

第一次索引完成后，可以继续询问：

```text
使用 codebase-memory-mcp 分析当前项目的整体架构。
```

```text
查找负责用户登录的代码，并追踪完整调用链。
```

```text
分析当前未提交修改可能影响哪些函数、模块和接口。
```

```text
找出当前项目中调用关系最复杂的代码热点。
```

如果客户端中没有出现该 MCP 服务，可重新执行自动配置：

```powershell
codebase-memory-mcp install
```

然后完全退出并重新启动客户端。

### 2.6 不使用 MCP 客户端，直接通过 CLI 索引

Windows 示例项目路径：

```text
C:\work\demo-project
```

在 JSON 参数中推荐使用正斜杠，避免反斜杠转义问题：

```powershell
codebase-memory-mcp cli index_repository '{"repo_path":"C:/work/demo-project"}'
```

列出已经索引的项目：

```powershell
codebase-memory-mcp cli list_projects '{}'
```

假设返回的项目名为 `demo-project`，可以查询架构：

```powershell
codebase-memory-mcp cli get_architecture '{"project":"demo-project"}'
```

搜索代码符号：

```powershell
codebase-memory-mcp cli search_graph '{"project":"demo-project","query":"login authentication"}'
```

追踪两个已知符号之间的调用路径：

```powershell
codebase-memory-mcp cli trace_path '{"project":"demo-project","from":"LoginController","to":"UserRepository"}'
```

符号名称不确定时，先运行 `search_graph`，再使用搜索结果调用 `trace_path`。

### 2.7 启动 3D 知识图谱界面

只有 UI 版本支持此功能：

```powershell
codebase-memory-mcp --ui=true --port=9749
```

浏览器访问：

```text
http://localhost:9749
```

如果端口被占用，可更换端口：

```powershell
codebase-memory-mcp --ui=true --port=9750
```

---

## 三、macOS 安装与使用

### 3.1 下载并检查安装脚本

打开 Terminal：

```bash
curl -fsSL \
  https://raw.githubusercontent.com/DeusData/codebase-memory-mcp/main/install.sh \
  -o /tmp/codebase-memory-install.sh

less /tmp/codebase-memory-install.sh
```

按 `q` 退出查看。

### 3.2 安装标准版本

```bash
bash /tmp/codebase-memory-install.sh
```

默认安装路径为：

```text
~/.local/bin/codebase-memory-mcp
```

安装器会尝试配置检测到的 MCP 客户端。安装结束后，**完全退出并重新打开终端和 AI 编程客户端**。

### 3.3 安装带 3D 可视化界面的版本

```bash
bash /tmp/codebase-memory-install.sh --ui
```

标准版本和 UI 版本使用相同的命令名，不需要同时安装。

### 3.4 配置 PATH

如果终端提示 `command not found`，将默认安装目录加入 zsh 的 `PATH`：

```bash
echo 'export PATH="$HOME/.local/bin:$PATH"' >> ~/.zshrc
source ~/.zshrc
```

如果使用 Bash，则写入 `~/.bashrc` 或 `~/.bash_profile`。

### 3.5 验证安装

```bash
command -v codebase-memory-mcp
codebase-memory-mcp --version
codebase-memory-mcp install --status
```

成功标准：

- `command -v` 输出可执行文件路径。
- `--version` 输出版本号。
- `install --status` 列出已检测和已配置的 MCP 客户端。

也可以直接使用完整路径验证：

```bash
"$HOME/.local/bin/codebase-memory-mcp" --version
```

### 3.6 通过 MCP 客户端使用

打开待分析项目，在 AI 编程客户端中输入：

```text
使用 codebase-memory-mcp 索引当前项目。
```

索引完成后，可以继续询问：

```text
使用 codebase-memory-mcp 给出当前项目的模块依赖关系。
```

```text
查找订单创建接口，从 HTTP 路由追踪到数据库访问层。
```

```text
分析当前 Git 改动的影响范围，并列出高风险调用方。
```

```text
寻找可能没有调用方的函数，但排除程序入口和框架回调。
```

如果客户端中没有出现该 MCP 服务，重新执行：

```bash
codebase-memory-mcp install
```

然后完全退出并重新启动客户端。

### 3.7 不使用 MCP 客户端，直接通过 CLI 索引

假设项目位于：

```text
/Users/yourname/work/demo-project
```

执行索引：

```bash
codebase-memory-mcp cli index_repository \
  '{"repo_path":"/Users/yourname/work/demo-project"}'
```

列出已索引项目：

```bash
codebase-memory-mcp cli list_projects '{}'
```

查询项目架构：

```bash
codebase-memory-mcp cli get_architecture \
  '{"project":"demo-project"}'
```

搜索代码符号：

```bash
codebase-memory-mcp cli search_graph \
  '{"project":"demo-project","query":"login authentication"}'
```

追踪调用路径：

```bash
codebase-memory-mcp cli trace_path \
  '{"project":"demo-project","from":"LoginController","to":"UserRepository"}'
```

### 3.8 启动 3D 知识图谱界面

```bash
codebase-memory-mcp --ui=true --port=9749
```

浏览器访问：

```text
http://localhost:9749
```

如果端口冲突：

```bash
codebase-memory-mcp --ui=true --port=9750
```

---

## 四、通用配置

### 4.1 自动监听代码变化

索引后的项目默认会监听文件变化并增量更新图谱。查看配置：

```bash
codebase-memory-mcp config list
```

修改监听配置：

```bash
codebase-memory-mcp config set auto_watch true
```

如果电脑上有大量已索引项目，但当前只分析少数项目，可以关闭后台自动索引：

```bash
codebase-memory-mcp config set auto_index false
```

需要重新开启时：

```bash
codebase-memory-mcp config set auto_index true
```

### 4.2 自定义索引缓存目录

默认索引保存在用户缓存目录。可以通过环境变量修改位置。

Windows 当前 PowerShell 会话：

```powershell
$env:CBM_CACHE_DIR = "D:\codebase-memory-cache"
```

macOS 当前终端会话：

```bash
export CBM_CACHE_DIR="$HOME/codebase-memory-cache"
```

如果 MCP 客户端不是从当前终端启动，需要在客户端的 MCP 服务配置中设置该环境变量，或者把它写入系统环境配置。

### 4.3 手动配置 MCP 客户端

优先使用自动配置：

```bash
codebase-memory-mcp install
```

如果客户端要求使用常见的 `mcpServers` JSON 结构，可以把绝对路径配置为 MCP 服务命令。

Windows 示例：

```json
{
  "mcpServers": {
    "codebase-memory": {
      "command": "C:/Users/yourname/AppData/Local/Programs/codebase-memory-mcp/codebase-memory-mcp.exe",
      "args": []
    }
  }
}
```

macOS 示例：

```json
{
  "mcpServers": {
    "codebase-memory": {
      "command": "/Users/yourname/.local/bin/codebase-memory-mcp",
      "args": []
    }
  }
}
```

不同客户端的配置文件位置和格式可能不同。部分客户端使用 JSON，部分使用 TOML 或自己的设置界面，应以对应客户端文档为准。

### 4.4 常用 MCP 能力

| 工具 | 用途 |
|---|---|
| `index_repository` | 索引代码库并构建知识图谱 |
| `list_projects` | 列出已索引项目 |
| `get_architecture` | 查看语言、模块、入口、路由和热点 |
| `search_graph` | 按符号、文件、类型或语义搜索代码 |
| `trace_path` | 追踪两个符号之间的调用路径 |
| `detect_changes` | 把 Git 改动映射到受影响的符号 |
| `find_dead_code` | 查找疑似没有调用方的代码 |
| `explain_code` | 获取与某个符号相关的结构化上下文 |

`find_dead_code` 属于静态分析结果。反射、依赖注入、模板引用和动态调用可能无法被完整识别，因此不要未经人工确认就删除结果中的代码。

---

## 五、更新与卸载

### 5.1 更新

Windows：

```powershell
codebase-memory-mcp install --update
```

macOS：

```bash
codebase-memory-mcp install --update
```

更新完成后重新启动 MCP 客户端。

### 5.2 卸载

Windows：

```powershell
codebase-memory-mcp install --uninstall
```

macOS：

```bash
codebase-memory-mcp install --uninstall
```

卸载后可再次运行状态检查，确认客户端配置已清理：

```bash
codebase-memory-mcp install --status
```

---

## 六、常见问题

### 6.1 安装后提示找不到命令

Windows：

1. 关闭并重新打开 PowerShell。
2. 执行 `Get-Command codebase-memory-mcp`。
3. 使用完整路径执行 `--version`。
4. 检查用户级 `PATH` 是否包含安装目录。

macOS：

1. 执行 `command -v codebase-memory-mcp`。
2. 把 `$HOME/.local/bin` 加入 `PATH`。
3. 执行 `source ~/.zshrc` 后重新验证。

### 6.2 Windows 阻止执行 PowerShell 脚本

只为当前 PowerShell 进程临时放行：

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
& "$env:TEMP\codebase-memory-install.ps1"
```

该设置不会永久修改系统执行策略。

### 6.3 macOS 提示程序无法验证或已损坏

优先重新运行官方安装脚本。安装脚本会处理下载文件的隔离属性和临时签名。

如果是手动下载的二进制文件，可以执行：

```bash
xattr -cr "$HOME/.local/bin/codebase-memory-mcp"
codesign --force --deep --sign - "$HOME/.local/bin/codebase-memory-mcp"
```

### 6.4 MCP 客户端没有发现服务

依次检查：

```bash
codebase-memory-mcp --version
codebase-memory-mcp install --status
codebase-memory-mcp install
```

然后完全退出并重新打开客户端。手动配置时必须使用可执行文件的绝对路径。

### 6.5 索引速度慢或占用资源较高

- 第一次建立完整索引通常比后续增量更新耗时更长。
- 不要把用户主目录或包含大量无关仓库的目录作为索引路径。
- 对大型项目先关闭不必要的后台自动索引：`config set auto_index false`。
- 删除不再使用的项目索引时，先通过 `list_projects` 确认项目名称，再调用对应的项目删除工具。

### 6.6 调用链结果为空

- 先使用 `search_graph` 确认符号名称和所属项目。
- 确认项目已经执行 `index_repository`。
- 动态调用、反射、运行时生成代码和某些框架隐式调用可能无法被静态图谱完整识别。
- 重新索引项目后再尝试查询。

### 6.7 开启诊断日志

Windows 当前 PowerShell 会话：

```powershell
$env:CBM_DIAGNOSTICS = "1"
codebase-memory-mcp --version
```

macOS 当前终端会话：

```bash
export CBM_DIAGNOSTICS=1
codebase-memory-mcp --version
```

诊断日志通常写入临时目录。MCP 客户端场景下，应在客户端的 MCP 服务配置中设置 `CBM_DIAGNOSTICS=1`，再重启客户端复现问题。

---

## 七、推荐使用流程

```text
安装并验证二进制程序
        ↓
确认 MCP 客户端配置状态
        ↓
打开目标代码仓库
        ↓
执行 index_repository
        ↓
通过 get_architecture 了解整体结构
        ↓
使用 search_graph 找到关键符号
        ↓
通过 trace_path / detect_changes 分析调用链与影响范围
        ↓
结合源码和测试进行人工验证
```

建议把该项目作为 AI 编程助手的结构化代码检索层，而不是替代 IDE、LSP、`ripgrep`、编译器和测试系统。涉及代码删除、架构重构或安全判断时，仍需结合源码、运行结果和测试进行确认。

## 八、官方资料

- [项目仓库](https://github.com/DeusData/codebase-memory-mcp)
- [版本发布页面](https://github.com/DeusData/codebase-memory-mcp/releases)
- [macOS/Linux 安装脚本](https://github.com/DeusData/codebase-memory-mcp/blob/main/install.sh)
- [Windows 安装脚本](https://github.com/DeusData/codebase-memory-mcp/blob/main/install.ps1)

