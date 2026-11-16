const Room = {
  template: `
  <div>
    <div class="panel">
      <h3>我的房间</h3>
      <div class="grid-2">
        <div class="field"><label>住户姓名</label><input :value="p.buildingOwner" readonly class="locked" /></div>
        <div class="field"><label>单元楼号</label><input :value="p.buildingNo" readonly class="locked" /></div>
        <div class="field"><label>单元</label><input :value="p.unit" readonly class="locked" /></div>
        <div class="field"><label>门牌号</label><input :value="p.roomNum" readonly class="locked" /></div>
        <div class="field"><label>联系电话</label><input :value="p.phone" readonly class="locked" /></div>
        <div class="field"><label>紧急联系电话</label><input :value="p.emergencyPhone" readonly class="locked" /></div>
        <div class="field"><label>邮箱</label><input :value="p.email" readonly class="locked" /></div>
      </div>
      <p class="hint">以上信息注册后锁定。剩余修改次数：{{ p.modifyQuota || 0 }}</p>
    </div>
    <div class="panel" style="margin-top:16px">
      <h3>社区公告</h3>
      <div class="row-item" v-for="n in notices" :key="n.id">
        <div>
          <div><b>{{ n.title }}</b></div>
          <div class="hint">{{ n.publishTime }}</div>
          <div style="margin-top:6px">{{ n.content }}</div>
        </div>
      </div>
      <div class="empty" v-if="!notices.length">暂无公告</div>
    </div>
  </div>`,
  setup() {
    const p = reactive({});
    const notices = ref([]);
    onMounted(async () => {
      Object.assign(p, await http.get("/api/resident/profile"));
      try { notices.value = await http.get("/api/resident/notices") || []; } catch (e) { notices.value = []; }
    });
    return { p, notices };
  }
};

