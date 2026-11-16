const Shell = createShell({
  tone: "resident",
  mark: "户",
  roleChip: "社区住户",
  defaultTitle: "智慧社区住户服务",
  fallbackMenus: [
    { path: "/services", title: "社区服务工作台" },
    { path: "/room", title: "我的房间" },
    { path: "/orders", title: "订单信息" },
    { path: "/repairs", title: "报修信息" },
    { path: "/complaints", title: "投诉信息" },
    { path: "/community", title: "住户交流" },
    { path: "/profile", title: "个人信息" }
  ]
});

var router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: "/login", component: Login, meta: { public: true } },
    { path: "/register", component: Register, meta: { public: true }, props: { mode: "register" } },
    { path: "/forgot", component: ForgotPassword, meta: { public: true } },
    { path: "/complete", component: Complete, meta: { public: false } },
    {
      path: "/", component: Shell,
      children: [
        { path: "services", component: BusinessHub },
        { path: "room", component: Room },
        { path: "orders", component: Orders },
        { path: "repairs", component: Repairs },
        { path: "complaints", component: Complaints },
        { path: "community", component: Community },
        { path: "profile", component: Profile }
      ]
    }
  ]
});

installAuthGuard(router, function (to, s) {
  if (s.roleCode !== "RESIDENT") { clearSession(); return "/login"; }
  if (to.path === "/complete") return true;
  if (!s.profileCompleted && to.path !== "/services") return "/services";
  if (to.path === "/" || to.path === "") return "/services";
  return true;
});

mountApp(router);
