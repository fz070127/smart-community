var config = require("./config");
var auth = require("./auth");

function request(path, options) {
  options = options || {};
  return new Promise(function (resolve, reject) {
    var header = Object.assign({ "Content-Type": "application/json" }, options.header || {});
    var token = wx.getStorageSync("resident:token");
    if (token) { header.Authorization = "Bearer " + token;var c=wx.getStorageSync("resident:communityId"),h=wx.getStorageSync("resident:houseId");if(c)header["X-Community-Id"]=String(c);if(h)header["X-House-Id"]=String(h); }
    wx.request({
      url: config.baseUrl + path,
      method: options.method || "GET",
      data: options.data,
      header: header,
      success: function (res) {
        var json = res.data || {};
        if (json.code === 401) {
          auth.clearSession();
          if (getCurrentPages().some(function (p) { return p.route === "pages/login/index"; })) {
            reject(new Error(json.msg || "请先登录"));
            return;
          }
          wx.reLaunch({ url: "/pages/login/index" });
          reject(new Error(json.msg || "请先登录"));
          return;
        }
        if (json.code === 429) {
          reject(new Error(json.msg || "请求过于频繁，请稍后再试"));
          return;
        }
        if (json.code !== 200) {
          reject(new Error(json.msg || "请求失败"));
          return;
        }
        resolve(json.data);
      },
      fail: function (err) {
        var detail = (err && err.errMsg) ? err.errMsg : "";
        reject(new Error("连不上后端 " + config.baseUrl + (detail ? "（" + detail + "）" : "")));
      }
    });
  });
}

function qs(params) {
  var q = [];
  Object.keys(params || {}).forEach(function (key) {
    var value = params[key];
    if (value !== "" && value != null) {
      q.push(encodeURIComponent(key) + "=" + encodeURIComponent(value));
    }
  });
  return q.length ? "?" + q.join("&") : "";
}

function mediaUrl(path) {
  if (!path) return "";
  if (/^https?:\/\//.test(path)) return path;
  return config.baseUrl + path;
}

function upload(filePath) {
  return new Promise(function (resolve, reject) {
    var token = wx.getStorageSync("resident:token");
    wx.uploadFile({
      url: config.baseUrl + "/api/upload",
      filePath: filePath,
      name: "file",
      header: token ? { Authorization: "Bearer " + token } : {},
      success: function (res) {
        var json = {};
        try { json = JSON.parse(res.data); } catch (e) { reject(new Error("上传响应无效")); return; }
        if (json.code !== 200) {
          reject(new Error(json.msg || "上传失败"));
          return;
        }
        resolve(json.data);
      },
      fail: function () { reject(new Error("上传失败")); }
    });
  });
}

module.exports = {
  get: function (path) { return request(path); },
  post: function (path, data) { return request(path, { method: "POST", data: data }); },
  put: function (path, data) { return request(path, { method: "PUT", data: data }); },
  del: function(path) { return request(path,{method:"DELETE"}); },
  qs: qs,
  mediaUrl: mediaUrl,
  upload: upload,
  baseUrl: config.baseUrl
};
