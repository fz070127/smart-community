var api = require("../../utils/api");
var auth = require("../../utils/auth");

Page({
  data: { username: "", password: "", err: "", loading: false },
  onUser: function (e) { this.setData({ username: e.detail.value }); },
  onPass: function (e) { this.setData({ password: e.detail.value }); },
  bindAccount: function () {
    var that = this;
    var sessionId = wx.getStorageSync("wx:sessionId");
    if (!sessionId) {
      this.setData({ err: "微信会话已过期，请返回重新登录" });
      return;
    }
    if (!this.data.username || !this.data.password) {
      this.setData({ err: "请输入住户账号和密码" });
      return;
    }
    this.setData({ loading: true, err: "" });
    api.post("/api/mp/wx/bind", {
      sessionId: sessionId,
      username: this.data.username,
      password: this.data.password
    }).then(function (data) {
      that.setData({ loading: false });
      wx.removeStorageSync("wx:sessionId");
      auth.afterLogin(data);
    }).catch(function (e) {
      that.setData({ loading: false, err: e.message });
    });
  },
  goRegister: function () {
    wx.navigateTo({ url: "/pages/register/index" });
  }
});
