@echo off
chcp 65001 >nul 2>&1
REM ─────────────────────────────────────────────────────────────
REM  claude-code-stack-zh Java 版 一键启动脚本 (Windows)
REM  同时启动 team-memory-server、code-context-server 和 biz-integration-server
REM ─────────────────────────────────────────────────────────────

setlocal

REM ── 项目根目录（基于脚本所在位置）──────────────────────────
set "SCRIPT_DIR=%~dp0"
set "TEAM_MEMORY_JAR=%SCRIPT_DIR%team-memory-server\target\team-memory-server-0.1.0.jar"
set "CODE_CONTEXT_JAR=%SCRIPT_DIR%code-context-server\target\code-context-server-0.1.0.jar"
set "BIZ_INTEGRATION_JAR=%SCRIPT_DIR%biz-integration-server\target\biz-integration-server-0.1.0.jar"

REM ── 检查 Maven ──────────────────────────────────────────────
echo [检查] 检查 Maven...
where mvn >nul 2>&1
if %errorlevel% neq 0 (
    echo [错误] 未找到 Maven，请先安装：https://maven.apache.org/download.cgi
    exit /b 1
)
echo [OK] Maven 已安装

REM ── 检查 Java 17+ ──────────────────────────────────────────
echo [检查] 检查 Java...
java -version 2>&1 | findstr /i "version" >nul
if %errorlevel% neq 0 (
    echo [错误] 未找到 Java，请安装 JDK 17+
    exit /b 1
)
echo [OK] Java 已安装

REM ── 编译打包 ────────────────────────────────────────────────
echo.
echo [构建] 正在编译打包...
cd /d "%SCRIPT_DIR%"
call mvn clean package -q -DskipTests
if %errorlevel% neq 0 (
    echo [错误] Maven 编译失败
    exit /b 1
)
echo [OK] 编译打包完成

REM ── 启动 team-memory-server ─────────────────────────────────
echo.
echo [启动] team-memory-server...
start "team-memory-server" cmd /c "java -jar "%TEAM_MEMORY_JAR%""

REM ── 启动 code-context-server ────────────────────────────────
echo [启动] code-context-server...
start "code-context-server" cmd /c "java -jar "%CODE_CONTEXT_JAR%""

REM ── 启动 biz-integration-server ─────────────────────────────
echo [启动] biz-integration-server...
start "biz-integration-server" cmd /c "java -jar "%BIZ_INTEGRATION_JAR%""

echo.
echo ═══════════════════════════════════════════
echo   所有 MCP 服务已启动
echo ═══════════════════════════════════════════
echo.
echo   team-memory-server       运行中
echo   code-context-server      运行中
echo   biz-integration-server   运行中
echo.
echo   关闭对应窗口即可停止服务
echo.

endlocal
pause
