package com.community.service;

import com.community.common.BizException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Service
public class WeChatService {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Value("${community.wechat.app-id:}")
    private String appId;
    @Value("${community.wechat.app-secret:}")
    private String appSecret;
    @Value("${community.wechat.dev-login:false}")
    private boolean devLogin;

    @Resource
    private ObjectMapper objectMapper;

    public WxIdentity code2Session(String code, String devOpenid) {
        if (devLogin) {
            String openid = StringUtils.hasText(devOpenid) ? devOpenid.trim()
                    : ("dev-" + (StringUtils.hasText(code) ? code.trim() : "anonymous"));
            return new WxIdentity(openid, "dev-session-key");
        }
        if (!StringUtils.hasText(code)) {
            throw new BizException("缺少微信登录 code");
        }
        if (!StringUtils.hasText(appId) || !StringUtils.hasText(appSecret)) {
            throw new BizException("未配置微信小程序，请使用账号密码登录或联系管理员配置 AppId");
        }
        try {
            String url = "https://api.weixin.qq.com/sns/jscode2session?appid="
                    + URLEncoder.encode(appId, StandardCharsets.UTF_8)
                    + "&secret=" + URLEncoder.encode(appSecret, StandardCharsets.UTF_8)
                    + "&js_code=" + URLEncoder.encode(code.trim(), StandardCharsets.UTF_8)
                    + "&grant_type=authorization_code";
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(8))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JsonNode json = objectMapper.readTree(response.body());
            int errcode = json.path("errcode").asInt(0);
            if (errcode != 0) {
                throw new BizException("微信登录失败：" + json.path("errmsg").asText("invalid code"));
            }
            String openid = json.path("openid").asText(null);
            if (!StringUtils.hasText(openid)) {
                throw new BizException("微信未返回用户标识");
            }
            return new WxIdentity(openid, json.path("session_key").asText(""));
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("连接微信服务失败");
        }
    }

    public static class WxIdentity {
        public final String openid;
        public final String sessionKey;

        public WxIdentity(String openid, String sessionKey) {
            this.openid = openid;
            this.sessionKey = sessionKey;
        }
    }
}