const Profile = {
  template: `
  <div class="panel">
    <h3>个人信息</h3>
    <div class="grid-2">
      <div class="field"><label>入住时间</label><input v-model="form.checkInTime" :readonly="locked" :class="{locked: locked}" /></div>
      <div class="field"><label>房间面积</label><input v-model="form.area" :readonly="locked" :class="{locked: locked}" /></div>
      <div class="field" :class="{'is-warn': !locked && warn.ownerName}">
        <label>房主姓名</label>
        <input :value="form.ownerName" :readonly="locked" :class="{locked: locked}" maxlength="20" placeholder="请输入房主姓名" @input="typeHan('ownerName', $event)" @blur="!locked && checkHan('ownerName')" />
        <div class="field-pop-msg" v-if="!locked">仅可输入汉字，需 2～20 个字</div>
      </div>
      <div class="field" :class="{'is-warn': !locked && warn.idCard}">
        <label>房主身份证号</label>
        <input :value="locked ? form.idCardMasked : form.idCard" maxlength="21" inputmode="text" :readonly="locked" :class="{locked: locked}" placeholder="请输入身份证号" @input="typeDigit('idCard', 21, $event)" @blur="!locked && checkDigit('idCard', 21)" />
        <div class="field-pop-msg" v-if="!locked">仅可输入数字，需18位，末位可X</div>
      </div>
      <div class="field" :class="{'is-warn': !locked && warn.phone}">
        <label>联系电话</label>
        <input :value="form.phone" maxlength="11" inputmode="text" :readonly="locked" :class="{locked: locked}" placeholder="请输入联系电话" @input="typeDigit('phone', 11, $event)" @blur="!locked && checkDigit('phone', 11)" />
        <div class="field-pop-msg" v-if="!locked">仅可输入数字，必须是 11 位</div>
      </div>
      <div class="field" v-if="!locked">
        <label>换绑手机号验证码</label>
        <div class="code-row">
          <input v-model="form.code" maxlength="6" inputmode="numeric" placeholder="改手机号时必填" />
          <button type="button" class="btn btn-ghost" :disabled="sending || cool > 0" @click="sendCode">{{ sendText }}</button>
        </div>
        <div class="field-pop-msg">仅当更换联系电话时需要：验证码发送到新号码</div>
      </div>
      <div class="field"><label>邮箱</label><input v-model="form.email" :readonly="locked" :class="{locked: locked}" /></div>
    </div>
    <p class="hint">身份证号，仅显示前六位与后两位。剩余修改次数：{{ form.modifyQuota || 0 }}</p>
    <div class="err">{{ err }}</div>
    <button v-if="!locked" class="btn btn-brand" @click="save">保存修改（消耗 1 次）</button>
  </div>`,
  setup() {
    const form = reactive(Object.assign({ idCardMasked: "", locked: true, modifyQuota: 0, code: "" }, profileFields));
    const err = ref("");
    const warn = reactive({});
    const originalPhone = ref("");
    const sending = ref(false);
    const cool = ref(0);
    let codeTimer = null;
    const sendText = computed(() => sending.value ? "发送中…" : (cool.value > 0 ? cool.value + " 秒" : "获取验证码"));
    const locked = computed(() => form.locked);
    function typeHan(key, e) { if (!form.locked) bindHan(form, warn, key, e.target.value); }
    function typeDigit(key, max, e) { if (!form.locked) bindDigit(form, warn, key, max, e.target.value); }
    function checkHan(key) { markHan(form, warn, key); }
    function checkDigit(key, max) { markDigit(form, warn, key, max); }
    async function load() {
      const profile = await http.get("/api/resident/profile");
      Object.assign(form, profile);
      originalPhone.value = profile.phone || "";
    }
    onMounted(load);
    async function sendCode() {
      err.value = "";
      if (!isDigitLen(form.phone, 11)) { warn.phone = true; err.value = "请先填写 11 位联系电话"; return; }
      sending.value = true;
      try {
        const data = await http.post("/api/resident/sms-code/send", { phone: form.phone, scene: "BIND_PHONE" });
        cool.value = 60;
        if (codeTimer) clearInterval(codeTimer);
        codeTimer = setInterval(() => { cool.value -= 1; if (cool.value <= 0) { clearInterval(codeTimer); codeTimer = null; } }, 1000);
        if (data && data.demoCode) {
          form.code = data.demoCode;
          err.value = "当前为演示发送（未接入短信），验证码已自动填入";
        }
      } catch (e) { err.value = e.message; }
      finally { sending.value = false; }
    }
    onUnmounted(() => { if (codeTimer) clearInterval(codeTimer); });
    async function save() {
      err.value = "";
      checkHan("ownerName");
      checkDigit("phone", 11);
      checkDigit("idCard", 21);
      try {
        if (warn.ownerName) throw new Error("请按输入框下方提示填写姓名");
        if (warn.phone) throw new Error("请按输入框下方提示填写电话");
        if (warn.idCard) throw new Error("请按输入框下方提示填写身份证号");
        if (form.phone !== originalPhone.value && !isDigitLen(form.code, 6)) {
          throw new Error("更换联系电话需要新号码收到的 6 位验证码");
        }
        await http.put("/api/resident/profile", Object.assign({}, form, { area: Number(form.area) }));
        await load();
        form.code = "";
      } catch (e) { err.value = e.message; }
    }
    return { form, locked, err, warn, save, sending, cool, sendText, sendCode, typeHan, typeDigit, checkHan, checkDigit };
  }
};

const Orders = {
  template: `
  <div class="panel">
    <h3>订单信息</h3>
    <div class="toolbar">
      <select v-model="payStatus">
        <option value="">全部</option>
        <option value="0">未支付</option>
        <option value="1">已支付</option>
      </select>
      <input v-model="keyword" placeholder="费用类型" />
      <button class="btn btn-brand" @click="query">查询</button>
      <button class="btn btn-ghost" @click="reset">重置</button>
    </div>
    <table class="table">
      <thead><tr><th>费用类型</th><th>账期</th><th>金额</th><th>状态</th><th>操作</th></tr></thead>
      <tbody>
        <tr v-for="b in list" :key="b.id">
          <td>{{ b.feeType }}</td>
          <td>{{ b.yearMonth }}</td>
          <td>{{ b.money }}</td>
          <td>{{ b.payStatus === 1 ? '已支付' : '未支付' }}</td>
          <td>
            <button v-if="b.payStatus !== 1" class="btn btn-orange" @click="pay(b)">虚拟缴费</button>
            <button v-else class="btn btn-disabled" disabled>已支付</button>
          </td>
        </tr>
      </tbody>
    </table>
    <div class="empty" v-if="!list.length">暂无账单</div>
    <div class="err">{{ err }}</div>
  </div>`,
  setup() {
    const list = ref([]);
    const payStatus = ref("");
    const keyword = ref("");
    const err = ref("");
    async function query() {
      err.value = "";
      list.value = await http.get("/api/resident/bills" + queryString({ payStatus: payStatus.value, keyword: keyword.value }));
    }
    function reset() { payStatus.value = ""; keyword.value = ""; query(); }
    async function pay(b) {
      if(!confirm("确认虚拟缴费？不会扣除真实资金。")) return;
      try { await http.put("/api/resident/bills/" + b.id + "/pay"); await query(); }
      catch (e) { err.value = e.message; }
    }
    onMounted(query);
    return { list, payStatus, keyword, err, query, reset, pay };
  }
};

