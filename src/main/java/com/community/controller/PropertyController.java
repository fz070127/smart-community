package com.community.controller;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.common.Authz;
import com.community.common.BizException;
import com.community.common.Constants;
import com.community.common.Result;
import com.community.common.UserContext;
import com.community.dto.LoginRequest;
import com.community.entity.Notice;
import com.community.entity.PageConfig;
import com.community.service.AppSchemaService;
import com.community.service.AuthService;
import com.community.service.NoticeService;
import com.community.service.PageConfigService;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/property")
@DS("property")
public class PropertyController {

    @Resource
    private NoticeService noticeService;
    @Resource
    private PageConfigService pageConfigService;
    @Resource
    private AppSchemaService appSchemaService;
    @Resource
    private AuthService authService;
    @Resource private com.community.service.NoticeBusinessService noticeBusiness;

    @PostMapping("/login")
    public Result<?> login(@RequestBody LoginRequest body, HttpServletRequest request) {
        return Result.success(authService.login(body.getUsername(), body.getPassword(), request, Constants.ROLE_PROPERTY));
    }

    @GetMapping("/site")
    public Result<?> site() {
        return Result.success(appSchemaService.publicSite("property"));
    }

    @GetMapping("/schema")
    public Result<?> schema() {
        Authz.requireProperty();
        return Result.success(appSchemaService.schema("property"));
    }

    @GetMapping("/me")
    public Result<?> me() {
        Authz.requireProperty();
        return Result.success(authService.me());
    }

    @GetMapping("/notices")
    public Result<?> notices() { return Result.success(noticeBusiness.list(false)); }
    @PostMapping("/notices")
    public Result<?> addNotice(@RequestBody java.util.Map<String,Object> body) { return Result.success(noticeBusiness.save(body)); }
    @PutMapping("/notices/{id}")
    public Result<?> updateNotice(@PathVariable Long id,@RequestBody java.util.Map<String,Object> body) { body.put("id",id); return Result.success(noticeBusiness.save(body)); }
    @DeleteMapping("/notices/{id}")
    public Result<?> deleteNotice(@PathVariable Long id) { noticeBusiness.remove(id); return Result.success("公告已下架"); }


    @GetMapping("/page-config")
    public Result<?> pageConfig() {
        Authz.requireEditPage();
        return Result.success(pageConfigService.listConfig());
    }

    @PutMapping("/page-config")
    public Result<?> savePageConfig(@RequestBody PageConfig config) {
        Authz.requireEditPage();
        pageConfigService.saveConfig(config.getConfigKey(), config.getConfigValue());
        return Result.success("页面信息已更新");
    }

    private void requireNoticeText(String title, String content) {
        if (!StringUtils.hasText(title) || !StringUtils.hasText(content)) {
            throw new BizException("请填写公告标题和内容");
        }
    }
}
