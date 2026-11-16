#!/usr/bin/env sh
set -e
ROOT="$(CDPATH= cd -- "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [ ! -f .env ]; then
  echo "请先执行: cp .env.example .env"
  echo "然后编辑 .env，填写 MYSQL_PASSWORD 和 JWT_SECRET，首次初始化时还需填写 SUPER_ADMIN_PASSWORD"
  exit 1
fi

if command -v docker >/dev/null 2>&1; then
  if docker compose version >/dev/null 2>&1; then
    docker compose up -d --build
  else
    docker-compose up -d --build
  fi
  echo "已启动。浏览器访问: http://服务器公网IP/"
  echo "健康检查: http://服务器公网IP/api/health"
else
  echo "未检测到 Docker，请先安装 Docker 后再运行本脚本。"
  exit 1
fi
