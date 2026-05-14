#!/usr/bin/env bash
# ============================================================
# TAP 平台一键启动脚本(macOS / Linux)
# 用法:在本文件所在目录执行  bash run.sh
# ============================================================
set -e

cd "$(dirname "$0")"

echo "==> [1/4] 检查 JDK"
if ! command -v java >/dev/null 2>&1; then
    echo "❌ 未检测到 Java。请先安装 JDK 11 或 17,推荐:"
    echo "    brew install openjdk@17"
    echo "    echo 'export JAVA_HOME=\$(/usr/libexec/java_home -v 17)' >> ~/.zshrc"
    echo "    echo 'export PATH=\$JAVA_HOME/bin:\$PATH' >> ~/.zshrc"
    echo "    source ~/.zshrc"
    exit 1
fi
java -version 2>&1 | head -1
# 确保是 JDK 而不是 JRE(JavaCompiler API 需要 JDK)
if ! command -v javac >/dev/null 2>&1; then
    echo "❌ 检测到的是 JRE,本项目运行时编译需要完整 JDK。请安装 JDK。"
    exit 1
fi

echo ""
echo "==> [2/4] 检查 Maven"
if ! command -v mvn >/dev/null 2>&1; then
    echo "❌ 未检测到 Maven。安装:"
    echo "    brew install maven"
    exit 1
fi
mvn -v | head -1

echo ""
echo "==> [3/4] 检查端口 8080 是否被占用"
if lsof -i :8080 >/dev/null 2>&1; then
    echo "⚠️  端口 8080 已被占用。可以选择:"
    echo "   ① 杀掉占用进程:lsof -ti :8080 | xargs kill -9"
    echo "   ② 改端口启动:SERVER_PORT=8090 bash run.sh"
fi

PORT="${SERVER_PORT:-8080}"
echo ""
echo "==> [4/4] 启动 Spring Boot(端口 $PORT)"
echo "   首次运行需要下载依赖,约 200MB,可能要 3-10 分钟,后续启动 < 30s"
echo "   启动成功后,浏览器打开:http://localhost:${PORT}/tap/"
echo ""
echo "   --- 启动日志开始 ---"
mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=${PORT}
