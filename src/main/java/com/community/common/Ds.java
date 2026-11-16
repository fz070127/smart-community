package com.community.common;

import com.baomidou.dynamic.datasource.toolkit.DynamicDataSourceContextHolder;

import java.util.function.Supplier;

public final class Ds {
    public static final String ADMIN = "admin";
    public static final String PROPERTY = "property";
    public static final String RESIDENT = "resident";

    private Ds() {
    }

    public static String ofRole(String roleCode) {
        if (Constants.ROLE_SUPER_ADMIN_CODE.equals(roleCode)) {
            return ADMIN;
        }
        if (Constants.ROLE_PROPERTY_CODE.equals(roleCode)) {
            return PROPERTY;
        }
        return RESIDENT;
    }

    public static <T> T use(String name, Supplier<T> action) {
        DynamicDataSourceContextHolder.push(name);
        try {
            return action.get();
        } finally {
            DynamicDataSourceContextHolder.poll();
        }
    }

    public static void run(String name, Runnable action) {
        use(name, () -> {
            action.run();
            return null;
        });
    }
}
