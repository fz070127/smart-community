package com.community.controller;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.Result;
import com.community.dto.WxBindRequest;
import com.community.dto.WxLoginRequest;
import com.community.dto.WxRegisterRequest;
import com.community.service.AppSchemaService;
import com.community.service.MpAppService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.Map;

@RestController
@RequestMapping("/api/mp")
@DS("resident")
@Tag(name = "微信小程序")
public class MpController {

    @Resource
    private MpAppService mpAppService;
    @Resource
    private AppSchemaService appSchemaService;

    @GetMapping("/schema")
    @Operation(summary = "小程序动态页面结构，无需登录")
    public Result<Map<String, Object>> schema() {
        return Result.success(appSchemaService.mpSchema());
    }

    @PostMapping("/wx/login")
    @Operation(summary = "wx.login 的 code 换登录态；未绑定微信时返回 sessionId")
    public Result<Map<String, Object>> wxLogin(@RequestBody WxLoginRequest body, HttpServletRequest request) {
        return Result.success(mpAppService.wxLogin(body, request));
    }

    @PostMapping("/wx/bind")
    @Operation(summary = "用已有住户账号密码绑定当前微信")
    public Result<Map<String, Object>> wxBind(@RequestBody WxBindRequest body, HttpServletRequest request) {
        return Result.success(mpAppService.wxBind(body, request));
    }

    @PostMapping("/wx/register")
    @Operation(summary = "注册住户账号并绑定当前微信")
    public Result<Map<String, Object>> wxRegister(@RequestBody WxRegisterRequest body, HttpServletRequest request) {
        return Result.success(mpAppService.wxRegister(body, request));
    }

    @GetMapping("/home")
    @Operation(summary = "首页聚合：站点、资料、待办、公告。Header 带 Bearer token")
    public Result<Map<String, Object>> home() {
        return Result.success(mpAppService.home());
    }
}
