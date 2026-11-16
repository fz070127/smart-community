package com.community.common;

public class Authz {

    private static boolean isAdmin(LoginUser user) {
        return Constants.ROLE_SUPER_ADMIN_CODE.equals(user.getRoleCode());
    }

    public static LoginUser requireAdmin() {
        LoginUser user = UserContext.require();
        if (!isAdmin(user)) {
            throw BizException.forbidden("仅超级管理员可操作");
        }
        return user;
    }

    public static LoginUser requireResident() {
        LoginUser user = UserContext.require();
        if (!Constants.ROLE_RESIDENT_CODE.equals(user.getRoleCode())) {
            throw BizException.forbidden("仅住户可访问");
        }
        return user;
    }

    public static LoginUser requireProperty() {
        LoginUser user = UserContext.require();
        if (!Constants.ROLE_PROPERTY_CODE.equals(user.getRoleCode())) {
            throw BizException.forbidden("仅物业可访问");
        }
        return user;
    }

    public static LoginUser requireProcessResident() {
        LoginUser user = requireProperty();
        if (user.isCanProcessResident()) {
            return user;
        }
        throw BizException.forbidden("超级管理员未授予处理住户信息权限");
    }

    public static LoginUser requireViewResident() {
        LoginUser user=requireProperty();if(!user.isCanViewResident())throw BizException.forbidden("未授予住户查询权限");return user;
    }
    public static LoginUser requireHandleWork() {
        LoginUser user=requireProperty();if(!user.isCanHandleWork())throw BizException.forbidden("未授予工单处理权限");return user;
    }

    public static LoginUser requireEditPage() {
        LoginUser user = requireProperty();
        if (user.isCanEditPage()) {
            return user;
        }
        throw BizException.forbidden("超级管理员未授予修改页面信息权限");
    }
}
