package com.community.config;

import com.community.common.Ds;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.common.Constants;
import com.community.entity.SysUser;
import com.community.service.PageConfigService;
import com.community.service.SysUserService;
import javax.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(3)
public class DataInitializer implements CommandLineRunner {

    @Value("${SUPER_ADMIN_PASSWORD:}")
    private String initialAdminPassword;

    @Resource
    private SysUserService sysUserService;
    @Resource
    private PageConfigService pageConfigService;

    @Override
    public void run(String... args) {
        Ds.run(Ds.ADMIN, this::ensureSuperAdmin);
        seed(Ds.ADMIN, "智慧社区超级管理", "账号授权与系统配置", true);
        seed(Ds.PROPERTY, "智慧社区物业管理", "住户服务与社区运营", false);
        seed(Ds.RESIDENT, "智慧社区住户服务", "安居于此，服务相随", false);
    }

    private void seed(String ds, String title, String subtitle, boolean withLimit) {
        Ds.run(ds, () -> {
            pageConfigService.ensureConfig("siteTitle", title);
            pageConfigService.ensureConfig("siteSubtitle", subtitle);
            if (withLimit) {
                pageConfigService.ensureConfig("propertyAccountLimit", "5");
            }
        });
    }

    private void ensureSuperAdmin() {
        SysUser exist = sysUserService.getUserByUsername(Constants.SUPER_ADMIN_USERNAME);
        if (exist == null) {
            SysUser user = new SysUser();
            user.setUsername(Constants.SUPER_ADMIN_USERNAME);
            user.setPassword(requireInitialPassword());
            user.setRealName("超级管理员");
            user.setRoleId(Constants.ROLE_SUPER_ADMIN);
            user.setStatus(1);
            sysUserService.save(user);
            return;
        }
        boolean needPassword = exist.getPassword() == null || exist.getPassword().isEmpty();
        if (needPassword
                || !Constants.roleIs(exist.getRoleId(), Constants.ROLE_SUPER_ADMIN)
                || !Constants.on(exist.getStatus())) {
            SysUser patch = new SysUser();
            patch.setId(exist.getId());
            patch.setUsername(Constants.SUPER_ADMIN_USERNAME);
            patch.setRoleId(Constants.ROLE_SUPER_ADMIN);
            patch.setStatus(1);
            if (needPassword) {
                patch.setPassword(requireInitialPassword());
            }
            sysUserService.updateById(patch);
        }
    }

    private String requireInitialPassword() {
        if (initialAdminPassword.isBlank()) {
            throw new IllegalStateException("Set SUPER_ADMIN_PASSWORD before initializing the super administrator.");
        }
        return initialAdminPassword;
    }

    private LambdaQueryWrapper<SysUser> leftoverAdmin() {
        return new LambdaQueryWrapper<SysUser>()
                .and(w -> w.eq(SysUser::getRoleId, Constants.ROLE_SUPER_ADMIN)
                        .or()
                        .in(SysUser::getUsername, "admin", "WNeos"))
                .ne(SysUser::getUsername, Constants.SUPER_ADMIN_USERNAME);
    }
}
