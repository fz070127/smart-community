function onlyHan(value) {
  return String(value || "").replace(/[^\u4e00-\u9fa5]/g, "").slice(0, 20);
}

function onlyDigits(value, max) {
  return String(value || "").replace(/\D/g, "").slice(0, max || 32);
}

function isHanName(value) {
  return /^[\u4e00-\u9fa5]{2,20}$/.test(value || "");
}

function isDigitLen(value, len) {
  return new RegExp("^\\d{" + len + "}$").test(value || "");
}

function parseTime(value) {
  if (!value) return null;
  if (Array.isArray(value)) {
    return new Date(value[0], (value[1] || 1) - 1, value[2] || 1, value[3] || 0, value[4] || 0, value[5] || 0);
  }
  var date = new Date(typeof value === "string" ? value.replace(" ", "T") : value);
  return isNaN(date.getTime()) ? null : date;
}

function pad(n) {
  return String(n).padStart(2, "0");
}

function formatTime(value) {
  var date = parseTime(value);
  if (!date) return "";
  return date.getFullYear() + "-" + pad(date.getMonth() + 1) + "-" + pad(date.getDate())
    + " " + pad(date.getHours()) + ":" + pad(date.getMinutes());
}

function formatDate(value) {
  var date = parseTime(value);
  if (!date) return "";
  return date.getFullYear() + "-" + pad(date.getMonth() + 1) + "-" + pad(date.getDate());
}

function isFresh(value) {
  var date = parseTime(value);
  return !!(date && Date.now() - date.getTime() < 120000);
}

function statusText(s) {
  if (s === 1) return "已受理";
  if (s === 2) return "待居民确认";
  if (s === 3) return "已完成";
  return "未受理";
}

function payText(s) {
  return s === 1 ? "已支付" : "未支付";
}

function houseLabel(row) {
  if (!row) return "";
  return [row.buildingNo, row.unit, row.roomNum].filter(Boolean).join("-");
}

var REPAIR_TYPES = ["水电维修", "电梯维修", "门禁安防", "门窗锁具", "公共设施", "房屋墙体", "网络通讯", "其他维修"];

var EMPTY_PROFILE = {
  username: "",
  password: "",
  code: "",
  buildingOwner: "",
  buildingNo: "",
  unit: "",
  roomNum: "",
  phone: "",
  emergencyPhone: "",
  email: "",
  checkInTime: "",
  area: "",
  ownerName: "",
  idCard: ""
};

function isIdentityNumber(value){return /^(?:\d{17}[\dXx]|\d{21})$/.test(value||'');}

module.exports = {
  isIdentityNumber,
  onlyHan,
  onlyDigits,
  isHanName,
  isDigitLen,
  formatTime,
  formatDate,
  isFresh,
  statusText,
  payText,
  houseLabel,
  REPAIR_TYPES,
  EMPTY_PROFILE
};
