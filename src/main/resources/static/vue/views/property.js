const PDashboard = {
  template: `
  <div>
    <div class="dash-kpis">
      <div class="dash-kpi"><span>住户户数</span><b>{{ d.households || 0 }}</b></div>
      <div class="dash-kpi"><span>报修总量</span><b>{{ d.repairs || 0 }}</b></div>
      <div class="dash-kpi"><span>投诉总量</span><b>{{ d.complaints || 0 }}</b></div>
      <div class="dash-kpi"><span>综合满意度</span><b>{{ satText }}</b></div>
    </div>
    <div class="chart-grid">
      <div class="chart-card"><h4>入住户结构 · 楼栋分布</h4><canvas ref="c1"></canvas></div>
      <div class="chart-card"><h4>入住户结构 · 户型</h4><canvas ref="c2"></canvas></div>
      <div class="chart-card"><h4>近六月业务量</h4><canvas ref="c3"></canvas></div>
      <div class="chart-card"><h4>业务满意度评价</h4><canvas ref="c4"></canvas></div>
    </div>
    <div class="panel" style="margin-top:16px">
      <h3>业务概览</h3>
      <p class="hint">报修办结率 {{ (d.satisfaction && d.satisfaction.repairDoneRate) || 0 }}%，投诉办结率 {{ (d.satisfaction && d.satisfaction.complaintDoneRate) || 0 }}%。评价来自住户对已完成报修的 1～5 分评分。</p>
    </div>
    <div class="err">{{ err }}</div>
  </div>`,
  setup() {
    const d = reactive({ satisfaction: {} });
    const err = ref("");
    const c1 = ref(null), c2 = ref(null), c3 = ref(null), c4 = ref(null);
    const charts = [];
    const satText = computed(() => {
      const s = d.satisfaction || {};
      if (s.ratedCount) return s.avgScore + " 分";
      return (s.repairDoneRate || 0) + "%";
    });
    const colors = ["#5b6cff", "#1aa88a", "#e08a3c", "#0071e3", "#af52de", "#64d2ff"];
    function series(list) {
      const rows = list || [];
      return { labels: rows.map(x => x.name), values: rows.map(x => x.value) };
    }
    function make(el, type, labels, values, extra) {
      if (typeof Chart === "undefined" || !el) return;
      const chart = new Chart(el, Object.assign({
        type,
        data: {
          labels,
          datasets: [{ data: values, backgroundColor: colors, borderColor: "#5b6cff", borderWidth: type === "line" ? 2.5 : 0, fill: type === "line", tension: 0.35 }]
        },
        options: {
          responsive: true,
          plugins: { legend: { display: type !== "bar" && type !== "line" } },
          scales: type === "doughnut" ? {} : { y: { beginAtZero: true, ticks: { precision: 0 } } }
        }
      }, extra || {}));
      charts.push(chart);
    }
    onMounted(async () => {
      try {
        Object.assign(d, await http.get("/api/property/stats"));
        const b = series(d.buildings), t = series(d.houseTypes), m = series(d.monthlyVolume), s = series((d.satisfaction || {}).scoreDist);
        make(c1.value, "bar", b.labels, b.values);
        make(c2.value, "doughnut", t.labels, t.values);
        make(c3.value, "line", m.labels, m.values);
        make(c4.value, "doughnut", s.labels, s.values);
      } catch (e) { err.value = e.message; }
    });
    onUnmounted(() => charts.forEach(c => c.destroy()));
    return { d, err, c1, c2, c3, c4, satText };
  }
};

const PResidents = {
  template: `
  <div class="panel">
    <h3>住户信息</h3>
    <p class="hint">列表仅显示脱敏联系方式。查看完整电话或邮箱将记入查询日志。</p>
    <div class="err">{{ err }}</div>
    <table class="table">
      <thead><tr><th>账号</th><th>房主</th><th>楼号</th><th>单元</th><th>门牌</th><th>电话</th><th>邮箱</th><th></th></tr></thead>
      <tbody>
        <tr v-for="r in list" :key="r.userId">
          <td>{{ r.username }}</td><td>{{ r.ownerName }}</td><td>{{ r.buildingNo }}</td>
          <td>{{ r.unit }}</td><td>{{ r.roomNum }}</td>
          <td>{{ r.phone }}</td><td>{{ r.email }}</td>
          <td><button class="btn btn-ghost" @click="open(r)">查看</button></td>
        </tr>
      </tbody>
    </table>
    <div class="modal-mask" v-if="detail">
      <div class="modal">
        <h3>住户联系方式</h3>
        <p>房主：{{ detail.ownerName }}</p>
        <p>电话：{{ detail.phone }}</p>
        <p>紧急电话：{{ detail.emergencyPhone }}</p>
        <p>邮箱：{{ detail.email }}</p>
        <div class="btn-row"><button class="btn btn-ghost" @click="detail=null">关闭</button></div>
      </div>
    </div>
  </div>`,
  setup() {
    const list = ref([]); const err = ref(""); const detail = ref(null);
    onMounted(async () => {
      try { list.value = await http.get("/api/property/residents"); }
      catch (e) { err.value = e.message; }
    });
    async function open(r) {
      try { detail.value = await http.get("/api/property/residents/" + r.userId); }
      catch (e) { err.value = e.message; }
    }
    return { list, err, detail, open };
  }
};

