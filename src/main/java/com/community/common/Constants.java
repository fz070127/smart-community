package com.community.common;

import java.util.Set;

public class Constants {
    public static final long ROLE_SUPER_ADMIN = 1L;
    public static final long ROLE_PROPERTY = 2L;
    public static final long ROLE_RESIDENT = 3L;

    public static final String ROLE_SUPER_ADMIN_CODE = "SUPER_ADMIN";
    public static final String SUPER_ADMIN_USERNAME = "WNeoa";
    public static final String ROLE_PROPERTY_CODE = "PROPERTY";
    public static final String ROLE_RESIDENT_CODE = "RESIDENT";
    public static final Set<String> RESERVED_USERNAMES = Set.of(
            SUPER_ADMIN_USERNAME.toLowerCase(), "admin", "wneos"
    );

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_ACCEPTED = 1;
    public static final int STATUS_DONE = 3;
    public static final int STATUS_AWAIT_CONFIRM = 2;

    public static final int PAY_UNPAID = 0;
    public static final int PAY_PAID = 1;

    public static final String TOKEN_HEADER = "Authorization";
    public static final String TOKEN_PREFIX = "Bearer ";

    public static final Set<String> REPAIR_TYPES = Set.of(
            "水电维修", "电梯维修", "门禁安防", "门窗锁具",
            "公共设施", "房屋墙体", "网络通讯", "其他维修"
    );

    public static String roleCode(Long roleId) {
        if (roleId == null) {
            return ROLE_RESIDENT_CODE;
        }
        if (roleId == ROLE_SUPER_ADMIN) {
            return ROLE_SUPER_ADMIN_CODE;
        }
        if (roleId == ROLE_PROPERTY) {
            return ROLE_PROPERTY_CODE;
        }
        return ROLE_RESIDENT_CODE;
    }

    public static boolean is(Integer value, int expected) {
        return value != null && value == expected;
    }

    public static boolean on(Integer value) {
        return is(value, 1);
    }

    public static boolean roleIs(Long roleId, long expected) {
        return roleId != null && roleId == expected;
    }

    public static boolean reservedUsername(String username) {
        return username != null && RESERVED_USERNAMES.contains(username.trim().toLowerCase());
    }
}
