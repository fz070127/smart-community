var SESSION_KEYS = ["token", "roleCode", "username", "realName", "profileCompleted", "canProcessResident", "canEditPage", "communityId", "houseId"];

function sessionPrefix(scope) {
  return (scope || window.APP_SCOPE || "resident") + ":";
}

function clearSessionByScope(scope) {
  var prefix = sessionPrefix(scope);
  SESSION_KEYS.forEach(function (key) { localStorage.removeItem(prefix + key); });
}

function clearAllSessions() {
  ["admin", "property", "resident"].forEach(clearSessionByScope);
}
