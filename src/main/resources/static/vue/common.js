var APP_SCOPE = window.APP_SCOPE || "resident";

function sk(key) {
  return sessionPrefix() + key;
}

function saveSession(data) {
  localStorage.setItem(sk("token"), data.token || localStorage.getItem(sk("token")) || "");
  localStorage.setItem(sk("roleCode"), data.roleCode || "");
  localStorage.setItem(sk("username"), data.username || "");
  localStorage.setItem(sk("realName"), data.realName || "");
  localStorage.setItem(sk("profileCompleted"), data.profileCompleted ? "1" : "0");
  localStorage.setItem(sk("canProcessResident"), data.canProcessResident ? "1" : "0");
  localStorage.setItem(sk("canEditPage"), data.canEditPage ? "1" : "0");
}

function session() {
  return {
    token: localStorage.getItem(sk("token")),
    roleCode: localStorage.getItem(sk("roleCode")),
    username: localStorage.getItem(sk("username")),
    realName: localStorage.getItem(sk("realName")),
    profileCompleted: localStorage.getItem(sk("profileCompleted")) === "1",
    canProcessResident: localStorage.getItem(sk("canProcessResident")) === "1",
    canEditPage: localStorage.getItem(sk("canEditPage")) === "1"
  };
}

function clearSession() {
  clearSessionByScope();
}

function isAuthPage(path) {
  return path === "/login" || path === "/register" || path === "/forgot";
}

function installAuthGuard(router, check) {
  router.beforeEach(function(to) {
    if(to.meta.public) { clearSession(); return true; }
    if(!session().token) return '/login';
    return check ? check(to,session()) : true;
  });
}

function createShell(opts) {
  return {
    template: `
    <div class="shell tone-${opts.tone}">
      <header class="topbar">
        <div class="brand"><span class="brand-mark sm">${opts.mark}</span><strong>{{ title }}</strong></div>
        <nav class="nav">
          <router-link v-for="m in menus" :key="m.path" :to="m.path">{{ m.title }}</router-link>
        </nav>
        <div class="userbox">
          <span class="role-chip">${opts.roleChip}</span>
          <span class="user-name">{{ realName || username }}</span>
          <button type="button" class="btn-logout" @click="logout">退出</button>
        </div>
      </header>
      <main class="main"><router-view /></main>
      <footer class="site-beian">
        <span>© 2026 智慧社区</span>
        <span class="beian-sep">·</span>
        <a href="https://beian.miit.gov.cn/" target="_blank" rel="noopener noreferrer">辽ICP备2026022527号</a>
        <span class="beian-sep">·</span>
        <a href="https://beian.mps.gov.cn/#/query/webSearch?code=21011102000426" target="_blank" rel="noopener noreferrer"><img src="/beian/gongan.svg" alt="" width="14" height="14">辽公网安备21011102000426号</a>
      </footer>
    </div>`,
    setup() {
      const s = session();
      const title = ref(opts.defaultTitle);
      const menus = ref(visibleMenus(opts.fallbackMenus || []));
      onMounted(async () => {
        ensureBeian();
        try {
          const site = await http.get(apiBase() + "/site");
          if (site && site.siteTitle) title.value = site.siteTitle;
        } catch (e) {}
        try {
          const schema = await http.get(apiBase() + "/schema");
          if (schema && schema.siteTitle) title.value = schema.siteTitle;
          if (schema && Array.isArray(schema.menus) && schema.menus.length) {
            menus.value = visibleMenus([{ path: "/services", title: "社区服务工作台" }].concat(schema.menus)).filter(function(m,i,all){return all.findIndex(x=>x.path===m.path)===i;});
          }
        } catch (e) {}
      });
      function logout() { clearSession(); router.replace("/login"); }
      return {
        title, menus, username: s.username, realName: s.realName, logout,
        canProcess: s.canProcessResident, canEdit: s.canEditPage
      };
    }
  };
}

function visibleMenus(list) {
  const s = session();
  return (list || []).filter(function (m) {
    if (m.needProcess && !s.canProcessResident) return false;
    if (m.needEdit && !s.canEditPage) return false;
    return m.visible !== false;
  });
}

function ensureBeian() {
  if(document.querySelector(".shell .site-beian")){const duplicate=document.querySelector("body > .site-beian");if(duplicate)duplicate.remove();return;}
  if (document.querySelector("body > .site-beian")) return;
  var foot = document.createElement("footer");
  foot.className = "site-beian";
  foot.innerHTML = '<span>© 2026 智慧社区</span><span class="beian-sep"> · </span><a href="https://beian.miit.gov.cn/" target="_blank" rel="noopener noreferrer">辽ICP备2026022527号</a><span class="beian-sep"> · </span><a href="https://beian.mps.gov.cn/#/query/webSearch?code=21011102000426" target="_blank" rel="noopener noreferrer"><img src="/beian/gongan.svg" alt="" width="14" height="14">辽公网安备21011102000426号</a>';
  document.body.appendChild(foot);
}

