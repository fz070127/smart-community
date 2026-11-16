package com.community.common;

public class UserContext {
    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static LoginUser require() {
        LoginUser user = HOLDER.get();
        if (user == null) {
            throw BizException.unauthorized("未登录");
        }
        return user;
    }

    public static Long userId() {
        return require().getUserId();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
