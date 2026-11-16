var api = require("../../utils/api");
var auth = require("../../utils/auth");
var util = require("../../utils/util");

function decorate(rows, prev) {
  var map = {};
  (prev || []).forEach(function (p) { map[p.id] = p; });
  return (rows || []).map(function (p) {
    var old = map[p.id] || {};
    p.timeText = util.formatTime(p.createTime);
    p.fresh = util.isFresh(p.createTime);
    p.showComments = !!old.showComments;
    p.comments = old.comments || [];
    p.draft = old.draft || "";
    return p;
  });
}

Page({
  data: { content: "", list: [], err: "" },
  timer: null,
  onShow: function () {
    if (!auth.requireLogin()) return;
    this.load(true);
    var that = this;
    if (this.timer) clearInterval(this.timer);
    this.timer = setInterval(function () { that.load(false); }, 8000);
  },
  onHide: function () { if (this.timer) clearInterval(this.timer); },
  onUnload: function () { if (this.timer) clearInterval(this.timer); },
  onPullDownRefresh: function () {
    this.load(true).finally(function () { wx.stopPullDownRefresh(); });
  },
  onContent: function (e) { this.setData({ content: e.detail.value }); },
  load: function (withComments) {
    var that = this;
    return api.get("/api/resident/posts").then(function (rows) {
      var next = decorate(rows, that.data.list);
      that.setData({ list: next, err: "" });
      if (!withComments) return;
      next.filter(function (p) { return p.showComments; }).forEach(function (p) {
        that.fetchComments(p.id);
      });
    }).catch(function (e) {
      if (!that.data.list.length) that.setData({ err: e.message });
    });
  },
  find: function (id) {
    return this.data.list.find(function (p) { return String(p.id) === String(id); });
  },
  fetchComments: function (id) {
    var that = this;
    api.get("/api/resident/posts/" + id + "/comments").then(function (rows) {
      var list = that.data.list.map(function (p) {
        if (String(p.id) === String(id)) {
          p.comments = (rows || []).map(function (c) {
            c.timeText = util.formatTime(c.createTime);
            return c;
          });
        }
        return p;
      });
      that.setData({ list: list });
    });
  },
  add: function () {
    var that = this;
    api.post("/api/resident/posts", { content: this.data.content }).then(function () {
      that.setData({ content: "" });
      that.load(true);
    }).catch(function (e) { that.setData({ err: e.message }); });
  },
  like: function (e) {
    var that = this;
    var id = e.currentTarget.dataset.id;
    api.post("/api/resident/posts/" + id + "/like").then(function (count) {
      var list = that.data.list.map(function (p) {
        if (String(p.id) === String(id)) {
          p.likeCount = count;
          p.liked = !p.liked;
        }
        return p;
      });
      that.setData({ list: list });
    });
  },
  toggle: function (e) {
    var id = e.currentTarget.dataset.id;
    var list = this.data.list.map(function (p) {
      if (String(p.id) === String(id)) p.showComments = !p.showComments;
      return p;
    });
    this.setData({ list: list });
    var row = this.find(id);
    if (row && row.showComments) this.fetchComments(id);
  },
  onDraft: function (e) {
    var id = e.currentTarget.dataset.id;
    var list = this.data.list.map(function (p) {
      if (String(p.id) === String(id)) p.draft = e.detail.value;
      return p;
    });
    this.setData({ list: list });
  },
  comment: function (e) {
    var that = this;
    var id = e.currentTarget.dataset.id;
    var row = this.find(id);
    if (!row || !row.draft) return;
    api.post("/api/resident/posts/" + id + "/comments", { content: row.draft }).then(function () {
      var list = that.data.list.map(function (p) {
        if (String(p.id) === String(id)) p.draft = "";
        return p;
      });
      that.setData({ list: list });
      that.fetchComments(id);
    }).catch(function (err) {
      that.setData({ err: err.message });
    });
  }
});
