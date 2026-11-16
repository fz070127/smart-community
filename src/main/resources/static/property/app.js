const Shell = createShell({
  tone: "property",
  mark: "物",
  roleChip: "物业管理",
  defaultTitle: "智慧社区物业管理",
  fallbackMenus: [
    { path: "/services", title: "社区服务工作台" },
    { path: "/dashboard", title: "数据看板" },
    { path: "/residents", title: "住户信息", needProcess: true },
    { path: "/repairs", title: "报修处理", needProcess: true },
    { path: "/complaints", title: "投诉处理", needProcess: true },
    { path: "/notices", title: "通知公告" },
    { path: "/bills", title: "账单管理", needProcess: true },
    { path: "/page", title: "页面信息", needEdit: true }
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
        { path: "dashboard", component: PDashboard },
        { path: "residents", component: PResidents },
        { path: "repairs", component: PRepairs },
        { path: "complaints", component: PComplaints },
        { path: "notices", component: PNotices },
        { path: "bills", component: PBills },
        { path: "page", component: PageEdit }
      ]
    }
  ]
});

installAuthGuard(router, function (to, s) {
  if (s.roleCode !== "PROPERTY") { clearSession(); return "/login"; }
  if (to.path === "/" || to.path === "") return "/services";
  return true;
});

mountApp(router);
