package com.community.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.community.entity.SysUser;
import com.community.mapper.SysUserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;

@Service
public class SysUserServiceImpl extends ServiceImpl<SysUserMapper, SysUser> implements SysUserService {

    @Resource
    private PasswordEncoder passwordEncoder;

    @Override
    public SysUser getUserByUsername(String username) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SysUser::getUsername, username);
        return baseMapper.selectOne(wrapper);
    }

    @Override
    public SysUser getUserByWxOpenid(String wxOpenid) {
        if (!StringUtils.hasText(wxOpenid)) {
            return null;
        }
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SysUser::getWxOpenid, wxOpenid);
        return baseMapper.selectOne(wrapper);
    }

    @Override
    public boolean save(SysUser user) {
        encodeIfNeeded(user);
        if (user.getStatus() == null) {
            user.setStatus(1);
        }
        return super.save(user);
    }

    @Override
    public boolean updateById(SysUser user) {
        if (StringUtils.hasText(user.getPassword())) {
            encodeIfNeeded(user);
        } else {
            user.setPassword(null);
        }
        return super.updateById(user);
    }

    @Override
    public boolean matchesPassword(String rawPassword, String storedPassword) {
        if (!StringUtils.hasText(rawPassword) || !StringUtils.hasText(storedPassword)) {
            return false;
        }
        if (isBcryptHash(storedPassword)) {
            return passwordEncoder.matches(rawPassword, storedPassword);
        }
        return storedPassword.equals(rawPassword);
    }

    @Override
    public void upgradePasswordIfPlain(SysUser dbUser, String rawPassword) {
        if (dbUser == null || dbUser.getId() == null || !StringUtils.hasText(rawPassword)) {
            return;
        }
        if (isBcryptHash(dbUser.getPassword())) {
            return;
        }
        SysUser patch = new SysUser();
        patch.setId(dbUser.getId());
        patch.setPassword(rawPassword);
        updateById(patch);
    }

    private void encodeIfNeeded(SysUser user) {
        if (StringUtils.hasText(user.getPassword()) && !isBcryptHash(user.getPassword())) {
            user.setPassword(passwordEncoder.encode(user.getPassword()));
        }
    }

    private boolean isBcryptHash(String password) {
        return password.startsWith("$2a$")
                || password.startsWith("$2b$")
                || password.startsWith("$2y$");
    }
}
