async function request(path, options = {}) {
  const headers = Object.assign({ "Content-Type": "application/json" }, options.headers || {});
  const token = localStorage.getItem((window.APP_SCOPE || "resident") + ":token");
  if (token) {
    headers.Authorization = "Bearer " + token;
    const prefix=(window.APP_SCOPE || "resident")+":";
    const community=localStorage.getItem(prefix+"communityId"),house=localStorage.getItem(prefix+"houseId");
    if(community) headers["X-Community-Id"]=community;
    if(house) headers["X-House-Id"]=house;
  }
  const init = Object.assign({}, options, { headers });
  if (init.body && typeof init.body !== "string" && !(init.body instanceof FormData)) {
    init.body = JSON.stringify(init.body);
  }
  if (init.body instanceof FormData) {
    delete headers["Content-Type"];
  }
  const res = await fetch(path, init);
  const json = await res.json().catch(() => ({ code: 500, msg: "服务无响应" }));
  if (json.code === 401) {
    clearSessionByScope();
    if (!location.hash.includes("login")) location.hash = "#/login";
    throw new Error(json.msg || "请先登录");
  }
  if (json.code === 429) {
    throw new Error(json.msg || "请求过于频繁，请稍后再试");
  }
  if (json.code !== 200) {
    throw new Error(json.msg || "请求失败");
  }
  return json.data;
}

const http = {
  get: (url) => request(url),
  post: (url, body) => request(url, { method: "POST", body }),
  put: (url, body) => request(url, { method: "PUT", body }),
  del: (url) => request(url, { method: "DELETE" }),
  upload: async (file) => {
    const fd = new FormData();
    fd.append("file", file);
    return request("/api/upload", { method: "POST", body: fd });
  }
};