const PRepairs = {
  template: `
  <div class="panel">
    <h3>报修处理</h3>
    <div class="err">{{ err }}</div>
    <div class="row-item" v-for="r in list" :key="r.id">
      <div style="width:100%">
        <div>{{ r.residentName || '住户' }} · {{ r.houseLabel }} · {{ r.repairType }} · {{ r.description }}</div>
        <div class="hint">状态 {{ statusText(r.status) }}</div>
        <img v-if="r.imgUrl" class="thumb" :src="r.imgUrl" alt="住户照片" />
        <div class="toolbar">
          <select v-model.number="r.newStatus">
            <option :value="0">未受理</option>
            <option :value="1">已受理</option>
            <option :value="2">待居民确认</option>
          </select>
          <input v-model="r.feedbackText" placeholder="反馈文字" />
          <input type="file" @change="e => file(e, r)" />
          <button class="btn btn-brand" @click="save(r)">保存</button>
        </div>
      </div>
    </div>
  </div>`,
  setup() {
    const list = ref([]); const err = ref("");
    async function load() {
      const data = await http.get("/api/property/repairs");
      list.value = (data || []).map(x => Object.assign({ newStatus: x.status }, x));
    }
    async function file(e, r) {
      const f = e.target.files[0];
      if (!f) return;
      r.feedbackImg = await http.upload(f);
    }
    async function save(r) {
      try {
        await http.put("/api/property/repairs/" + r.id + "/handle", {
          status: r.newStatus, feedbackText: r.feedbackText, feedbackImg: r.feedbackImg
        });
        await load();
      } catch (e) { err.value = e.message; }
    }
    onMounted(async () => { try { await load(); } catch (e) { err.value = e.message; } });
    return { list, err, save, file, statusText };
  }
};

const PComplaints = {
  template: `
  <div class="panel">
    <h3>投诉处理</h3>
    <div class="err">{{ err }}</div>
    <div class="row-item" v-for="c in list" :key="c.id">
      <div style="width:100%">
        <div>{{ c.residentName || '住户' }} · {{ c.houseLabel }}</div>
        <div>{{ c.content }}</div>
        <div class="toolbar">
          <select v-model.number="c.newStatus">
            <option :value="0">未受理</option>
            <option :value="1">已受理</option>
            <option :value="2">待居民确认</option>
          </select>
          <input v-model="c.reply" placeholder="回复" />
          <button class="btn btn-brand" @click="save(c)">保存</button>
        </div>
      </div>
    </div>
  </div>`,
  setup() {
    const list = ref([]); const err = ref("");
    async function load() {
      list.value = ((await http.get("/api/property/complaints")) || []).map(x => Object.assign({ newStatus: x.status }, x));
    }
    async function save(c) {
      try {
        await http.put("/api/property/complaints/" + c.id + "/handle", { status: c.newStatus, reply: c.reply });
        await load();
      } catch (e) { err.value = e.message; }
    }
    onMounted(async () => { try { await load(); } catch (e) { err.value = e.message; } });
    return { list, err, save };
  }
};

