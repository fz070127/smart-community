App({
  onLaunch: function () {
    var token = wx.getStorageSync("resident:token");
    this.globalData.token = token || "";
  },
  globalData: {
    token: ""
  }
});
