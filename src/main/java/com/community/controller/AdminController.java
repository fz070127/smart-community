package com.community.controller;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.Authz;
import com.community.common.BizException;
import com.community.common.Constants;
import com.community.common.LoginUser;
import com.community.common.Result;
import com.community.common.UserContext;
import com.community.dto.LoginRequest;
import com.community.entity.PageConfig;
import com.community.entity.SysUser;
import com.community.service.AppSchemaService;
import com.community.service.AuthService;
import com.community.service.PageConfigService;
import com.community.service.QueryLogService;
import com.community.service.SysUserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@DS("admin")
public class AdminController {

    @Resource
    private SysUserService sysUserService;
    @Resource
    private AppSchemaService appSchemaService;
    @Resource
    private AuthService authService;
    @Resource
    private PageConfigService pageConfigService;
    @Resource
    private QueryLogService queryLogService;

    @PostMapping("/login")
    public Result<?> login(@RequestBody LoginRequest body, HttpServletRequest request) {
        return Result.success(authService.login(body.getUsername(), body.getPassword(), request, Constants.ROLE_SUPER_ADMIN));
    }

    @GetMapping("/site")
    public Result<?> site() {
        return Result.success(appSchemaService.publicSite("admin"));
    }

    @GetMapping("/schema")
    public Result<?> schema() {
        Authz.requireAdmin();
        return Result.success(appSchemaService.schema("admin"));
    }

    @GetMapping("/me")
    public Result<?> me() {
        Authz.requireAdmin();
        return Result.success(authService.me());
    }

    @GetMapping("/profile")
    public Result<?> profile() {
        Authz.requireAdmin();
        SysUser user = sysUserService.getById(UserContext.userId());
        if (user == null) {
            throw new BizException("账号不存在");
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("userId", user.getId());
        row.put("username", user.getUsername());
        row.put("realName", user.getRealName());
        row.put("phone", user.getPhone());
        row.put("lockedAccount", true);
        return Result.success(row);
    }

    @PutMapping("/profile")
    public Result<?> updateProfile(@RequestBody SysUser body) {
        Authz.requireAdmin();
        LoginUser loginUser = UserContext.require();
        SysUser patch = new SysUser();
        patch.setId(loginUser.getUserId());
        patch.setRealName(body.getRealName());
        patch.setPhone(body.getPhone());
        sysUserService.updateById(patch);
        return Result.success(authService.me());
    }

    @GetMapping("/page-config")
    public Result<?> pageConfig() {
        Authz.requireAdmin();
        return Result.success(pageConfigService.listConfig());
    }

    @PutMapping("/page-config")
    public Result<?> savePageConfig(@RequestBody PageConfig config) {
        Authz.requireAdmin();
        pageConfigService.saveConfig(config.getConfigKey(), config.getConfigValue());
        return Result.success("页面信息已更新");
    }

    @GetMapping("/query-logs")
    public Result<?> queryLogs(@RequestParam(defaultValue = "1") int page,
                               @RequestParam(defaultValue = "20") int size,
                               @RequestParam(required = false) String username,
                               @RequestParam(required = false) String path,
                               @RequestParam(required = false) Integer sensitive) {
        Authz.requireAdmin();
        return Result.success(queryLogService.page(page, size, username, path, sensitive));
    }

    @PutMapping("/property-account-limit")
    public Result<?> propertyAccountLimit(@RequestBody Map<String, Integer> body) {
        Authz.requireAdmin();
        Integer limit = body.get("limit");
        if (limit == null || limit < 1 || limit > 99) {
            throw new BizException("名额需为 1 至 99");
        }
        pageConfigService.saveConfig("propertyAccountLimit", String.valueOf(limit));
        return Result.success("物业账号名额已更新");
    }
}