const PNotices = {
  template: `
  <div class="panel">
    <h3>通知公告</h3>
    <div class="field"><label>标题</label><input v-model="form.title" maxlength="100" /></div>
    <div class="field"><label>内容</label><textarea rows="3" v-model="form.content"></textarea></div>
    <div class="btn-row">
      <button class="btn btn-brand" @click="save">{{ form.id ? '保存修改' : '发布公告' }}</button>
      <button v-if="form.id" class="btn btn-ghost" @click="reset">取消编辑</button>
    </div>
    <div class="err">{{ err }}</div>
    <div class="row-item" v-for="n in list" :key="n.id">
      <div>
        <div><b>{{ n.title }}</b> <span class="hint">{{ n.status === 1 ? '已发布' : '已下架' }}</span></div>
        <div class="hint">{{ n.content }}</div>
      </div>
      <div class="btn-row">
        <button class="btn btn-ghost" @click="edit(n)">编辑</button>
        <button class="btn btn-ghost" @click="toggle(n)">{{ n.status === 1 ? '下架' : '发布' }}</button>
        <button class="btn btn-ghost" @click="del(n)">删除</button>
      </div>
    </div>
  </div>`,
  setup() {
    const list = ref([]);
    const form = reactive({ id: null, title: "", content: "" });
    const err = ref("");
    function reset() { form.id = null; form.title = ""; form.content = ""; }
    async function load() { list.value = await http.get("/api/property/notices"); }
    async function save() {
      try {
        if (form.id) {
          await http.put("/api/property/notices/" + form.id, { title: form.title, content: form.content });
        } else {
          await http.post("/api/property/notices", { title: form.title, content: form.content });
        }
        reset();
        await load();
        err.value = "已保存";
      } catch (e) { err.value = e.message; }
    }
    function edit(n) { form.id = n.id; form.title = n.title; form.content = n.content; }
    async function toggle(n) {
      try {
        await http.put("/api/property/notices/" + n.id, { status: n.status === 1 ? 0 : 1 });
        await load();
      } catch (e) { err.value = e.message; }
    }
    async function del(n) { await http.del("/api/property/notices/" + n.id); await load(); }
    onMounted(async () => { try { await load(); } catch (e) { err.value = e.message; } });
    return { list, form, err, save, reset, edit, toggle, del };
  }
};

const PBills = {
  template: `
  <div class="panel">
    <h3>账单管理</h3>
    <div class="grid-2">
      <div class="field"><label>房屋</label><input :value="form.houseLabel || form.houseId" readonly class="locked" placeholder="请从下表选用住户" /></div>
      <div class="field"><label>费用类型</label><input v-model="form.feeType" /></div>
      <div class="field"><label>金额</label><input v-model="form.money" inputmode="decimal" /></div>
      <div class="field"><label>账期</label><input v-model="form.yearMonth" placeholder="2026-08" /></div>
    </div>
    <p class="hint">选用住户后生成未支付账单，住户可在订单页缴费。下表可查看全部账单。</p>
    <button class="btn btn-brand" @click="add">生成未支付账单</button>
    <div class="err">{{ err }}</div>
    <table class="table" style="margin-top:16px">
      <thead><tr><th>房主</th><th>门牌</th><th></th></tr></thead>
      <tbody>
        <tr v-for="r in residents" :key="r.userId">
          <td>{{ r.ownerName }}</td><td>{{ r.buildingNo }}-{{ r.unit }}-{{ r.roomNum }}</td>
          <td><button class="btn btn-ghost" @click="pick(r)">选用</button></td>
        </tr>
      </tbody>
    </table>
    <h3 style="margin-top:24px">已生成账单</h3>
    <table class="table">
      <thead><tr><th>房主</th><th>门牌</th><th>费用</th><th>账期</th><th>金额</th><th>状态</th></tr></thead>
      <tbody>
        <tr v-for="b in bills" :key="b.id">
          <td>{{ b.ownerName || '-' }}</td>
          <td>{{ b.houseLabel || b.houseId }}</td>
          <td>{{ b.feeType }}</td>
          <td>{{ b.yearMonth }}</td>
          <td>{{ b.money }}</td>
          <td>{{ b.payStatus === 1 ? '已支付' : '未支付' }}</td>
        </tr>
      </tbody>
    </table>
    <div class="empty" v-if="!bills.length">暂无账单</div>
  </div>`,
  setup() {
    const now = new Date();
    const month = now.getFullYear() + "-" + String(now.getMonth() + 1).padStart(2, "0");
    const form = reactive({ houseId: "", houseLabel: "", feeType: "物业费", money: "", yearMonth: month });
    const err = ref(""); const residents = ref([]); const bills = ref([]);
    async function load() {
      residents.value = await http.get("/api/property/residents");
      bills.value = await http.get("/api/property/bills");
    }
    onMounted(async () => {
      try { await load(); } catch (e) { err.value = e.message; }
    });
    async function add() {
      try {
        await http.post("/api/property/bills", {
          houseId: Number(form.houseId), feeType: form.feeType, money: Number(form.money), yearMonth: form.yearMonth
        });
        err.value = "已生成";
        await load();
      } catch (e) { err.value = e.message; }
    }
    function pick(r) {
      form.houseId = r.houseId;
      form.houseLabel = r.ownerName + " · " + houseLabelOf(r);
    }
    return { form, err, residents, bills, add, pick };
  }
};
