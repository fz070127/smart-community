var api = require("../../utils/api");
var auth = require("../../utils/auth");
var util = require("../../utils/util");

Page({
  data: { p: {}, notices: [] },
  onShow: function () {
    if (!auth.requireLogin()) return;
    var that = this;
    api.get("/api/resident/profile").then(function (p) {
      that.setData({ p: p || {} });
    }).catch(function (e) {
      wx.showToast({ title: e.message, icon: "none" });
    });
    api.get("/api/resident/notices").then(function (rows) {
      that.setData({
        notices: (rows || []).map(function (n) {
          n.timeText = util.formatTime(n.publishTime);
          return n;
        })
      });
    }).catch(function () {
      that.setData({ notices: [] });
    });
  }
});
