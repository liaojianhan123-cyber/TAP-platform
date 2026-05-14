@echo off
REM ============================================================
REM TAP 平台一键启动脚本(Windows)
REM 用法:双击此文件,或在 cmd / PowerShell 中执行  run.bat
REM ============================================================
setlocal EnableDelayedExpansion

REM 切到脚本所在目录
cd /d %~dp0

echo ==^> [1/3] 检查 JDK
where java >nul 2>&1
if errorlevel 1 (
    echo [X] 未检测到 Java。请先安装 JDK 11 或 17,推荐用 Scoop 或 Chocolatey:
    echo     scoop install openjdk17
    echo     choco install openjdk17
    echo  或者去 https://adoptium.net 下载 Temurin 17 安装包
    pause
    exit /b 1
)
java -version
where javac >nul 2>&1
if errorlevel 1 (
    echo [X] 检测到的是 JRE,本项目运行时编译需要完整 JDK,请安装 JDK。
    pause
    exit /b 1
)

echo.
echo ==^> [2/3] 检查 Maven
where mvn >nul 2>&1
if errorlevel 1 (
    echo [X] 未检测到 Maven。安装:
    echo     scoop install maven
    echo     choco install maven
    echo  或者去 https://maven.apache.org/download.cgi 下载 zip 并配 PATH
    pause
    exit /b 1
)
mvn -v | findstr "Apache Maven"

REM 端口(可用环境变量 SERVER_PORT 覆盖)
if "%SERVER_PORT%"=="" set SERVER_PORT=8080

echo.
echo ==^> [3/3] 启动 Spring Boot(端口 %SERVER_PORT%)
echo    首次运行需要下载依赖,约 200MB,可能要 3-10 分钟
echo    启动成功后,浏览器打开: http://localhost:%SERVER_PORT%/tap/
echo.
echo    --- 启动日志开始 ---
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=%SERVER_PORT%

endlocal
pause