const Repairs = {
  template: `
  <div class="panel">
    <h3>报修信息</h3>
    <div class="grid-2">
      <div class="field">
        <label>报修类型</label>
        <select v-model="form.repairType">
          <option value="">请选择报修类型</option>
          <option v-for="t in repairTypes" :key="t" :value="t">{{ t }}</option>
        </select>
      </div>
      <div class="field"><label>问题描述</label><input v-model="form.description" /></div>
    </div>
    <div class="field">
      <label>现场照片（选填）</label>
      <input type="file" accept="image/*" @change="pick" />
      <img v-if="form.imgUrl" class="thumb" :src="form.imgUrl" alt="报修照片" />
    </div>
    <button class="btn btn-brand" @click="add">提交报修</button>
    <div class="err">{{ err }}</div>
    <div style="margin-top:18px">
      <div class="row-item" :class="{clickable: r.status===3}" v-for="r in list" :key="r.id" @click="open(r)">
        <div>
          <div>{{ r.repairType }} · {{ r.description }}</div>
          <div class="hint">{{ r.createTime }}{{ r.status===3 ? '（点击查看物业反馈照片）' : '' }}</div>
          <div class="hint" v-if="r.status===3" @click.stop>
            <span v-if="r.evaluate">已评价 {{ r.evaluate }} 分</span>
            <span v-else>满意度
              <button class="btn btn-ghost star-btn" v-for="n in [1,2,3,4,5]" :key="n" @click.stop="rate(r, n)">{{ n }}</button>
            </span>
          </div>
        </div>
        <div class="status" :class="statusClass(r.status)">{{ statusText(r.status) }}</div>
      </div>
    </div>
    <div class="modal-mask" v-if="detail">
      <div class="modal">
        <h3>物业反馈</h3>
        <p class="hint" v-if="detail.imgUrl">住户提交照片</p>
        <img v-if="detail.imgUrl" :src="detail.imgUrl" alt="报修照片" />
        <p>{{ detail.feedbackText || '暂无文字反馈' }}</p>
        <p class="hint" v-if="detail.feedbackImg">物业反馈照片</p>
        <img v-if="detail.feedbackImg" :src="detail.feedbackImg" alt="反馈照片" />
        <div class="btn-row"><button class="btn btn-ghost" @click="detail=null">关闭</button></div>
      </div>
    </div>
  </div>`,
  setup() {
    const list = ref([]);
    const form = reactive({ repairType: "", description: "", imgUrl: "" });
    const err = ref("");
    const detail = ref(null);
    async function load() { list.value = await http.get("/api/resident/repairs"); }
    async function pick(e) {
      const f = e.target.files[0];
      if (!f) return;
      try { form.imgUrl = await http.upload(f); err.value = ""; }
      catch (ex) { err.value = ex.message; }
    }
    async function add() {
      try {
        await http.post("/api/resident/repairs", { repairType: form.repairType, description: form.description, imgUrl: form.imgUrl });
        form.repairType = ""; form.description = ""; form.imgUrl = "";
        await load();
      } catch (e) { err.value = e.message; }
    }
    async function open(r) {
      if (r.status !== 2) return;
      detail.value = await http.get("/api/resident/repairs/" + r.id);
    }
    async function rate(r, n) {
      try { await http.put("/api/resident/repairs/" + r.id + "/evaluate", { evaluate: String(n) }); await load(); }
      catch (e) { err.value = e.message; }
    }
    onMounted(load);
    return { list, form, err, detail, add, pick, open, rate, statusText, statusClass, repairTypes: REPAIR_TYPES };
  }
};

