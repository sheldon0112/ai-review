@echo off
REM AI Review 本地启动脚本（Windows）
setlocal enabledelayedexpansion
cd /d "%~dp0\.."

REM ---------- 加载 .env ----------
if exist .env (
    for /f "usebackq tokens=1,* delims==" %%a in (".env") do (
        set "_line=%%a"
        if not "!_line:~0,1!"=="#" if not "%%a"=="" set "%%a=%%b"
    )
    echo [run] 已加载 .env 配置
) else (
    echo [run] 未发现 .env，将使用 application.yml 中的默认值
)

REM ---------- 检测 Java ----------
where java >nul 2>&1
if errorlevel 1 (
    echo [error] 未检测到 java，请先安装 JDK 17
    exit /b 1
)

java -version 2>&1 | findstr /r "\<17\." >nul
if errorlevel 1 (
    echo [warn] 建议 JDK 17，请确认当前 java -version 符合要求
)

REM ---------- 检测 Maven ----------
where mvn >nul 2>&1
if errorlevel 1 (
    echo [error] 未检测到 mvn，请先安装 Maven 3.6+
    exit /b 1
)

REM ---------- 启动 ----------
if "%SERVER_PORT%"=="" set "SERVER_PORT=5002"
echo [run] 启动 AI Review，监听端口 %SERVER_PORT%
echo [run] 访问地址: http://localhost:%SERVER_PORT%
call mvn spring-boot:run
endlocal
