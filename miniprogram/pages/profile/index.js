var api = require("../../utils/api");
var auth = require("../../utils/auth");
var util = require("../../utils/util");

Page({
  data: {
    form: {},
    locked: true,
    warn: {},
    err: ""
  },
  onShow: function () {
    if (!auth.requireLogin()) return;
    var that = this;
    api.get("/api/resident/profile").then(function (p) {
      that.setData({
        form: p || {},
        locked: !!(p && p.locked)
      });
    }).catch(function (e) {
      that.setData({ err: e.message });
    });
  },
  patch: function (key, value, extra) {
    var form = this.data.form;
    form[key] = value;
    this.setData(Object.assign({ form: form }, extra || {}));
  },
  setVal: function (e) { this.patch(e.currentTarget.dataset.key, e.detail.value); },
  onHan: function (e) {
    var raw = e.detail.value;
    var next = util.onlyHan(raw);
    var warn = this.data.warn;
    warn.ownerName = raw !== next;
    this.patch("ownerName", next, { warn: warn });
  },
  onDigit: function (e) {
    var key = e.currentTarget.dataset.key;
    var max = Number(e.currentTarget.dataset.max || 11);
    var raw = e.detail.value;
    var next = key==='idCard'?String(raw||'').replace(/[^0-9Xx]/g,'').toUpperCase().slice(0,21):util.onlyDigits(raw, max);
    var warn = this.data.warn;
    warn[key] = key==='idCard'?/[^0-9Xx]/.test(raw):/\D/.test(raw);
    this.patch(key, next, { warn: warn });
  },
  onDate: function (e) { this.patch("checkInTime", e.detail.value); },
  save: function () {
    var that = this;
    var form = this.data.form;
    var warn = {
      ownerName: !util.isHanName(form.ownerName),
      phone: !util.isDigitLen(form.phone, 11),
      idCard: !util.isIdentityNumber(form.idCard)
    };
    this.setData({ warn: warn, err: "" });
    if (warn.ownerName) { this.setData({ err: "请按提示填写姓名" }); return; }
    if (warn.phone) { this.setData({ err: "请按提示填写电话" }); return; }
    if (warn.idCard) { this.setData({ err: "请按提示填写身份证号" }); return; }
    api.put("/api/resident/profile", Object.assign({}, form, { area: Number(form.area) })).then(function () {
      return api.get("/api/resident/profile");
    }).then(function (p) {
      that.setData({ form: p || {}, locked: !!(p && p.locked), err: "" });
      wx.showToast({ title: "已保存", icon: "success" });
    }).catch(function (e) {
      that.setData({ err: e.message });
    });
  }
});
