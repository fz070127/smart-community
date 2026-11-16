package com.community.controller;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.BizException;
import com.community.common.ProfileRules;
import com.community.common.Result;
import com.community.common.SmsScene;
import com.community.dto.SmsCodeSendRequest;
import com.community.service.SmsCodeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;

/**
 * 发送短信验证码。
 *
 * <p>这里只提供"发送"，不单独提供"校验"接口：验证码随业务请求一起提交，
 * 由业务接口在校验的同时完成操作，避免先校验后提交之间被重放或重复消费。
 * 找回密码沿用原有 /api/resident/forgot/send（需要先判断账号归属）。
 */
@RestController
@RequestMapping("/api/resident/sms-code")
@DS("resident")
@Tag(name = "短信验证码")
public class SmsCodeController {

    @Resource
    private SmsCodeService smsCodeService;

    @PostMapping("/send")
    public Result<?> send(@RequestBody SmsCodeSendRequest body, HttpServletRequest request) {
        if (body == null) {
            throw new BizException("请填写手机号与验证码场景");
        }
        String phone = ProfileRules.requirePhone(body.getPhone());
        SmsScene scene = SmsScene.of(body.getScene());
        if (scene == SmsScene.RESET_PASSWORD) {
            throw new BizException("找回密码请使用 /api/resident/forgot/send");
        }
        return Result.success(smsCodeService.send(scene, phone, null, request));
    }
}
