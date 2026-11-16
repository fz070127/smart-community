const Shell = createShell({
  tone: "admin",
  mark: "管",
  roleChip: "超级管理",
  defaultTitle: "智慧社区超级管理",
  fallbackMenus: [
    { path: "/services", title: "社区服务工作台" },
    { path: "/account", title: "管理员账号" },
    { path: "/grants", title: "物业授权" },
    { path: "/quota", title: "住户修改次数" },
    { path: "/logs", title: "查询日志" },
    { path: "/pages", title: "系统页面" }
  ]
});

var router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: "/login", component: Login, meta: { public: true } },
    {
      path: "/", component: Shell,
      children: [
        { path: "services", component: BusinessHub },
        { path: "account", component: AdminAccount },
        { path: "grants", component: AdminGrants },
        { path: "quota", component: AdminQuota },
        { path: "logs", component: AdminLogs },
        { path: "pages", component: PageEdit }
      ]
    }
  ]
});

installAuthGuard(router, function (to, s) {
  if (s.roleCode !== "SUPER_ADMIN") { clearSession(); return "/login"; }
  if (to.path === "/" || to.path === "") return "/services";
  return true;
});

mountApp(router);
