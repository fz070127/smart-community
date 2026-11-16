package com.community.service;

import com.community.common.BizException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class WxSessionService {

    private static final long EXPIRE_MS = 10 * 60 * 1000L;
    private final ConcurrentHashMap<String, Ticket> tickets = new ConcurrentHashMap<>();

    public String put(WeChatService.WxIdentity identity) {
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        Ticket ticket = new Ticket();
        ticket.openid = identity.openid;
        ticket.sessionKey = identity.sessionKey;
        ticket.expireAt = System.currentTimeMillis() + EXPIRE_MS;
        tickets.put(sessionId, ticket);
        return sessionId;
    }

    public WeChatService.WxIdentity require(String sessionId) {
        if (!StringUtils.hasText(sessionId)) {
            throw new BizException("请先完成微信授权");
        }
        Ticket ticket = tickets.get(sessionId.trim());
        if (ticket == null) {
            throw new BizException("微信登录已过期，请重新授权");
        }
        if (System.currentTimeMillis() > ticket.expireAt) {
            tickets.remove(sessionId.trim());
            throw new BizException("微信登录已过期，请重新授权");
        }
        return new WeChatService.WxIdentity(ticket.openid, ticket.sessionKey);
    }

    public void remove(String sessionId) {
        if (StringUtils.hasText(sessionId)) {
            tickets.remove(sessionId.trim());
        }
    }

    @Scheduled(fixedDelay = 120000)
    public void cleanup() {
        long now = System.currentTimeMillis();
        tickets.entrySet().removeIf(e -> e.getValue().expireAt < now);
    }

    private static class Ticket {
        String openid;
        String sessionKey;
        long expireAt;
    }
}
