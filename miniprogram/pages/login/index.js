var api = require("../../utils/api");
var auth = require("../../utils/auth");

Page({
  data: {
    siteTitle: "欢迎回来",
    siteSubtitle: "简洁、安全、随时可用",
    username: "",
    password: "",
    err: "",
    loading: false,
    wxLoading: false
  },
  onLoad: function () {
    var s = auth.session();
    if (s.token) {
      if (!s.profileCompleted) {
        wx.redirectTo({ url: "/pages/complete/index" });
      } else {
        wx.switchTab({ url: "/pages/home/index" });
      }
      return;
    }
    var that = this;
    api.get("/api/resident/site").then(function (site) {
      that.setData({
        siteTitle: (site && site.siteTitle) || "欢迎回来",
        siteSubtitle: (site && site.siteSubtitle) || "简洁、安全、随时可用"
      });
    }).catch(function () {});
  },
  onUser: function (e) { this.setData({ username: e.detail.value }); },
  onPass: function (e) { this.setData({ password: e.detail.value }); },
  goRegister: function () { wx.navigateTo({ url: "/pages/register/index" }); },
  goForgot: function () { wx.navigateTo({ url: "/pages/forgot/index" }); },
  accountLogin: function () {
    var that = this;
    if (this.data.loading) return;
    if (!this.data.username || !this.data.password) {
      this.setData({ err: "请输入账号和密码" });
      return;
    }
    this.setData({ loading: true, err: "" });
    api.post("/api/resident/login", {
      username: this.data.username,
      password: this.data.password
    }).then(function (data) {
      that.setData({ loading: false });
      auth.afterLogin(data);
    }).catch(function (e) {
      that.setData({ loading: false, err: e.message });
    });
  },
  wxLogin: function () {
    var that = this;
    if (this.data.wxLoading) return;
    this.setData({ wxLoading: true, err: "" });
    wx.login({
      success: function (res) {
        if (!res.code) {
          that.setData({ wxLoading: false, err: "未获取到微信登录码" });
          return;
        }
        api.post("/api/mp/wx/login", { code: res.code }).then(function (data) {
          that.setData({ wxLoading: false });
          if (data && data.needBind) {
            wx.setStorageSync("wx:sessionId", data.sessionId || "");
            wx.navigateTo({ url: "/pages/bind/index" });
            return;
          }
          auth.afterLogin(data);
        }).catch(function (e) {
          that.setData({ wxLoading: false, err: e.message });
        });
      },
      fail: function () {
        that.setData({ wxLoading: false, err: "微信登录失败" });
      }
    });
  }
});
