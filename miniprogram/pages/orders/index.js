var api = require("../../utils/api");
var auth = require("../../utils/auth");

Page({
  data: {
    statusOptions: [
      { label: "全部", value: "" },
      { label: "未支付", value: "0" },
      { label: "已支付", value: "1" }
    ],
    statusIndex: 0,
    statusLabel: "全部",
    payStatus: "",
    keyword: "",
    list: [],
    err: ""
  },
  onShow: function () {
    if (!auth.requireLogin()) return;
    this.query();
  },
  onStatus: function (e) {
    var item = this.data.statusOptions[e.detail.value];
    this.setData({
      statusIndex: e.detail.value,
      statusLabel: item.label,
      payStatus: item.value
    });
  },
  onKeyword: function (e) { this.setData({ keyword: e.detail.value }); },
  query: function () {
    var that = this;
    this.setData({ err: "" });
    api.get("/api/resident/bills" + api.qs({
      payStatus: this.data.payStatus,
      keyword: this.data.keyword
    })).then(function (rows) {
      that.setData({ list: rows || [] });
    }).catch(function (e) {
      that.setData({ err: e.message });
    });
  },
  reset: function () {
    this.setData({ payStatus: "", keyword: "", statusIndex: 0, statusLabel: "全部" });
    this.query();
  },
  pay: function (e) {
    var that = this;
    api.put("/api/resident/bills/" + e.currentTarget.dataset.id + "/pay").then(function () {
      that.query();
    }).catch(function (err) {
      that.setData({ err: err.message });
    });
  }
});
