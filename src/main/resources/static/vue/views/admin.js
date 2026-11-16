const AdminGrants = {
  template: `
  <div class="panel">
    <h3>物业授权</h3>
    <p class="hint">创建后立即写入数据库并出现在下表，该账号可马上登录。删除后会从数据库移除，重启也不会恢复。当前名额 {{ used }} / {{ limit }}。</p>
    <div class="toolbar">
      <span>账号上限</span>
      <input v-model.number="limit" type="number" min="1" max="99" style="width:90px" />
      <button class="btn btn-brand" @click="saveLimit">保存名额</button>
    </div>
    <div class="grid-2">
      <div class="field"><label>物业用户名</label><input v-model="nu.username" maxlength="20" :disabled="used>=limit" placeholder="3～20 位用户名" /></div>
      <div class="field"><label>物业密码</label><input v-model="nu.password" maxlength="32" :disabled="used>=limit" placeholder="6～32 位密码" /></div>
    </div>
    <button class="btn btn-brand" :disabled="used>=limit" @click="create">创建物业账号</button>
    <div class="err">{{ err }}</div>
    <table class="table" style="margin-top:16px">
      <thead><tr><th>用户名</th><th>设置新密码</th><th>状态</th><th>认证管理</th><th>住户查询</th><th>工单处理</th><th>改页面</th><th>收费</th><th>公告</th><th>管理小区</th><th>操作</th></tr></thead>
      <tbody>
        <tr v-for="u in list" :key="u.userId">
          <td><input v-model="u.username" maxlength="20" style="width:120px" /></td>
          <td><input v-model="u.password" maxlength="32" style="width:120px" :placeholder="'留空保持原密码'" type="password" /></td>
          <td>{{ u.status === 1 ? '启用' : '禁用' }}</td>
          <td><input type="checkbox" v-model="u.canProcessResident" /></td><td><input type="checkbox" v-model="u.canViewResident" /></td><td><input type="checkbox" v-model="u.canHandleWork" /></td>
          <td><input type="checkbox" v-model="u.canEditPage" /></td>
          <td><input type="checkbox" v-model="u.canCharge" /></td><td><input type="checkbox" v-model="u.canPublish" /></td>
          <td><label v-for="c in communities" style="display:block"><input type="checkbox" v-model="u.communityIds" :value="c.id" />{{c.name}}</label></td>
          <td>
            <button class="btn btn-brand" @click="saveAccount(u)">保存账号</button>
            <button class="btn btn-brand" @click="save(u)">保存授权</button>
            <button class="btn btn-ghost" @click="toggle(u)">{{ u.status === 1 ? '禁用' : '启用' }}</button>
            <button class="btn btn-ghost" @click="remove(u)">删除</button>
          </td>
        </tr>
      </tbody>
    </table>
  </div>`,
  setup() {
    const list = ref([]); const err = ref(""); const used = ref(0); const limit = ref(5);
    const communities = ref([]);
    const nu = reactive({ username: "", password: "" });
    async function load() {
      const data = await http.get("/api/admin/property-users");
      communities.value=(await http.get("/api/admin/business/context")).communities;
      list.value = data.list || [];
      for(const u of list.value){u.communityIds=(await http.get("/api/admin/business/property-scopes/"+u.userId)).map(r=>r.communityId);}
      used.value = data.used || 0;
      limit.value = data.limit || 5;
    }
    async function saveLimit() {
      try {
        await http.put("/api/admin/property-account-limit", { limit: Number(limit.value) });
        await load();
        err.value = "名额已更新";
      } catch (e) { err.value = e.message; }
    }
    async function create() {
      try {
        const created = await http.post("/api/admin/property-users", { username: nu.username, password: nu.password });
        const name = (created && created.username) || nu.username;
        nu.username = "";
        nu.password = "";
        await load();
        err.value = "已写入数据库：" + name + "，退出后可立即用该账号登录";
      } catch (e) { err.value = e.message; }
    }
    async function remove(u) {
      if (!confirm("确定删除物业账号「" + u.username + "」？将从数据库中删除，无法登录且不可恢复。")) return;
      try {
        await http.post("/api/admin/property-users/" + u.userId + "/delete");
        await load();
        err.value = "已从数据库删除 " + u.username;
      } catch (e) { err.value = e.message; }
    }
    async function saveAccount(u) {
      try {
        await http.put("/api/admin/property-users/" + u.userId + "/account", {
          username: u.username, password: u.password
        });
        await load();
        err.value = "账号已更新：" + u.username;
      } catch (e) { err.value = e.message; }
    }
    async function save(u) {
      try {
        await http.put("/api/admin/grants/" + u.userId, {
          canProcessResident: u.canProcessResident ? 1 : 0,
          canViewResident:u.canViewResident?1:0,canHandleWork:u.canHandleWork?1:0,canEditPage: u.canEditPage ? 1 : 0, canCharge:u.canCharge?1:0, canPublish:u.canPublish?1:0
        });
        await http.post("/api/admin/business/property-scopes/"+u.userId,u.communityIds);
        err.value = "已更新 " + u.username;
      } catch (e) { err.value = e.message; }
    }
    async function toggle(u) {
      try {
        await http.put("/api/admin/property-users/" + u.userId + "/status", { status: u.status === 1 ? 0 : 1 });
        await load();
        err.value = "账号状态已更新";
      } catch (e) { err.value = e.message; }
    }
    onMounted(load);
    return { list, err, nu, communities, used, limit, create, save, saveAccount, toggle, saveLimit, remove };
  }
};

