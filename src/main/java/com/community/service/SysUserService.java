package com.community.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.community.entity.SysUser;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public interface SysUserService extends IService<SysUser> {
    SysUser getUserByUsername(String username);

    SysUser getUserByWxOpenid(String wxOpenid);

    boolean matchesPassword(String rawPassword, String storedPassword);

    void upgradePasswordIfPlain(SysUser dbUser, String rawPassword);

    default Map<Long, SysUser> mapByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyMap();
        }
        return listByIds(ids).stream().collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));
    }

    static String displayName(SysUser user) {
        if (user == null) {
            return "住户";
        }
        return StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername();
    }
}
