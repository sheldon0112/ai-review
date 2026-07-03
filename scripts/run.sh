#!/usr/bin/env bash
# AI Review 本地启动脚本（Unix）
# 检测 JDK 17 后执行 mvn spring-boot:run，并自动加载 .env（若存在）
set -euo pipefail

cd "$(dirname "$0")/.."

# ---------- 加载 .env ----------
if [ -f .env ]; then
    set -a
    # shellcheck disable=SC1091
    . ./.env
    set +a
    echo "[run] 已加载 .env 配置"
else
    echo "[run] 未发现 .env，将使用 application.yml 中的默认值（建议先 cp .env.example .env）"
fi

# ---------- 检测 Java ----------
if ! command -v java >/dev/null 2>&1; then
    echo "[error] 未检测到 java 命令，请先安装 JDK 17" >&2
    exit 1
fi

JAVA_VERSION="$(java -version 2>&1 | awk -F[\".] '/version/ {print $2; exit}')"
if [ "${JAVA_VERSION:-0}" -lt 17 ]; then
    echo "[error] 需要 JDK 17+，当前为 ${JAVA_VERSION}" >&2
    exit 1
fi
echo "[run] Java 版本检查通过 (主版本号 ${JAVA_VERSION})"

# ---------- 检测 Maven ----------
if ! command -v mvn >/dev/null 2>&1; then
    echo "[error] 未检测到 mvn 命令，请先安装 Maven 3.6+" >&2
    exit 1
fi

# ---------- 启动 ----------
PORT="${SERVER_PORT:-5002}"
echo "[run] 启动 AI Review，监听端口 ${PORT} ..."
echo "[run] 访问地址: http://localhost:${PORT}"
exec mvn spring-boot:run
