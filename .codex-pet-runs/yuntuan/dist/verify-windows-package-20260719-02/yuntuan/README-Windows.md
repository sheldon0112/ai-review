# 云团：Windows Codex 安装说明

本压缩包包含 Codex v2 自定义宠物“云团”：

- `pet.json`：宠物元数据
- `spritesheet.webp`：8×11 动画图集

## Windows 原生 Codex

在 ZIP 文件所在目录打开 PowerShell，执行：

```powershell
New-Item -ItemType Directory -Force "$env:USERPROFILE\.codex\pets" | Out-Null
Expand-Archive -Path ".\yuntuan-windows-codex-pet.zip" -DestinationPath "$env:USERPROFILE\.codex\pets" -Force
```

安装完成后的文件结构应为：

```text
%USERPROFILE%\.codex\pets\yuntuan\pet.json
%USERPROFILE%\.codex\pets\yuntuan\spritesheet.webp
```

完全退出并重新打开 Codex，然后进入 `Settings → Appearance → Pets`，点击刷新自定义宠物并选择“云团”；也可以在会话中使用 `/pet` 唤醒宠物。

## WSL 中运行的 Codex

如果 Codex 实际运行在 WSL 内，请在 WSL 终端执行：

```bash
mkdir -p ~/.codex/pets
unzip /mnt/c/Users/<你的-Windows-用户名>/Downloads/yuntuan-windows-codex-pet.zip -d ~/.codex/pets
```

安装完成后的文件结构应为：

```text
~/.codex/pets/yuntuan/pet.json
~/.codex/pets/yuntuan/spritesheet.webp
```

Windows 原生模式是推荐安装方式。Windows 与 WSL 混合运行时，Codex 可能使用不同的 `CODEX_HOME`；如果宠物没有出现，请先确认宠物文件位于当前 Codex 实际读取的 `CODEX_HOME/pets/yuntuan`，或切回 Windows 原生模式后刷新。

如果重复安装，先删除原有的 `yuntuan` 文件夹，或确认解压工具允许覆盖同名文件。
