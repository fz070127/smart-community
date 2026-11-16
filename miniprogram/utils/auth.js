const KEYS = ["token", "roleCode", "username", "realName", "profileCompleted", "communityId", "houseId"];

function saveSession(data) {
  if (!data) return;
  if (data.token) wx.setStorageSync("resident:token", data.token);
  wx.setStorageSync("resident:roleCode", data.roleCode || "RESIDENT");
  wx.setStorageSync("resident:username", data.username || "");
  wx.setStorageSync("resident:realName", data.realName || "");
  wx.setStorageSync("resident:profileCompleted", data.profileCompleted ? "1" : "0");
}

function session() {
  return {
    token: wx.getStorageSync("resident:token") || "",
    roleCode: wx.getStorageSync("resident:roleCode") || "",
    username: wx.getStorageSync("resident:username") || "",
    realName: wx.getStorageSync("resident:realName") || "",
    profileCompleted: wx.getStorageSync("resident:profileCompleted") === "1"
  };
}

function clearSession() {
  KEYS.forEach(function (key) {
    wx.removeStorageSync("resident:" + key);
  });
  wx.removeStorageSync("wx:sessionId");
}

function afterLogin(data) {
  saveSession(data);
  if (!data.profileCompleted) {
    wx.redirectTo({ url: "/pages/services/index" });
    return;
  }
  wx.switchTab({ url: "/pages/home/index" });
}

function requireLogin() {
  if (session().token) return true;
  wx.reLaunch({ url: "/pages/login/index" });
  return false;
}

module.exports = {
  saveSession,
  session,
  clearSession,
  afterLogin,
  requireLogin
};
