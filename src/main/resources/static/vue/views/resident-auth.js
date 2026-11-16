function profileFormView(title, submitText) {
  return {
    props: ["mode"],
    template: `
    <div class="page-auth">
      <div class="auth-card wide">
        <form class="auth-form" @submit.prevent="submit">
          <h2>${title}</h2>
          <p class="hint">请选择已建档房屋并填写资料，提交后由物业审核，审核通过后可以使用房屋服务。</p>
          <div class="grid-2">
            <div class="field"><label>登录账号</label><input v-model="form.username" :readonly="mode==='complete'" autocomplete="username" placeholder="设置登录账号" /></div>
            <div class="field" v-if="mode!=='complete'"><label>登录密码</label><input type="password" v-model="form.password" autocomplete="new-password" placeholder="设置登录密码" /></div>
          </div>
          <h3>我的房间</h3>
          <label class="field">申请房屋<select v-model.number="form.houseId" required @change="pickHouse"><option :value="null">请选择</option><option v-for="h in catalog" :value="h.id">{{h.communityName}} · {{h.buildingNo}}-{{h.unit}}-{{h.roomNum}}</option></select></label>
          <div class="grid-2">
            <div class="field" :class="{'is-warn': warn.buildingOwner}">
              <label>住户姓名</label>
              <input :value="form.buildingOwner" maxlength="20" placeholder="请输入住户姓名" @input="typeHan('buildingOwner', $event)" @blur="checkHan('buildingOwner')" />
              <div class="field-pop-msg">仅可输入汉字，需 2～20 个字</div>
            </div>
            <div class="field"><label>单元楼号</label><input v-model="form.buildingNo" /></div>
            <div class="field"><label>单元</label><input v-model="form.unit" /></div>
            <div class="field"><label>门牌号</label><input v-model="form.roomNum" /></div>
            <div class="field" :class="{'is-warn': warn.phone}">
              <label>联系电话</label>
              <input :value="form.phone" maxlength="11" inputmode="numeric" placeholder="请输入联系电话" @input="typeDigit('phone', 11, $event)" @blur="checkDigit('phone', 11)" />
              <div class="field-pop-msg">仅可输入数字，必须是 11 位</div>
            </div>
            <div class="field" v-if="mode !== 'complete'">
              <label>短信验证码</label>
              <div class="code-row">
                <input :value="form.code" maxlength="6" inputmode="numeric" placeholder="6 位验证码" @input="typeDigit('code', 6, $event)" />
                <button type="button" class="btn btn-ghost" :disabled="sending || cool > 0" @click="sendCode">{{ sendText }}</button>
              </div>
              <div class="field-pop-msg">注册需要手机短信验证码，请先点击右侧按钮获取</div>
            </div>
            <div class="field" :class="{'is-warn': warn.emergencyPhone}">
              <label>紧急联系电话</label>
              <input :value="form.emergencyPhone" maxlength="11" inputmode="numeric" placeholder="请输入紧急联系电话" @input="typeDigit('emergencyPhone', 11, $event)" @blur="checkDigit('emergencyPhone', 11)" />
              <div class="field-pop-msg">仅可输入数字，必须是 11 位</div>
            </div>
            <div class="field"><label>邮箱</label><input v-model="form.email" /></div>
          </div>
          <h3>个人信息</h3>
          <div class="grid-2">
            <div class="field"><label>入住时间</label><input type="date" v-model="form.checkInTime" /></div>
            <div class="field"><label>房间面积</label><input v-model="form.area" /></div>
            <div class="field" :class="{'is-warn': warn.ownerName}">
              <label>房主姓名</label>
              <input :value="form.ownerName" maxlength="20" placeholder="请输入房主姓名" @input="typeHan('ownerName', $event)" @blur="checkHan('ownerName')" />
              <div class="field-pop-msg">仅可输入汉字，需 2～20 个字</div>
            </div>
            <div class="field" :class="{'is-warn': warn.idCard}">
              <label>房主身份证号</label>
              <input :value="form.idCard" maxlength="21" inputmode="numeric" placeholder="请输入身份证号" @input="typeDigit('idCard', 21, $event)" @blur="checkDigit('idCard', 21)" />
              <div class="field-pop-msg">仅可输入数字，需18位，末位可X</div>
            </div>
          </div>
          <div class="err">{{ err }}</div>
          <div class="btn-row">
            <button type="submit" class="btn btn-brand">${submitText}</button>
            <button type="button" class="btn btn-ghost" @click="$router.push('/login')">返回登录</button>
          </div>
        </form>
      </div>
    </div>`,
    setup(props) {
      const form = reactive(Object.assign({ username: "", password: "", code: "" }, profileFields));
      const catalog=ref([]);
      onMounted(async()=>{try{catalog.value=await http.get("/api/resident/catalog");}catch(e){err.value=e.message;}});
      function pickHouse(){const h=catalog.value.find(h=>h.id===form.houseId);if(h)Object.assign(form,{buildingNo:h.buildingNo,unit:h.unit,roomNum:h.roomNum,area:h.area});}
      const err = ref("");
      const warn = reactive({});
      function typeHan(key, e) { bindHan(form, warn, key, e.target.value); }
      function typeDigit(key, max, e) { bindDigit(form, warn, key, max, e.target.value); }
      function checkHan(key) { markHan(form, warn, key); }
      function checkDigit(key, max) { markDigit(form, warn, key, max); }
      const sending = ref(false);
      const cool = ref(0);
      let codeTimer = null;
      const sendText = computed(() => sending.value ? "发送中…" : (cool.value > 0 ? cool.value + " 秒" : "获取验证码"));
      async function sendCode() {
        err.value = "";
        if (!isDigitLen(form.phone, 11)) {
          warn.phone = true;
          err.value = "请先填写 11 位联系电话";
          return;
        }
        sending.value = true;
        try {
          const data = await http.post("/api/resident/sms-code/send", { phone: form.phone, scene: "REGISTER" });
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
      async function submit() {
        err.value = "";
        checkHan("buildingOwner");
        checkHan("ownerName");
        checkDigit("phone", 11);
        checkDigit("emergencyPhone", 11);
        checkDigit("idCard", 21);
        try {
          if (warn.buildingOwner || warn.ownerName) throw new Error("请按输入框下方提示填写姓名");
          if (warn.phone || warn.emergencyPhone) throw new Error("请按输入框下方提示填写电话");
          if (warn.idCard) throw new Error("请按输入框下方提示填写身份证号");
          if (!form.email || !form.email.includes("@")) throw new Error("请输入正确邮箱");
          if (props.mode !== "complete" && !isDigitLen(form.code, 6)) throw new Error("请输入 6 位短信验证码");
          const body = Object.assign({}, form, { area: Number(form.area) });
          if (props.mode === "complete") {
            await http.post("/api/resident/complete-profile", body);
            const me = await http.get("/api/resident/me");
            saveSession(Object.assign({ token: session().token }, me));
            router.push("/services");
          } else {
            await http.post("/api/resident/register", body);
            router.push("/login");
          }
        } catch (e) { err.value = e.message; }
      }
      return { form, catalog, pickHouse, err, warn, submit, sending, cool, sendText, sendCode, mode: props.mode, typeHan, typeDigit, checkHan, checkDigit };
    }
  };
}

const Register = profileFormView("住户注册", "提交并注册");
const Complete = profileFormView("完善资料", "保存并进入系统");

const ForgotPassword = {
  template: `
  <div class="page-auth">
    <div class="auth-card scope-resident">
      <div class="auth-side">
        <div class="brand-mark">户</div>
        <p class="brand-kicker">住户服务</p>
        <h1>找回密码</h1>
        <p class="brand-lead">验证码将发送到注册时填写的联系电话。</p>
      </div>
      <form class="auth-form" @submit.prevent="reset">
        <h2>手机号找回</h2>
        <p class="form-lead">输入联系电话获取验证码，再设置新密码。</p>
        <div class="field" :class="{'is-warn': warn.phone}">
          <label>联系电话</label>
          <input :value="form.phone" maxlength="11" inputmode="numeric" placeholder="注册时填写的 11 位手机号" @input="onPhone" />
          <div class="field-pop-msg">仅可输入数字，必须是 11 位</div>
        </div>
        <div class="field">
          <label>验证码</label>
          <div class="code-row">
            <input :value="form.code" maxlength="6" inputmode="numeric" placeholder="6 位验证码" @input="onCode" />
            <button type="button" class="btn btn-ghost" :disabled="sending || cool > 0" @click="send">{{ sendText }}</button>
          </div>
        </div>
        <div class="field">
          <label>新密码</label>
          <input type="password" v-model="form.password" maxlength="32" autocomplete="new-password" placeholder="6～32 位新密码" />
        </div>
        <div class="field">
          <label>确认新密码</label>
          <input type="password" v-model="form.confirm" maxlength="32" autocomplete="new-password" placeholder="再次输入新密码" />
        </div>
        <div class="hint" v-if="hint">{{ hint }}</div>
        <div class="err">{{ err }}</div>
        <button type="submit" class="btn btn-brand btn-block" :disabled="loading">{{ loading ? '提交中…' : '重置密码' }}</button>
        <p class="auth-foot"><span class="link" @click="$router.push('/login')">返回登录</span></p>
      </form>
    </div>
  </div>`,
  setup() {
    const form = reactive({ phone: "", code: "", password: "", confirm: "" });
    const warn = reactive({});
    const err = ref("");
    const hint = ref("");
    const loading = ref(false);
    const sending = ref(false);
    const cool = ref(0);
    let timer = null;
    function onPhone(e) {
      form.phone = onlyDigits(e.target.value, 11);
      warn.phone = e.target.value !== form.phone || (form.phone && form.phone.length !== 11);
    }
    function onCode(e) { form.code = onlyDigits(e.target.value, 6); }
    function tick() {
      cool.value -= 1;
      if (cool.value <= 0 && timer) {
        clearInterval(timer);
        timer = null;
      }
    }
    const sendText = computed(() => {
      if (sending.value) return "发送中…";
      if (cool.value > 0) return cool.value + " 秒";
      return "获取验证码";
    });
    async function send() {
      err.value = "";
      hint.value = "";
      if (!isDigitLen(form.phone, 11)) {
        warn.phone = true;
        err.value = "请输入 11 位联系电话";
        return;
      }
      sending.value = true;
      try {
        const data = await http.post("/api/resident/forgot/send", { phone: form.phone });
        cool.value = 60;
        if (timer) clearInterval(timer);
        timer = setInterval(tick, 1000);
        if (data && data.demoCode) {
          form.code = data.demoCode;
          hint.value = "验证码已发送至 " + (data.maskedPhone || "该手机") + "。当前为演示发送，验证码已自动填入。";
        } else {
          hint.value = "验证码已发送至 " + (data && data.maskedPhone ? data.maskedPhone : "该手机") + "，5 分钟内有效。";
        }
      } catch (e) { err.value = e.message; }
      finally { sending.value = false; }
    }
    async function reset() {
      err.value = "";
      if (!isDigitLen(form.phone, 11)) {
        err.value = "请输入 11 位联系电话";
        return;
      }
      if (!isDigitLen(form.code, 6)) {
        err.value = "请输入 6 位验证码";
        return;
      }
      if (!form.password || form.password.length < 6 || form.password.length > 32) {
        err.value = "新密码需为 6 至 32 位";
        return;
      }
      if (form.password !== form.confirm) {
        err.value = "两次输入的新密码不一致";
        return;
      }
      loading.value = true;
      try {
        await http.post("/api/resident/forgot/reset", {
          phone: form.phone, code: form.code, password: form.password
        });
        hint.value = "密码已重置，请使用新密码登录";
        setTimeout(function () { router.push("/login"); }, 800);
      } catch (e) { err.value = e.message; }
      finally { loading.value = false; }
    }
    onUnmounted(function () { if (timer) clearInterval(timer); });
    return { form, warn, err, hint, loading, sending, cool, sendText, onPhone, onCode, send, reset };
  }
};
