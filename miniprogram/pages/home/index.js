var api = require("../../utils/api");
var auth = require("../../utils/auth");
var util = require("../../utils/util");

Page({
  data: {
    siteTitle: "智慧社区",
    hello: "欢迎回家",
    stats: { unpaidBills: 0, pendingRepairs: 0, pendingComplaints: 0 },
    notices: []
  },
  onShow: function () {
    if (!auth.requireLogin()) return;
    this.load();
  },
  onPullDownRefresh: function () {
    this.load().finally(function () { wx.stopPullDownRefresh(); });
  },
  load: function () {
    var that = this;
    return api.get("/api/mp/home").then(function (data) {
      var site = data.site || {};
      var user = data.user || {};
      var notices = (data.notices || []).map(function (n) {
        n.timeText = util.formatTime(n.publishTime);
        return n;
      });
      var name = user.realName || user.username || "住户";
      that.setData({
        siteTitle: site.siteTitle || "智慧社区",
        hello: name + (data.profileCompleted ? "，欢迎回家" : "，请先完善资料"),
        stats: data.stats || { unpaidBills: 0, pendingRepairs: 0, pendingComplaints: 0 },
        notices: notices
      });
      if (!data.profileCompleted && !that._askedComplete) {
        that._askedComplete = true;
        wx.showModal({
          title: "完善资料",
          content: "完善房屋信息后才能报修、缴费和发帖。",
          confirmText: "去完善",
          success: function (res) {
            if (res.confirm) wx.navigateTo({ url: "/pages/complete/index" });
          }
        });
      }
    }).catch(function (e) {
      wx.showToast({ title: e.message, icon: "none" });
    });
  },
  go: function (e) { wx.navigateTo({ url: e.currentTarget.dataset.url }); },
  goTab: function (e) { wx.switchTab({ url: e.currentTarget.dataset.url }); }
});
