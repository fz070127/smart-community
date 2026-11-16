var api = require("../../utils/api");
var auth = require("../../utils/auth");

Page({
  onSubmit: function (e) {
    var form = this.selectComponent("#form");
    api.post("/api/resident/complete-profile", e.detail).then(function () {
      return api.get("/api/resident/me");
    }).then(function (me) {
      form.done();
      auth.saveSession(Object.assign({ token: auth.session().token }, me));
      wx.switchTab({ url: "/pages/home/index" });
    }).catch(function (err) {
      form.done(err.message);
    });
  }
});
