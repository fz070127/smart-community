var api=require("../../utils/api");
var util = require("../../utils/util");

Component({
  properties: {
    mode: { type: String, value: "register" },
    submitText: { type: String, value: "提交" }
  },
  data: {
    form: Object.assign({}, util.EMPTY_PROFILE),
    warn: {},
    err: "",
    hint: "",
    sending: false,
    cool: 0,
    sendText: "获取验证码",
    loading: false, catalog:[],houseIndex:0,houseLabel:"请选择房屋"
  },
  lifetimes:{attached:function(){var that=this;api.get("/api/resident/catalog").then(function(rows){rows.forEach(function(h){h.label=h.communityName+" · "+util.houseLabel(h);});that.setData({catalog:[{id:null,label:"请选择房屋"}].concat(rows)});}).catch(function(e){that.setData({err:e.message});});},detached:function(){if(this._coolTimer){clearInterval(this._coolTimer);this._coolTimer=null;}}},
  methods: {
    startCool:function(){var that=this;if(this._coolTimer){clearInterval(this._coolTimer);}this.setData({cool:60,sendText:"60 秒"});this._coolTimer=setInterval(function(){var next=that.data.cool-1;if(next<=0){clearInterval(that._coolTimer);that._coolTimer=null;that.setData({cool:0,sendText:"获取验证码"});}else{that.setData({cool:next,sendText:next+" 秒"});}},1000);},
    sendCode:function(){
      var that=this,form=this.data.form;
      if(this.data.sending||this.data.cool>0)return;
      if(!util.isDigitLen(form.phone,11)){this.setData({err:"请先填写 11 位联系电话",hint:""});return;}
      this.setData({sending:true,err:"",hint:""});
      api.post("/api/resident/sms-code/send",{phone:form.phone,scene:"REGISTER"}).then(function(data){
        that.startCool();
        var patch={hint:data&&data.maskedPhone?("验证码已发送到 "+data.maskedPhone):"验证码已发送"};
        if(data&&data.demoCode){var next=that.data.form;next.code=data.demoCode;patch.form=next;patch.hint="当前为演示发送（未接入短信），验证码已自动填入";}
        that.setData(patch);
      }).catch(function(e){that.setData({err:e.message});}).then(function(){that.setData({sending:false});});
    },
    chooseHouse:function(e){var index=Number(e.detail.value),h=this.data.catalog[index],form=this.data.form;if(h && h.id){Object.assign(form,{houseId:h.id,buildingNo:h.buildingNo,unit:h.unit,roomNum:h.roomNum,area:h.area});this.setData({houseIndex:index,houseLabel:h.label,form:form});}},
    patch: function (key, value, extra) {
      var form = this.data.form;
      form[key] = value;
      this.setData(Object.assign({ form: form }, extra || {}));
    },
    setVal: function (e) {
      this.patch(e.currentTarget.dataset.key, e.detail.value);
    },
    onHan: function (e) {
      var key = e.currentTarget.dataset.key;
      var raw = e.detail.value;
      var next = util.onlyHan(raw);
      var warn = this.data.warn;
      warn[key] = raw !== next;
      this.patch(key, next, { warn: warn });
    },
    onDigit: function (e) {
      var key = e.currentTarget.dataset.key;
      var max = Number(e.currentTarget.dataset.max || 11);
      var raw = e.detail.value;
      var next = key==='idCard'?String(raw||'').replace(/[^0-9Xx]/g,'').toUpperCase().slice(0,21):util.onlyDigits(raw, max);
      var warn = this.data.warn;
      warn[key] = key==='idCard'?/[^0-9Xx]/.test(raw):/\D/.test(raw);
      this.patch(key, next, { warn: warn });
    },
    onDate: function (e) {
      this.patch("checkInTime", e.detail.value);
    },
    validate: function () {
      var form = this.data.form;
      var warn = {
        buildingOwner: !util.isHanName(form.buildingOwner),
        ownerName: !util.isHanName(form.ownerName),
        phone: !util.isDigitLen(form.phone, 11),
        emergencyPhone: !util.isDigitLen(form.emergencyPhone, 11),
        idCard: !util.isIdentityNumber(form.idCard)
      };
      this.setData({ warn: warn, err: "" });
      if (warn.buildingOwner || warn.ownerName) return "请按提示填写姓名";
      if (warn.phone || warn.emergencyPhone) return "请按提示填写电话";
      if (warn.idCard) return "请按提示填写身份证号";
      if (!form.email || form.email.indexOf("@") < 0) return "请输入正确邮箱";
      if (this.data.mode !== "complete") {
        if (!form.username) return "请填写登录账号";
        if (!form.password) return "请填写登录密码";
        if (!util.isDigitLen(form.code, 6)) return "请输入 6 位短信验证码";
      }
      return "";
    },
    body: function () {
      var form = this.data.form;
      return Object.assign({}, form, { area: Number(form.area) });
    },
    submit: function () {
      if (this.data.loading) return;
      var msg = this.validate();
      if (msg) {
        this.setData({ err: msg });
        return;
      }
      this.setData({ loading: true, err: "" });
      this.triggerEvent("submit", this.body());
    },
    done: function (err) {
      this.setData({ loading: false, err: err || "" });
    }
  }
});