const Complaints = {
  template: `
  <div class="panel">
    <h3>投诉信息</h3>
    <div class="field"><label>投诉内容</label><textarea rows="3" v-model="content"></textarea></div>
    <button class="btn btn-brand" @click="add">提交投诉</button>
    <div class="err">{{ err }}</div>
    <div class="row-item" v-for="c in list" :key="c.id">
      <div>
        <div>{{ c.content }}</div>
        <div class="hint" v-if="c.reply">物业回复：{{ c.reply }}</div>
      </div>
      <div class="status" :class="statusClass(c.status)">{{ statusText(c.status) }}</div>
    </div>
  </div>`,
  setup() {
    const list = ref([]);
    const content = ref("");
    const err = ref("");
    async function load() { list.value = await http.get("/api/resident/complaints"); }
    async function add() {
      try { await http.post("/api/resident/complaints", { content: content.value }); content.value = ""; await load(); }
      catch (e) { err.value = e.message; }
    }
    onMounted(load);
    return { list, content, err, add, statusText, statusClass };
  }
};

const Community = {
  template: `
  <div class="panel">
    <h3>住户交流</h3>
    <p class="hint">其他住户发布后会自动出现在这里，每条消息都会显示发送时间。</p>
    <div class="field"><textarea rows="3" v-model="content" placeholder="发表言论"></textarea></div>
    <button class="btn btn-brand" @click="add">发布</button>
    <div class="err">{{ err }}</div>
    <div class="post" :class="{'is-new': isFresh(p.createTime)}" v-for="p in list" :key="p.id">
      <div class="meta">{{ p.authorName }} · {{ formatTime(p.createTime) }}<span v-if="isFresh(p.createTime)"> · 刚刚</span></div>
      <div>{{ p.content }}</div>
      <div class="btn-row">
        <button class="btn btn-ghost" @click="like(p)">{{ p.liked ? '已赞' : '点赞' }} {{ p.likeCount || 0 }}</button>
        <button class="btn btn-ghost" @click="toggle(p)">评论</button>
      </div>
      <div v-if="p.showComments">
        <div class="comment" v-for="c in p.comments" :key="c.id">
          <b>{{ c.authorName }}</b>
          <span class="hint"> {{ formatTime(c.createTime) }}</span>
          <div>{{ c.content }}</div>
        </div>
        <div class="toolbar">
          <input v-model="p.draft" placeholder="写下评论" />
          <button class="btn btn-brand" @click="comment(p)">发送</button>
        </div>
      </div>
    </div>
  </div>`,
  setup() {
    const list = ref([]);
    const content = ref("");
    const err = ref("");
    let timer = null;
    let busy = false;
    let tick = 0;
    async function load(withComments) {
      if (busy) return;
      busy = true;
      try {
        const rows = (await http.get("/api/resident/posts")) || [];
        const prev = {};
        list.value.forEach(function (p) { prev[p.id] = p; });
        const next = rows.map(function (p) {
          const old = prev[p.id];
          if (!old) return p;
          p.showComments = old.showComments;
          p.comments = old.comments;
          p.draft = old.draft;
          return p;
        });
        list.value = next;
        if (withComments) {
          await Promise.all(next.filter(function (p) { return p.showComments; }).map(async function (p) {
            p.comments = await http.get("/api/resident/posts/" + p.id + "/comments");
          }));
        }
      } catch (e) {
        if (!list.value.length) err.value = e.message;
      } finally {
        busy = false;
      }
    }
    async function add() {
      try {
        await http.post("/api/resident/posts", { content: content.value });
        content.value = "";
        await load(true);
      } catch (e) { err.value = e.message; }
    }
    async function like(p) {
      p.likeCount = await http.post("/api/resident/posts/" + p.id + "/like");
      p.liked = !p.liked;
    }
    async function toggle(p) {
      p.showComments = !p.showComments;
      if (p.showComments) p.comments = await http.get("/api/resident/posts/" + p.id + "/comments");
    }
    async function comment(p) {
      await http.post("/api/resident/posts/" + p.id + "/comments", { content: p.draft });
      p.draft = "";
      p.comments = await http.get("/api/resident/posts/" + p.id + "/comments");
    }
    onMounted(function () {
      load(true);
      timer = setInterval(function () {
        tick++;
        load(tick % 2 === 0);
      }, 3000);
    });
    onUnmounted(function () {
      if (timer) clearInterval(timer);
    });
    return { list, content, err, add, like, toggle, comment, formatTime, isFresh };
  }
};