const AdminAccount = {
  template: `
  <div class="panel">
    <h3>超级管理员账号</h3>
    <p class="hint">系统只保留一个超级管理员，用户名和密码已固定，不可新增或修改。</p>
    <div class="grid-2">
      <div class="field"><label>用户名</label><input :value="form.username" readonly class="locked" /></div>
      <div class="field"><label>密码</label><input value="已固定，不可修改" readonly class="locked" /></div>
      <div class="field"><label>姓名</label><input v-model="form.realName" maxlength="20" placeholder="显示名称" /></div>
      <div class="field"><label>联系电话</label><input v-model="form.phone" maxlength="11" inputmode="numeric" placeholder="选填" /></div>
    </div>
    <button class="btn btn-brand" @click="save">保存显示信息</button>
    <div class="err">{{ err }}</div>
  </div>`,
  setup() {
    const form = reactive({ username: "WNeoa", realName: "", phone: "" });
    const err = ref("");
    onMounted(async () => {
      const data = await http.get("/api/admin/profile");
      form.username = data.username || "WNeoa";
      form.realName = data.realName || "";
      form.phone = data.phone || "";
    });
    async function save() {
      err.value = "";
      try {
        const me = await http.put("/api/admin/profile", {
          realName: form.realName,
          phone: form.phone
        });
        saveSession(Object.assign({ token: session().token }, me));
        err.value = "显示信息已保存";
      } catch (e) { err.value = e.message; }
    }
    return { form, err, save };
  }
};

const AdminQuota = {
  template: `
  <div class="panel">
    <h3>住户资料修改次数</h3>
    <table class="table">
      <thead><tr><th>账号</th><th>房主</th><th>房屋</th><th>次数</th><th>操作</th></tr></thead>
      <tbody>
        <tr v-for="r in list" :key="r.userId">
          <td>{{ r.username }}</td>
          <td>{{ r.ownerName }}</td>
          <td>{{ r.buildingNo }}-{{ r.roomNum }}</td>
          <td><input v-model.number="r.modifyQuota" style="width:80px" /></td>
          <td><button class="btn btn-brand" @click="save(r)">发放</button></td>
        </tr>
      </tbody>
    </table>
    <div class="err">{{ err }}</div>
  </div>`,
  setup() {
    const list = ref([]); const err = ref("");
    onMounted(async () => { list.value = await http.get("/api/admin/residents"); });
    async function save(r) {
      try { await http.put("/api/admin/residents/" + r.userId + "/quota", { modifyQuota: r.modifyQuota }); err.value = "已发放"; }
      catch (e) { err.value = e.message; }
    }
    return { list, err, save };
  }
};

const AdminLogs = {
  template: `
  <div class="panel">
    <h3>查询日志</h3>
    <div class="toolbar">
      <input v-model="username" placeholder="账号" />
      <input v-model="path" placeholder="接口路径" />
      <select v-model="sensitive">
        <option value="">全部</option>
        <option value="1">敏感查询</option>
        <option value="0">普通查询</option>
      </select>
      <button class="btn btn-brand" @click="load(1)">查询</button>
    </div>
    <div class="err">{{ err }}</div>
    <table class="table">
      <thead><tr><th>时间</th><th>账号</th><th>角色</th><th>动作</th><th>路径</th><th>IP</th><th>结果</th></tr></thead>
      <tbody>
        <tr v-for="r in records" :key="r.id">
          <td>{{ r.createTime }}</td>
          <td>{{ r.username || '-' }}</td>
          <td>{{ r.roleCode || '-' }}</td>
          <td>{{ r.action }}{{ r.isSensitive === 1 ? ' · 敏感' : '' }}</td>
          <td>{{ r.method }} {{ r.path }}</td>
          <td>{{ r.ip }}</td>
          <td>{{ r.status }}</td>
        </tr>
      </tbody>
    </table>
    <div class="empty" v-if="!records.length">暂无日志</div>
    <div class="btn-row" v-if="pages > 1">
      <button class="btn btn-ghost" :disabled="page<=1" @click="load(page-1)">上一页</button>
      <span class="hint" style="margin:0">第 {{ page }} / {{ pages }} 页</span>
      <button class="btn btn-ghost" :disabled="page>=pages" @click="load(page+1)">下一页</button>
    </div>
  </div>`,
  setup() {
    const records = ref([]);
    const username = ref("");
    const path = ref("");
    const sensitive = ref("");
    const page = ref(1);
    const pages = ref(1);
    const err = ref("");
    async function load(p) {
      err.value = "";
      page.value = p || 1;
      try {
        const data = await http.get("/api/admin/query-logs" + queryString({
          page: page.value, size: 20, username: username.value, path: path.value, sensitive: sensitive.value
        }));
        records.value = data.records || [];
        pages.value = data.pages || 1;
      } catch (e) { err.value = e.message; }
    }
    onMounted(() => load(1));
    return { records, username, path, sensitive, page, pages, err, load };
  }
};
