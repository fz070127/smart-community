#!/usr/bin/env sh
# 用当前源码重新打包并启动。不要用 java -jar target/*.jar，目录里有两个 jar，会启动失败。
set -e
ROOT="$(CDPATH= cd -- "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if ! grep -q "辽ICP备2026022527号" src/main/resources/static/index.html; then
  echo "源码里没有备案号。请先把最新项目传到: $ROOT"
  exit 1
fi

if ! command -v mvn >/dev/null 2>&1; then
  echo "服务器上没有 mvn。请先安装 Maven，或在本机打包后只上传 target/smart-community-1.0.0.jar"
  exit 1
fi

pkill -f 'smart-community-1.0.0.jar' || true
mvn -DskipTests package

JAR="target/smart-community-1.0.0.jar"
if ! jar tf "$JAR" | grep -q "BOOT-INF/classes/com/community/config/BeianPageFilter.class"; then
  echo "新 jar 里没有备案过滤器，请确认源码已更新后再打包"
  exit 1
fi
echo "新 jar 已包含备案处理"

nohup java -jar "$JAR" > app.log 2>&1 &
sleep 8
if curl -s http://127.0.0.1:8080/ | grep -q "辽ICP备2026022527号"; then
  echo "启动成功，本机页面已有备案号"
else
  echo "页面里还没有备案号，请查看 app.log"
  exit 1
fi
