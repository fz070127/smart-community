#!/usr/bin/env sh
# 日常发版：只重建并替换应用容器，不重启整台云服务器，也不停 MySQL。
# 用法：代码覆盖到项目目录后执行  sh deploy/update.sh
set -e
ROOT="$(CDPATH= cd -- "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [ ! -f .env ]; then
  echo "未找到 .env。首次部署请先: cp .env.example .env  再  sh deploy/start.sh"
  exit 1
fi

if command -v docker >/dev/null 2>&1; then
  if docker compose version >/dev/null 2>&1; then
    COMPOSE="docker compose"
  else
    COMPOSE="docker-compose"
  fi
else
  echo "未检测到 Docker。"
  exit 1
fi

# --no-deps：不重建、不重启 mysql
# --no-cache：避免仍用旧镜像，静态页不更新
if ! grep -q "辽ICP备2026022527号" src/main/resources/static/index.html; then
  echo "当前目录没有备案号文件。请确认已把最新项目传到这个目录后再执行。"
  echo "当前目录: $ROOT"
  exit 1
fi

$COMPOSE build --no-cache app
$COMPOSE up -d --no-deps app
echo "应用已更新。数据库和上传文件保持不动。"
echo "健康检查: curl -s http://127.0.0.1/api/health"
echo "备案检查: curl -s http://127.0.0.1/ | grep 辽ICP备 || echo 页面里还没有备案号，镜像可能仍是旧的"
