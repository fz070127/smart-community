# 智慧社区住户小程序

把网页住户端改成了微信小程序（WXML / WXSS / JS）。**不改后端 Java**，继续调用现有 `/api/resident/**`、`/api/mp/**`。

## 怎么打开

1. 先在本机或服务器把 Spring Boot 跑起来。
2. 用[微信开发者工具](https://developers.weixin.qq.com/miniprogram/dev/devtools/download.html)导入本目录：`miniprogram`。
3. AppID 已写入为 `wx1bc5cf6b36434d04`。微信登录还需配置**这个小程序自己的** `WX_SECRET`（小程序后台「开发 → 开发管理 → 开发设置」）。旧小游戏账号的 Secret 不能用。
4. 在小程序后台「开发管理 → 开发设置 → 服务器域名」中，将 `https://sqglxt.com` 添加到 **request 合法域名**和 **uploadFile 合法域名**。
5. `utils/config.js` 已配置服务器后端地址。重新编译小程序，关闭「不校验合法域名」后进行真机测试；服务器必须提供有效 HTTPS 证书，并同步配置当前小程序的 `WX_APPID` 和 `WX_SECRET`。

```js
baseUrl: "https://sqglxt.com"   // 服务器后端，不添加 /api 后缀
```

## 页面对照

| 小程序 | 原住户网页 | 接口 |
| --- | --- | --- |
| 登录 / 微信登录 | `/login` | `POST /api/resident/login`、`POST /api/mp/wx/login` |
| 注册 / 绑定 | `/register` | `POST /api/resident/register`、`/api/mp/wx/bind`、`/api/mp/wx/register` |
| 找回密码 | `/forgot` | `/api/resident/forgot/*` |
| 完善资料 | `/complete` | `POST /api/resident/complete-profile` |
| 首页 Tab | 首页聚合 | `GET /api/mp/home` |
| 报修 Tab | `/repairs` | `/api/resident/repairs`、`/api/upload` |
| 邻里 Tab | `/community` | `/api/resident/posts` |
| 我的 Tab | 菜单 | `/api/resident/me` |
| 我的房间 | `/room` | `/api/resident/profile`、`/notices` |
| 订单 | `/orders` | `/api/resident/bills` |
| 投诉 | `/complaints` | `/api/resident/complaints` |
| 个人信息 | `/profile` | `PUT /api/resident/profile` |

管理端、物业端仍是网页，不在这个小程序里。
