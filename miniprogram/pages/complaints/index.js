var api = require("../../utils/api");
var auth = require("../../utils/auth");
var util = require("../../utils/util");

Page({
  data: { content: "", list: [], err: "" },
  onShow: function () {
    if (!auth.requireLogin()) return;
    this.load();
  },
  onContent: function (e) { this.setData({ content: e.detail.value }); },
  load: function () {
    var that = this;
    api.get("/api/resident/complaints").then(function (rows) {
      that.setData({
        list: (rows || []).map(function (c) {
          c.statusText = util.statusText(c.status);
          return c;
        })
      });
    }).catch(function (e) {
      that.setData({ err: e.message });
    });
  },
  add: function () {
    var that = this;
    api.post("/api/resident/complaints", { content: this.data.content }).then(function () {
      that.setData({ content: "", err: "" });
      that.load();
    }).catch(function (e) {
      that.setData({ err: e.message });
    });
  }
});
