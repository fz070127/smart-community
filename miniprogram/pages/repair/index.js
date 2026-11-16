var api = require("../../utils/api");
var auth = require("../../utils/auth");
var util = require("../../utils/util");

Page({
  data: {
    repairTypes: util.REPAIR_TYPES,
    form: { repairType: "", description: "", imgUrl: "" },
    preview: "",
    list: [],
    err: "",
    saving: false,
    detail: null,
    stars: [1, 2, 3, 4, 5]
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
    return api.get("/api/resident/repairs").then(function (rows) {
      that.setData({
        list: (rows || []).map(function (r) {
          r.timeText = util.formatTime(r.createTime);
          r.statusText = util.statusText(r.status);
          return r;
        })
      });
    }).catch(function (e) {
      that.setData({ err: e.message });
    });
  },
  onType: function (e) {
    var form = this.data.form;
    form.repairType = this.data.repairTypes[e.detail.value];
    this.setData({ form: form });
  },
  onDesc: function (e) {
    var form = this.data.form;
    form.description = e.detail.value;
    this.setData({ form: form });
  },
  pick: function () {
    var that = this;
    function afterPick(filePath) {
      api.upload(filePath).then(function (url) {
        var form = that.data.form;
        form.imgUrl = url;
        that.setData({ form: form, preview: api.mediaUrl(url), err: "" });
      }).catch(function (e) {
        that.setData({ err: e.message });
      });
    }
    if (wx.chooseMedia) {
      wx.chooseMedia({
        count: 1,
        mediaType: ["image"],
        success: function (res) {
          var file = res.tempFiles && res.tempFiles[0];
          if (file) afterPick(file.tempFilePath);
        }
      });
      return;
    }
    wx.chooseImage({
      count: 1,
      success: function (res) {
        if (res.tempFilePaths && res.tempFilePaths[0]) afterPick(res.tempFilePaths[0]);
      }
    });
  },
  add: function () {
    var that = this;
    var form = this.data.form;
    this.setData({ saving: true, err: "" });
    api.post("/api/resident/repairs", {
      repairType: form.repairType,
      description: form.description,
      imgUrl: form.imgUrl
    }).then(function () {
      that.setData({
        saving: false,
        form: { repairType: "", description: "", imgUrl: "" },
        preview: ""
      });
      wx.showToast({ title: "已提交", icon: "success" });
      that.load();
    }).catch(function (e) {
      that.setData({ saving: false, err: e.message });
    });
  },
  open: function (e) {
    var that = this;
    if (Number(e.currentTarget.dataset.status) !== 2) return;
    api.get("/api/resident/repairs/" + e.currentTarget.dataset.id).then(function (row) {
      row.imgUrl = api.mediaUrl(row.imgUrl);
      row.feedbackImg = api.mediaUrl(row.feedbackImg);
      that.setData({ detail: row });
    }).catch(function (err) {
      wx.showToast({ title: err.message, icon: "none" });
    });
  },
  rate: function (e) {
    var that = this;
    api.put("/api/resident/repairs/" + e.currentTarget.dataset.id + "/evaluate", {
      evaluate: String(e.currentTarget.dataset.score)
    }).then(function () {
      that.load();
    }).catch(function (err) {
      that.setData({ err: err.message });
    });
  },
  close: function () { this.setData({ detail: null }); },
  noop: function () {}
});
