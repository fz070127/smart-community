const Login = {
  template: `
  <div class="page-auth">
    <div class="auth-card" :class="'scope-' + scope">
      <div class="auth-side">
        <div class="brand-mark">社</div>
        <p class="brand-kicker">智慧社区</p>
        <h1>{{ site.siteTitle || '欢迎回来' }}</h1>
        <p class="brand-lead">{{ site.siteSubtitle || '简洁、安全、随时可用' }}</p>
        <ul class="brand-points">
          <li>为社区生活而设计</li>
          <li>登录后即可使用全部服务</li>
          <li>界面简洁，操作一目了然</li>
        </ul>
      </div>
      <form class="auth-form" autocomplete="off" @submit.prevent="submit">
        <h2>{{ loginTitle }}</h2>
        <p class="form-lead">{{ loginLead }}</p>
        <div class="field">
          <label>账号</label>
          <input v-model="form.username" autocomplete="off" placeholder="请输入账号" />
        </div>
        <div class="field">
          <label>密码</label>
          <input type="password" v-model="form.password" autocomplete="new-password" placeholder="请输入密码" />
        </div>
        <div class="err">{{ err }}</div>
        <button type="submit" class="btn btn-brand btn-block" :disabled="loading">{{ loading ? '登录中…' : '登录' }}</button>
        <p class="auth-foot" v-if="scope==='resident'">
          还没有账号？<span class="link" @click="$router.push('/register')">住户注册</span>
          　<span class="link" @click="$router.push('/forgot')">忘记密码</span>
        </p>
        <p class="auth-foot"><a class="link" href="/">返回系统入口</a></p>
      </form>
    </div>
  </div>`,
  setup() {
    const form = reactive({ username: "", password: "" });
    const err = ref("");
    const loading = ref(false);
    const site = reactive({ siteTitle: "", siteSubtitle: "" });
    onMounted(async () => {
      try { Object.assign(site, await http.get(apiBase() + "/site")); } catch (e) {}
    });
    async function submit() {
      if (loading.value) return;
      err.value = "";
      if (!form.username || !form.password) {
        err.value = "请输入账号和密码";
        return;
      }
      loading.value = true;
      try {
        const data = await http.post(apiBase() + "/login", form);
        saveSession(data);
        if (APP_SCOPE === "resident" && !data.profileCompleted) router.replace("/services");
        else router.replace(homeOf());
      } catch (e) { err.value = e.message; }
      finally { loading.value = false; }
    }
    const titles = { admin: "超级管理员登录", property: "物业登录", resident: "住户登录" };
    const leads = { admin: "请使用超级管理员账号登录", property: "请使用物业账号登录", resident: "请使用住户账号登录" };
    return {
      form, err, site, loading, submit, scope: APP_SCOPE,
      loginTitle: titles[APP_SCOPE] || "登录",
      loginLead: leads[APP_SCOPE] || "请登录"
    };
  }
};
