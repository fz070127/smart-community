package com.community.service;

import com.community.common.Constants;
import com.community.common.LoginUser;
import com.community.common.UserContext;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AppSchemaService {

    @Resource
    private PageConfigService pageConfigService;

    public Map<String, Object> publicSite(String roleCode) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.putAll(pageConfigService.site());
        data.put("roleCode", roleCode);
        data.put("home", homeOf(roleCode));
        data.put("dicts", dicts());
        data.put("authApis", authApis(roleCode));
        return data;
    }

    public Map<String, Object> schema(String roleCode) {
        Map<String, Object> data = publicSite(roleCode);
        data.put("menus", menus(roleCode));
        data.put("pages", pages(roleCode));
        data.put("uploadApi", "/api/upload");
        return data;
    }

    public Map<String, Object> frontMeta() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("successCode", 200);
        data.put("tokenHeader", Constants.TOKEN_HEADER);
        data.put("tokenPrefix", Constants.TOKEN_PREFIX);
        data.put("swagger", "/swagger-ui.html");
        data.put("apiDocs", "/v3/api-docs");
        data.put("health", "/api/health");
        data.put("uploadApi", "/api/upload");
        data.put("mpSchema", "/api/mp/schema");
        data.put("mpHome", "/api/mp/home");
        data.put("dicts", dicts());
        Map<String, Object> scopes = new LinkedHashMap<>();
        scopes.put("admin", scope("admin", "超级管理", "/admin/"));
        scopes.put("property", scope("property", "物业管理", "/property/"));
        scopes.put("resident", scope("resident", "住户服务", "/resident/"));
        scopes.put("mp", mpScope());
        data.put("scopes", scopes);
        return data;
    }

    public Map<String, Object> mpSchema() {
        Map<String, Object> data = publicSite("resident");
        data.put("tabs", mpTabs());
        data.put("menus", residentMenus());
        data.put("pages", pages("resident"));
        data.put("apis", mpApis());
        data.put("uploadApi", "/api/upload");
        return data;
    }

    public List<Map<String, Object>> residentMenus() {
        return menus("resident");
    }

    public List<Map<String, Object>> mpTabs() {
        return List.of(
                tab("home", "首页", "/pages/home/index", "GET /api/mp/home"),
                tab("repair", "报修", "/pages/repair/index", "GET /api/resident/repairs"),
                tab("community", "邻里", "/pages/community/index", "GET /api/resident/posts"),
                tab("mine", "我的", "/pages/mine/index", "GET /api/resident/me")
        );
    }

    public Map<String, Object> dicts() {
        Map<String, Object> dicts = new LinkedHashMap<>();
        dicts.put("repairTypes", List.copyOf(Constants.REPAIR_TYPES));
        dicts.put("statusLabels", labels(0, "未受理", 1, "已受理", 2, "待居民确认", 3, "已完成"));
        dicts.put("payStatusLabels", labels(0, "未支付", 1, "已支付"));
        dicts.put("accountStatusLabels", labels(0, "禁用", 1, "正常"));
        return dicts;
    }

    private Map<String, Object> scope(String code, String name, String entry) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", name);
        row.put("entry", entry);
        row.put("basePath", "/api/" + code);
        row.put("home", homeOf(code));
        row.put("siteApi", "/api/" + code + "/site");
        row.put("schemaApi", "/api/" + code + "/schema");
        row.put("loginApi", "/api/" + code + "/login");
        row.put("apis", apis(code));
        row.put("menus", menus(code));
        return row;
    }

    private String homeOf(String roleCode) {
        if (Constants.ROLE_SUPER_ADMIN_CODE.equals(roleCode) || "admin".equals(roleCode)) {
            return "/grants";
        }
        if (Constants.ROLE_PROPERTY_CODE.equals(roleCode) || "property".equals(roleCode)) {
            return "/dashboard";
        }
        return "/room";
    }

    private List<Map<String, Object>> authApis(String roleCode) {
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(api("POST", "/api/" + roleCode + "/login", false, "登录，返回 token"));
        list.add(api("GET", "/api/" + roleCode + "/site", false, "站点标题与字典"));
        if ("resident".equals(roleCode)) {
            list.add(api("POST", "/api/resident/register", false, "住户注册"));
            list.add(api("POST", "/api/resident/login-by-code", false, "验证码登录"));
            list.add(api("POST", "/api/resident/sms-code/send", false, "发送短信验证码"));
            list.add(api("POST", "/api/resident/forgot/send", false, "找回密码验证码"));
            list.add(api("POST", "/api/resident/forgot/reset", false, "重置密码"));
        }
        return list;
    }

    private List<Map<String, Object>> menus(String roleCode) {
        LoginUser user = UserContext.get();
        if ("admin".equals(roleCode) || Constants.ROLE_SUPER_ADMIN_CODE.equals(roleCode)) {
            return List.of(
                    menu("account", "管理员账号", "/account", "GET /api/admin/profile"),
                    menu("grants", "物业授权", "/grants", "GET /api/admin/property-users"),
                    menu("quota", "住户修改次数", "/quota", "GET /api/admin/residents"),
                    menu("logs", "查询日志", "/logs", "GET /api/admin/query-logs"),
                    menu("pages", "系统页面", "/pages", "GET /api/admin/page-config")
            );
        }
        if ("property".equals(roleCode) || Constants.ROLE_PROPERTY_CODE.equals(roleCode)) {
            boolean process = user != null && user.isCanProcessResident();
            boolean edit = user != null && user.isCanEditPage();
            if (user == null) {
                process = true;
                edit = true;
            }
            List<Map<String, Object>> list = new ArrayList<>();
            list.add(menu("dashboard", "数据看板", "/dashboard", "GET /api/property/stats"));
            list.add(menu("residents", "住户信息", "/residents", "GET /api/property/residents", process));
            list.add(menu("repairs", "报修处理", "/repairs", "GET /api/property/repairs", process));
            list.add(menu("complaints", "投诉处理", "/complaints", "GET /api/property/complaints", process));
            list.add(menu("notices", "通知公告", "/notices", "GET /api/property/notices"));
            list.add(menu("bills", "账单管理", "/bills", "GET /api/property/bills", process));
            list.add(menu("page", "页面信息", "/page", "GET /api/property/page-config", edit));
            return list;
        }
        return List.of(
                menu("room", "我的房间", "/room", "GET /api/resident/profile"),
                menu("orders", "订单信息", "/orders", "GET /api/resident/bills"),
                menu("repairs", "报修信息", "/repairs", "GET /api/resident/repairs"),
                menu("complaints", "投诉信息", "/complaints", "GET /api/resident/complaints"),
                menu("community", "住户交流", "/community", "GET /api/resident/posts"),
                menu("profile", "个人信息", "/profile", "GET /api/resident/profile")
        );
    }

    private List<Map<String, Object>> pages(String roleCode) {
        if ("resident".equals(roleCode) || Constants.ROLE_RESIDENT_CODE.equals(roleCode)) {
            return List.of(
                    page("room", "我的房间", "GET", "/api/resident/profile", residentProfileFields()),
                    page("profile", "个人信息", "PUT", "/api/resident/profile", residentProfileFields()),
                    page("repairs", "报修", "POST", "/api/resident/repairs", List.of(
                            field("repairType", "报修类型", "select", "repairTypes"),
                            field("description", "问题描述", "textarea", null),
                            field("imgUrl", "现场图片", "image", null)
                    )),
                    page("complaints", "投诉", "POST", "/api/resident/complaints", List.of(
                            field("content", "投诉内容", "textarea", null)
                    ))
            );
        }
        if ("property".equals(roleCode) || Constants.ROLE_PROPERTY_CODE.equals(roleCode)) {
            return List.of(
                    page("notices", "公告", "POST", "/api/property/notices", List.of(
                            field("title", "标题", "text", null),
                            field("content", "内容", "textarea", null)
                    )),
                    page("bills", "账单", "POST", "/api/property/bills", List.of(
                            field("houseId", "房屋", "number", null),
                            field("feeType", "费用类型", "text", null),
                            field("money", "金额", "number", null),
                            field("yearMonth", "账期", "month", null)
                    ))
            );
        }
        return List.of(
                page("pages", "系统页面", "PUT", "/api/admin/page-config", List.of(
                        field("configKey", "配置键", "text", null),
                        field("configValue", "配置值", "text", null)
                ))
        );
    }

    private List<Map<String, Object>> residentProfileFields() {
        return List.of(
                field("buildingOwner", "楼栋业主", "text", null),
                field("buildingNo", "楼栋号", "text", null),
                field("unit", "单元", "text", null),
                field("roomNum", "房号", "text", null),
                field("phone", "手机号", "tel", null),
                field("emergencyPhone", "紧急联系人电话", "tel", null),
                field("email", "邮箱", "email", null),
                field("checkInTime", "入住时间", "date", null),
                field("area", "面积", "number", null),
                field("ownerName", "业主姓名", "text", null),
                field("idCard", "身份证号", "text", null)
        );
    }

    private List<Map<String, Object>> apis(String role) {
        if ("admin".equals(role)) {
            return List.of(
                    api("POST", "/api/admin/login", false, "登录"),
                    api("GET", "/api/admin/site", false, "站点信息"),
                    api("GET", "/api/admin/schema", true, "动态页面结构"),
                    api("GET", "/api/admin/me", true, "当前用户"),
                    api("GET", "/api/admin/profile", true, "管理员资料"),
                    api("PUT", "/api/admin/profile", true, "修改管理员资料"),
                    api("GET", "/api/admin/page-config", true, "页面配置列表"),
                    api("PUT", "/api/admin/page-config", true, "保存页面配置"),
                    api("GET", "/api/admin/query-logs", true, "查询日志"),
                    api("PUT", "/api/admin/property-account-limit", true, "物业账号名额"),
                    api("GET", "/api/admin/property-users", true, "物业账号列表"),
                    api("POST", "/api/admin/property-users", true, "新增物业账号"),
                    api("POST", "/api/admin/property-users/{id}/delete", true, "删除物业账号"),
                    api("PUT", "/api/admin/property-users/{id}/account", true, "改物业账号密码"),
                    api("PUT", "/api/admin/property-users/{id}/status", true, "启用/禁用物业"),
                    api("PUT", "/api/admin/grants/{userId}", true, "物业授权"),
                    api("GET", "/api/admin/residents", true, "住户列表与修改次数"),
                    api("PUT", "/api/admin/residents/{userId}/quota", true, "发放修改次数")
            );
        }
        if ("property".equals(role)) {
            return List.of(
                    api("POST", "/api/property/login", false, "登录"),
                    api("GET", "/api/property/site", false, "站点信息"),
                    api("GET", "/api/property/schema", true, "动态页面结构"),
                    api("GET", "/api/property/me", true, "当前用户"),
                    api("GET", "/api/property/stats", true, "数据看板"),
                    api("GET", "/api/property/residents", true, "住户列表"),
                    api("GET", "/api/property/residents/{userId}", true, "住户详情"),
                    api("GET", "/api/property/repairs", true, "报修列表"),
                    api("PUT", "/api/property/repairs/{id}/handle", true, "处理报修"),
                    api("GET", "/api/property/complaints", true, "投诉列表"),
                    api("PUT", "/api/property/complaints/{id}/handle", true, "处理投诉"),
                    api("GET", "/api/property/bills", true, "账单列表"),
                    api("POST", "/api/property/bills", true, "生成账单"),
                    api("GET", "/api/property/notices", true, "公告列表"),
                    api("POST", "/api/property/notices", true, "发布公告"),
                    api("PUT", "/api/property/notices/{id}", true, "更新公告"),
                    api("DELETE", "/api/property/notices/{id}", true, "删除公告"),
                    api("GET", "/api/property/page-config", true, "页面配置"),
                    api("PUT", "/api/property/page-config", true, "保存页面配置")
            );
        }
        return List.of(
                api("POST", "/api/resident/login", false, "账号密码登录，返回 token"),
                api("POST", "/api/resident/login-by-code", false, "手机号验证码登录"),
                api("POST", "/api/resident/register", false, "注册"),
                api("POST", "/api/resident/sms-code/send", false, "发送短信验证码"),
                api("POST", "/api/resident/forgot/send", false, "发送验证码"),
                api("POST", "/api/resident/forgot/reset", false, "重置密码"),
                api("GET", "/api/resident/site", false, "站点信息"),
                api("GET", "/api/resident/schema", true, "动态页面结构"),
                api("GET", "/api/resident/home", true, "首页聚合"),
                api("GET", "/api/resident/me", true, "当前用户"),
                api("POST", "/api/resident/complete-profile", true, "完善房屋资料"),
                api("GET", "/api/resident/profile", true, "房屋/个人资料"),
                api("PUT", "/api/resident/profile", true, "修改资料"),
                api("GET", "/api/resident/bills", true, "账单列表"),
                api("PUT", "/api/resident/bills/{id}/pay", true, "支付账单"),
                api("GET", "/api/resident/repairs", true, "报修列表"),
                api("POST", "/api/resident/repairs", true, "提交报修"),
                api("GET", "/api/resident/repairs/{id}", true, "报修详情"),
                api("PUT", "/api/resident/repairs/{id}/evaluate", true, "评价报修"),
                api("GET", "/api/resident/complaints", true, "投诉列表"),
                api("POST", "/api/resident/complaints", true, "提交投诉"),
                api("GET", "/api/resident/notices", true, "已发布公告"),
                api("GET", "/api/resident/posts", true, "邻里帖子"),
                api("POST", "/api/resident/posts", true, "发帖"),
                api("GET", "/api/resident/posts/{id}/comments", true, "评论列表"),
                api("POST", "/api/resident/posts/{id}/comments", true, "发表评论"),
                api("POST", "/api/resident/posts/{id}/like", true, "点赞/取消")
        );
    }

    private Map<String, Object> mpScope() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", "微信小程序（住户）");
        row.put("entry", "miniprogram");
        row.put("basePath", "/api/mp");
        row.put("schemaApi", "/api/mp/schema");
        row.put("homeApi", "/api/mp/home");
        row.put("tabs", mpTabs());
        row.put("apis", mpApis());
        return row;
    }

    private List<Map<String, Object>> mpApis() {
        List<Map<String, Object>> list = new ArrayList<>(apis("resident"));
        list.add(0, api("GET", "/api/mp/schema", false, "小程序动态页面：tab、菜单、表单、接口清单"));
        list.add(1, api("POST", "/api/mp/wx/login", false, "wx.login 的 code 换 token；未绑定则返回 sessionId"));
        list.add(2, api("POST", "/api/mp/wx/bind", false, "用住户账号密码绑定微信"));
        list.add(3, api("POST", "/api/mp/wx/register", false, "注册住户并绑定微信"));
        list.add(4, api("GET", "/api/mp/home", true, "首页：站点、资料、待办统计、最新公告"));
        return list;
    }

    private Map<String, Object> api(String method, String path, boolean auth, String desc) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("method", method);
        row.put("path", path);
        row.put("auth", auth);
        row.put("desc", desc);
        return row;
    }

    private Map<String, Object> menu(String code, String title, String path, String api) {
        return menu(code, title, path, api, true);
    }

    private Map<String, Object> menu(String code, String title, String path, String api, boolean visible) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", code);
        row.put("title", title);
        row.put("path", path);
        row.put("api", api);
        row.put("visible", visible);
        return row;
    }

    private Map<String, Object> tab(String code, String title, String path, String api) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", code);
        row.put("title", title);
        row.put("path", path);
        row.put("api", api);
        return row;
    }

    private Map<String, Object> page(String code, String title, String method, String api, List<Map<String, Object>> fields) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", code);
        row.put("title", title);
        row.put("method", method);
        row.put("api", api);
        row.put("fields", fields);
        return row;
    }

    private Map<String, Object> field(String key, String label, String type, String dict) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("key", key);
        row.put("label", label);
        row.put("type", type);
        if (dict != null) {
            row.put("dict", dict);
        }
        return row;
    }

    private Map<Integer, String> labels(Object... pairs) {
        Map<Integer, String> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put((Integer) pairs[i], (String) pairs[i + 1]);
        }
        return map;
    }
}