function mountApp(router) {
  createApp({ template: "<router-view />" }).use(router).mount("#app");
  ensureBeian();
}

function homeOf() { return '/services'; }

function apiBase() {
  return "/api/" + APP_SCOPE;
}

function statusText(s) {
  if (s === 1) return "已受理";
  if (s === 2) return "待居民确认";
  if (s === 3) return "已完成";
  return "未受理";
}

function statusClass(s) {
  return s === 1 || s === 2 || s === 3 ? "ok" : "wait";
}

var REPAIR_TYPES = ["水电维修", "电梯维修", "门禁安防", "门窗锁具", "公共设施", "房屋墙体", "网络通讯", "其他维修"];

function parseTime(value) {
  if (!value) return null;
  if (Array.isArray(value)) {
    return new Date(value[0], (value[1] || 1) - 1, value[2] || 1, value[3] || 0, value[4] || 0, value[5] || 0);
  }
  var date = new Date(typeof value === "string" ? value.replace(" ", "T") : value);
  return isNaN(date.getTime()) ? null : date;
}

function formatTime(value) {
  var date = parseTime(value);
  if (!date) return "";
  function pad(n) { return String(n).padStart(2, "0"); }
  return date.getFullYear() + "-" + pad(date.getMonth() + 1) + "-" + pad(date.getDate())
    + " " + pad(date.getHours()) + ":" + pad(date.getMinutes()) + ":" + pad(date.getSeconds());
}

function isFresh(value) {
  var date = parseTime(value);
  return !!(date && Date.now() - date.getTime() < 120000);
}

var { createApp, ref, reactive, onMounted, onUnmounted, computed } = Vue;
var { createRouter, createWebHashHistory } = VueRouter;

function onlyHan(value) {
  return String(value || "").replace(/[^\u4e00-\u9fa5]/g, "").slice(0, 20);
}

function onlyDigits(value, max) {
  return String(value || "").replace(/\D/g, "").slice(0, max || 32);
}

function isHanName(value) {
  return /^[\u4e00-\u9fa5]{2,20}$/.test(value || "");
}

function isDigitLen(value, len) {
  return new RegExp("^\\d{" + len + "}$").test(value || "");
}

function bindHan(form, warn, key, raw) {
  var next = onlyHan(raw);
  form[key] = next;
  warn[key] = raw !== next;
}

function bindDigit(form, warn, key, max, raw) {
  var next = key==='idCard'?String(raw||'').replace(/[^0-9Xx]/g,'').toUpperCase().slice(0,21):onlyDigits(raw, max);
  form[key] = next;
  warn[key] = key==='idCard'?/[^0-9Xx]/.test(raw):/\D/.test(raw);
}

function markHan(form, warn, key) {
  warn[key] = !isHanName(form[key]);
}

function markDigit(form, warn, key, len) {
  warn[key] = key==='idCard'?!/^(?:\d{17}[\dXx]|\d{21})$/.test(form[key]||''):!isDigitLen(form[key], len);
}

function queryString(params) {
  var q = [];
  Object.keys(params).forEach(function (key) {
    var value = params[key];
    if (value !== "" && value != null) {
      q.push(key + "=" + encodeURIComponent(value));
    }
  });
  return q.length ? "?" + q.join("&") : "";
}

function houseLabelOf(row) {
  if (!row) return "";
  return [row.buildingNo, row.unit, row.roomNum].filter(Boolean).join("-");
}

var profileFields = {
  buildingOwner: "", buildingNo: "", unit: "", roomNum: "", phone: "", emergencyPhone: "",
  email: "", checkInTime: "", area: "", ownerName: "", idCard: ""
};

const PageEdit = {
  template: `
  <div class="panel">
    <h3>修改系统页面信息</h3>
    <div class="field"><label>系统标题</label><input v-model="siteTitle" /></div>
    <div class="field"><label>副标题</label><input v-model="siteSubtitle" /></div>
    <button class="btn btn-brand" @click="save">保存</button>
    <div class="err">{{ err }}</div>
  </div>`,
  setup() {
    const siteTitle = ref(""); const siteSubtitle = ref(""); const err = ref("");
    onMounted(async () => {
      const site = await http.get(apiBase() + "/site");
      siteTitle.value = site.siteTitle; siteSubtitle.value = site.siteSubtitle;
    });
    async function save() {
      try {
        const path = apiBase() + "/page-config";
        await http.put(path, { configKey: "siteTitle", configValue: siteTitle.value });
        await http.put(path, { configKey: "siteSubtitle", configValue: siteSubtitle.value });
        err.value = "已保存";
      } catch (e) { err.value = e.message; }
    }
    return { siteTitle, siteSubtitle, err, save };
  }
};
