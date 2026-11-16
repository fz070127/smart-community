var api = require("../../utils/api");
var util = require("../../utils/util");

Page({
  data: {
    phone: "", code: "", password: "", confirm: "",
    warnPhone: false, err: "", hint: "",
    loading: false, sending: false, cool: 0, sendText: "获取验证码"
  },
  timer: null,
  onUnload: function () { if (this.timer) clearInterval(this.timer); },
  onPhone: function (e) {
    var next = util.onlyDigits(e.detail.value, 11);
    this.setData({
      phone: next,
      warnPhone: e.detail.value !== next || (next && next.length !== 11)
    });
  },
  onCode: function (e) { this.setData({ code: util.onlyDigits(e.detail.value, 6) }); },
  onPass: function (e) { this.setData({ password: e.detail.value }); },
  onConfirm: function (e) { this.setData({ confirm: e.detail.value }); },
  send: function () {
    var that = this;
    if (!util.isDigitLen(this.data.phone, 11)) {
      this.setData({ warnPhone: true, err: "请输入 11 位联系电话" });
      return;
    }
    this.setData({ sending: true, err: "", hint: "" });
    api.post("/api/resident/forgot/send", { phone: this.data.phone }).then(function (data) {
      that.setData({ sending: false, cool: 60, sendText: "60 秒" });
      if (that.timer) clearInterval(that.timer);
      that.timer = setInterval(function () {
        var n = that.data.cool - 1;
        if (n <= 0) {
          clearInterval(that.timer);
          that.timer = null;
          that.setData({ cool: 0, sendText: "获取验证码" });
        } else {
          that.setData({ cool: n, sendText: n + " 秒" });
        }
      }, 1000);
      var phone = (data && data.maskedPhone) || "该手机";
      if (data && data.demoCode) {
        that.setData({
          code: data.demoCode,
          hint: "验证码已发送至 " + phone + "。当前为演示发送，验证码已自动填入。"
        });
      } else {
        that.setData({ hint: "验证码已发送至 " + phone + "，5 分钟内有效。" });
      }
    }).catch(function (e) {
      that.setData({ sending: false, err: e.message });
    });
  },
  reset: function () {
    var that = this;
    if (!util.isDigitLen(this.data.phone, 11)) {
      this.setData({ err: "请输入 11 位联系电话" });
      return;
    }
    if (!util.isDigitLen(this.data.code, 6)) {
      this.setData({ err: "请输入 6 位验证码" });
      return;
    }
    if (!this.data.password || this.data.password.length < 6 || this.data.password.length > 32) {
      this.setData({ err: "新密码需为 6 至 32 位" });
      return;
    }
    if (this.data.password !== this.data.confirm) {
      this.setData({ err: "两次输入的新密码不一致" });
      return;
    }
    this.setData({ loading: true, err: "" });
    api.post("/api/resident/forgot/reset", {
      phone: this.data.phone,
      code: this.data.code,
      password: this.data.password
    }).then(function () {
      that.setData({ loading: false, hint: "密码已重置，请使用新密码登录" });
      setTimeout(function () {
        wx.redirectTo({ url: "/pages/login/index" });
      }, 600);
    }).catch(function (e) {
      that.setData({ loading: false, err: e.message });
    });
  }
});
