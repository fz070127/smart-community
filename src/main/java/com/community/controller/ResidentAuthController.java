package com.community.controller;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.Authz;
import com.community.common.Constants;
import com.community.common.Result;
import com.community.dto.ForgotResetRequest;
import com.community.dto.ForgotSendRequest;
import com.community.dto.LoginRequest;
import com.community.dto.PhoneLoginRequest;
import com.community.dto.RegisterRequest;
import com.community.service.AppSchemaService;
import com.community.service.AuthService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/resident")
@DS("resident")
@Tag(name = "住户认证")
public class ResidentAuthController {

    @Resource
    private AppSchemaService appSchemaService;
    @Resource
    private AuthService authService;

    @PostMapping("/login")
    public Result<?> login(@RequestBody LoginRequest body, HttpServletRequest request) {
        return Result.success(authService.login(body.getUsername(), body.getPassword(), request, Constants.ROLE_RESIDENT));
    }

    @PostMapping("/register")
    public Result<?> register(@RequestBody RegisterRequest req) {
        authService.register(req);
        return Result.success("注册成功，请登录");
    }

    @PostMapping("/login-by-code")
    public Result<?> loginByCode(@RequestBody PhoneLoginRequest body, HttpServletRequest request) {
        return Result.success(authService.loginByCode(body.getPhone(), body.getCode(), request));
    }

    @PostMapping("/forgot/send")
    public Result<?> sendResetCode(@RequestBody ForgotSendRequest body, HttpServletRequest request) {
        return Result.success(authService.sendResetCode(body.getPhone(), request));
    }

    @PostMapping("/forgot/reset")
    public Result<?> resetPassword(@RequestBody ForgotResetRequest body, HttpServletRequest request) {
        authService.resetPasswordByPhone(body.getPhone(), body.getCode(), body.getPassword(), request);
        return Result.success("密码已重置，请使用新密码登录");
    }

    @GetMapping("/site")
    public Result<?> site() {
        return Result.success(appSchemaService.publicSite("resident"));
    }

    @GetMapping("/schema")
    public Result<?> schema() {
        Authz.requireResident();
        return Result.success(appSchemaService.schema("resident"));
    }
}
