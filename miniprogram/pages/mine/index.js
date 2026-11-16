var auth = require("../../utils/auth");
var api = require("../../utils/api");

Page({
  data: { name: "住户", username: "" },
  onShow: function () {
    if (!auth.requireLogin()) return;
    var s = auth.session();
    this.setData({
      name: s.realName || s.username || "住户",
      username: s.username || ""
    });
    var that = this;
    api.get("/api/resident/me").then(function (me) {
      auth.saveSession(Object.assign({ token: s.token }, me));
      that.setData({
        name: me.realName || me.username || "住户",
        username: me.username || ""
      });
    }).catch(function () {});
  },
  go: function (e) { wx.navigateTo({ url: e.currentTarget.dataset.url }); },
  logout: function () {
    auth.clearSession();
    wx.reLaunch({ url: "/pages/login/index" });
  }
});
