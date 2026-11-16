# 云服务器部署

前端已打进 Spring Boot，一个容器（或一个 jar）即可对外提供页面和接口。表结构会在首次启动时自动创建。

## 方式一：Docker（推荐）

云服务器建议 Ubuntu 20+/22+ 或 CentOS 7+，内存不少于 1G。

1. 安全组放行 **80**（或你在 `.env` 里设的 `APP_PORT`）。**不要放行 3306**。
2. 安装 Docker：

```bash
curl -fsSL https://get.docker.com | sh
systemctl enable --now docker
```

国内机器可先配 Docker 镜像加速，再拉镜像。

3. 把整个项目传到服务器，例如 `/opt/smart-community`。
4. 配置密码：

```bash
cd /opt/smart-community
cp .env.example .env
vi .env
```

填写 `MYSQL_PASSWORD` 和 `JWT_SECRET`。全新数据库首次启动时，还需填写 `SUPER_ADMIN_PASSWORD`，用于初始化超级管理员。

5. 启动：

```bash
chmod +x deploy/start.sh deploy/stop.sh deploy/update.sh
sh deploy/start.sh
```

首次构建会下载 JDK/Maven/MySQL，大约几分钟。完成后访问：

- 门户：`http://服务器公网IP/`
- 健康检查：`http://服务器公网IP/api/health`

常用命令：

```bash
docker compose logs -f app
docker compose ps
sh deploy/stop.sh
```

数据在 Docker 卷里：MySQL 库、上传图片。不要随便执行 `docker compose down -v`，会清空数据。

## 日常更新（不要重启整台云服务器）

云服务器开机一次即可。Docker 已配置 `restart: unless-stopped`，机器万一重启，容器也会自动起来。

以后改代码，**不要关机、不要 `reboot`、不要 `deploy/stop.sh`**。覆盖项目文件后只更新应用：

```bash
cd /opt/smart-community
# 保留服务器上已有的 .env，不要用本地空文件覆盖
sh deploy/update.sh
```

这只会重建 `app` 容器。MySQL 继续跑，住户数据、上传图片都还在。

不必每次整包上传。若服务器上是 git 仓库：

```bash
cd /opt/smart-community
git pull
sh deploy/update.sh
```

下列情况**不用**动服务器：只改微信小程序前端、只改 Word 接口文档、只改本机未上线的代码。

Java / `src/main/resources/static` 改了必须跑一次 `update.sh`（程序已在内存里，不重新加载不会生效）。这和重启云服务器不是一回事。

## 方式二：jar + 本机 MySQL

适合服务器上已经装好 MySQL / 用了云数据库。

1. 本机打包：

```bash
mvn -DskipTests package
```

得到 `target/smart-community-1.0.0.jar`。

2. 在 MySQL 中创建三个库：`smart_community_admin`、`smart_community_property`、`smart_community_resident`（utf8mb4）。也可把 `deploy/mysql-init/01-databases.sql` 导入。
3. 上传 jar 到 `/opt/smart-community/`，复制 `.env.example` 为 `/opt/smart-community/.env`，取消注释并填写：

```
MYSQL_HOST=127.0.0.1
MYSQL_PASSWORD=你的密码
JWT_SECRET=你的密钥
SUPER_ADMIN_PASSWORD=首次初始化时使用的强密码
```

云数据库时把 `MYSQL_HOST` 改成内网地址。

4. 安装 JDK 11，注册服务：

```bash
sudo mkdir -p /opt/smart-community/uploads
sudo cp deploy/smart-community.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now smart-community
```

默认监听 `8080`。前面再挂 Nginx 时，把 `deploy/nginx.conf` 拷到站点配置即可。有域名后可用 certbot 开 HTTPS。

## 说明

- 生产环境使用 `prod` 配置，数据库密码和 JWT 只来自环境变量，不要写进代码仓库。
- 图片上传目录可通过 `UPLOAD_DIR` 指定，Docker 中已挂卷持久化。
- 本机开发使用 `localhost` MySQL。启动前设置环境变量 `MYSQL_PASSWORD` 和 `JWT_SECRET`，新库还需设置 `SUPER_ADMIN_PASSWORD`。运行验收脚本时也需要这三个环境变量。

## 常见故障

### 接口返回"操作成功"，但手机收不到验证码

先看启动日志里的通道，再对照配置：

```bash
journalctl -u smart-community -n 30 --no-pager | grep 短信
```

- 日志出现 `短信验证码通道=demo`：短信凭证没生效。逐一确认 `.env` 里的 `SMS_PROVIDER`、
  `SMS_ACCESS_KEY_ID`、`SMS_ACCESS_KEY_SECRET`、`SMS_SIGN_NAME`、`SMS_TEMPLATE_*`
  都已**取消注释**并填好（被 `#` 注释掉的行等于没配）。
- **部署目录里不要保留 `application-local.yml`**。它通过 `spring.config.import` 引入，
  优先级高于 `application.yml`，会把 `provider` 静默覆盖成 `demo`（那是本地开发用的）。
  `prod` 配置已显式重述短信配置来兜底，并且启动校验会在 prod 遇到 demo 通道时直接让服务启动失败，
  不会再出现"接口返回成功、验证码其实没发"。
- 号码认证服务（PNVS，个人认证账号走这条）：必须填控制台的**赠送签名 + 赠送模板**，
  两者要配套，模板 CODE 是纯数字（如 `100001`）。
- 阿里云返回 403 / 未授权：检查 RAM 用户是否具备号码认证服务（dypns）或短信服务（dysms）权限。
- 迁移到新的阿里云账号时，记得删掉 `_local-backup/` 里备份的旧 `application-local.yml`。

### 服务一直 activating / 启动即退出

```bash
journalctl -u smart-community -n 40 --no-pager
```

- `java.net.UnknownHostException: mysql`：`.env` 里 `MYSQL_HOST` 没设置或仍是注释状态；
  裸机 / jar 部署要设成 `127.0.0.1`（默认值只需 Docker 场景显式覆盖）。
- `IllegalStateException: 生产环境短信通道解析为 demo`：见上一节，修好短信配置或临时加
  `SMS_ALLOW_DEMO=true`。
