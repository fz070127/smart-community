package com.community.controller;

import com.community.common.Ds;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.common.Authz;
import com.community.common.BizException;
import com.community.common.Constants;
import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.ProfileRules;
import com.community.common.Result;
import com.community.entity.PropertyGrant;
import com.community.entity.SysUser;
import com.community.mapper.PropertyGrantMapper;
import com.community.service.AuthService;
import com.community.service.PageConfigService;
import com.community.service.SysUserService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.annotation.Resource;
import com.baomidou.dynamic.datasource.annotation.DSTransactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;




@RestController
@RequestMapping("/api/admin")
@DS("property")
public class AdminPropertyController {

    @Resource
    private SysUserService sysUserService;
    @Resource
    private PropertyGrantMapper propertyGrantMapper;
    @Resource
    private AuthService authService;
    @Resource
    private PageConfigService pageConfigService;

    @GetMapping("/property-users")
    public Result<?> propertyUsers() {
        Authz.requireAdmin();
        List<SysUser> users = sysUserService.list(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getRoleId, Constants.ROLE_PROPERTY));
        Map<Long, PropertyGrant> grants = Collections.emptyMap();
        if (!users.isEmpty()) {
            grants = propertyGrantMapper.selectList(new LambdaQueryWrapper<PropertyGrant>()
                            .in(PropertyGrant::getUserId, users.stream().map(SysUser::getId).collect(Collectors.toSet())))
                    .stream().collect(Collectors.toMap(PropertyGrant::getUserId, g -> g, (a, b) -> a));
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SysUser user : users) {
            PropertyGrant grant = grants.get(user.getId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", user.getId());
            row.put("username", user.getUsername());
            row.put("password", "");
            row.put("realName", user.getRealName());
            row.put("status", user.getStatus());
            row.put("canProcessResident", grant != null && Constants.on(grant.getCanProcessResident()));
            row.put("canEditPage", grant != null && Constants.on(grant.getCanEditPage()));
            row.put("canCharge", grant != null && Constants.on(grant.getCanCharge()));
            row.put("canPublish", grant != null && Constants.on(grant.getCanPublish()));
            row.put("canViewResident", grant != null && Constants.on(grant.getCanViewResident()));
            row.put("canHandleWork", grant != null && Constants.on(grant.getCanHandleWork()));
            rows.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("limit", Ds.use(Ds.ADMIN, () -> pageConfigService.intConfig("propertyAccountLimit", 5)));
        data.put("used", users.size());
        data.put("list", rows);
        return Result.success(data);
    }

    @PostMapping("/property-users")
    @DSTransactional
    public Result<?> createProperty(@RequestBody SysUser body) {
        Authz.requireAdmin();
        ProfileRules.requireAccount(body.getUsername(), org.springframework.util.StringUtils.hasText(body.getPassword())?body.getPassword():"unchanged-password");
        String username = body.getUsername().trim();
        String password = body.getPassword();
        if (Constants.reservedUsername(username)) {
            throw new BizException("该账号不可使用");
        }
        if (sysUserService.getUserByUsername(username) != null) {
            throw new BizException("账号已存在");
        }
        int limit = Ds.use(Ds.ADMIN, () -> pageConfigService.intConfig("propertyAccountLimit", 5));
        if (authService.propertyAccountCount() >= limit) {
            throw new BizException("物业账号已达上限（" + limit + "），请先提高名额");
        }
        body.setId(null);
        body.setUsername(username);
        body.setPassword(password);
        body.setRoleId(Constants.ROLE_PROPERTY);
        body.setStatus(1);
        sysUserService.save(body);
        PropertyGrant grant = new PropertyGrant();
        grant.setUserId(body.getId());
        grant.setCanProcessResident(1);
        grant.setCanEditPage(0);
        grant.setCanCharge(1);
        grant.setCanPublish(1);
        grant.setCanViewResident(1);
        grant.setCanHandleWork(1);
        grant.setAccountPassword(null);
        propertyGrantMapper.insert(grant);
        Map<String, Object> created = new LinkedHashMap<>();
        created.put("userId", body.getId());
        created.put("username", username);
        created.put("password", "");
        created.put("status", 1);
        created.put("canProcessResident", true);
        created.put("canEditPage", false);
        return Result.success(created);
    }

    @PostMapping("/property-users/{id}/delete")
    @DSTransactional
    public Result<?> deleteProperty(@PathVariable Long id) {
        requirePropertyUser(id);
        propertyGrantMapper.delete(new LambdaQueryWrapper<PropertyGrant>().eq(PropertyGrant::getUserId, id));
        sysUserService.remove(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .eq(SysUser::getRoleId, Constants.ROLE_PROPERTY));
        return Result.success("物业账号已从数据库删除");
    }

    @PutMapping("/property-users/{id}/account")
    public Result<?> updatePropertyAccount(@PathVariable Long id, @RequestBody SysUser body) {
        requirePropertyUser(id);
        ProfileRules.requireAccount(body.getUsername(), org.springframework.util.StringUtils.hasText(body.getPassword())?body.getPassword():"unchanged-password");
        String username = body.getUsername().trim();
        String password = body.getPassword();
        if (Constants.reservedUsername(username)) {
            throw new BizException("该账号不可使用");
        }
        SysUser exist = sysUserService.getUserByUsername(username);
        if (exist != null && !exist.getId().equals(id)) {
            throw new BizException("账号已存在");
        }
        SysUser patch = new SysUser();
        patch.setId(id);
        patch.setUsername(username);
        patch.setPassword(password);
        SysUser current=sysUserService.getById(id);
        patch.setAuthVersion((current.getAuthVersion()==null?0:current.getAuthVersion())+1);
        sysUserService.updateById(patch);
        PropertyGrant grant = loadOrCreateGrant(id);
        grant.setAccountPassword(null);
        propertyGrantMapper.updateById(grant);
        return Result.success("物业账号已更新");
    }

    @PutMapping("/grants/{userId}")
    public Result<?> grants(@PathVariable Long userId, @RequestBody PropertyGrant body) {
        requirePropertyUser(userId);
        PropertyGrant grant = loadOrCreateGrant(userId);
        grant.setCanProcessResident(Constants.on(body.getCanProcessResident()) ? 1 : 0);
        grant.setCanEditPage(Constants.on(body.getCanEditPage()) ? 1 : 0);
        grant.setCanCharge(Constants.on(body.getCanCharge()) ? 1 : 0);
        grant.setCanPublish(Constants.on(body.getCanPublish()) ? 1 : 0);
        grant.setCanViewResident(Constants.on(body.getCanViewResident()==null?body.getCanProcessResident():body.getCanViewResident())?1:0);
        grant.setCanHandleWork(Constants.on(body.getCanHandleWork()==null?body.getCanProcessResident():body.getCanHandleWork())?1:0);
        propertyGrantMapper.updateById(grant);
        return Result.success("授权已更新");
    }

    @PutMapping("/property-users/{id}/status")
    public Result<?> propertyStatus(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        requirePropertyUser(id);
        Integer status = body.get("status");
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("状态无效");
        }
        SysUser patch = new SysUser();
        patch.setId(id);
        patch.setStatus(status);
        sysUserService.updateById(patch);
        return Result.success(status == 1 ? "已启用" : "已禁用");
    }

    private SysUser requirePropertyUser(Long id) {
        Authz.requireAdmin();
        SysUser user = sysUserService.getById(id);
        if (user == null || !Constants.roleIs(user.getRoleId(), Constants.ROLE_PROPERTY)) {
            throw new BizException("不是物业账号");
        }
        return user;
    }

    private PropertyGrant loadOrCreateGrant(Long userId) {
        PropertyGrant grant = propertyGrantMapper.selectByUserId(userId);
        if (grant != null) {
            return grant;
        }
        grant = new PropertyGrant();
        grant.setUserId(userId);
        grant.setCanProcessResident(0);
        grant.setCanEditPage(0);
        grant.setCanCharge(1);
        grant.setCanPublish(1);
        grant.setCanViewResident(1);
        grant.setCanHandleWork(1);
        propertyGrantMapper.insert(grant);
        return grant;
    }
}
