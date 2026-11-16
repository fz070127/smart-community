var api = require("../../utils/api");

Page({
  onSubmit: function (e) {
    var form = this.selectComponent("#form");
    var sessionId = wx.getStorageSync("wx:sessionId");
    var body = e.detail;
    var req = sessionId
      ? api.post("/api/mp/wx/register", Object.assign({ sessionId: sessionId }, body))
      : api.post("/api/resident/register", body);
    req.then(function (data) {
      form.done();
      if (sessionId && data && data.token) {
        wx.removeStorageSync("wx:sessionId");
        require("../../utils/auth").afterLogin(data);
        return;
      }
      wx.showToast({ title: "注册成功", icon: "success" });
      setTimeout(function () {
        wx.redirectTo({ url: "/pages/login/index" });
      }, 400);
    }).catch(function (err) {
      form.done(err.message);
    });
  }
});
