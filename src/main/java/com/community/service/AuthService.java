package com.community.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.common.BizException;
import com.community.common.Constants;
import com.community.common.JwtUtils;
import com.community.common.LoginUser;
import com.community.common.PrivacyUtils;
import com.community.common.ProfileRules;
import com.community.common.SmsScene;
import com.community.common.UserContext;
import com.community.dto.RegisterRequest;
import com.community.entity.House;
import com.community.entity.PropertyGrant;
import com.community.entity.ResidentProfile;
import com.community.entity.SysUser;
import com.community.mapper.PropertyGrantMapper;
import com.community.mapper.ResidentProfileMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AuthService {

    @Resource
    private SysUserService sysUserService;
    @Resource
    private HouseService houseService;
    @Resource
    private ResidentProfileMapper residentProfileMapper;
    @Resource
    private PropertyGrantMapper propertyGrantMapper;
    @Resource
    private JwtUtils jwtUtils;
    @Resource
    private RateLimitService rateLimitService;
    @Resource
    private QueryLogService queryLogService;
    @Resource
    private SmsCodeService smsCodeService;
    @Resource private HousingService housingService;
    @Resource private BusinessStore businessStore;

    public Map<String, Object> login(String username, String password, HttpServletRequest request, long expectedRoleId) {
        rateLimitService.assertLoginAllowed(username);
        SysUser dbUser = sysUserService.getUserByUsername(username);
        if (dbUser == null || !sysUserService.matchesPassword(password, dbUser.getPassword())
                || !Constants.roleIs(dbUser.getRoleId(), expectedRoleId)) {
            rateLimitService.recordLoginFail(username);
            queryLogService.recordEvent(request, "登录失败", true, 401, "invalid");
            throw new BizException(401, "账号或密码错误");
        }
        if (!Constants.on(dbUser.getStatus())) {
            queryLogService.recordEvent(request, "登录失败", true, 401, "disabled");
            throw new BizException(401, "账号已禁用");
        }
        rateLimitService.clearLoginFail(username);
        sysUserService.upgradePasswordIfPlain(dbUser, password);
        String roleCode = Constants.roleCode(dbUser.getRoleId());
        String token = jwtUtils.createToken(dbUser.getId(), roleCode, dbUser.getAuthVersion());
        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        fillUserView(data, dbUser, roleCode);
        queryLogService.recordEvent(request, "登录成功", true, 200, dbUser.getUsername());
        return data;
    }

    @Transactional
    public void register(RegisterRequest req) {
        ProfileRules.requireAccount(req.getUsername(), req.getPassword());
        req.setUsername(req.getUsername().trim());
        if (Constants.reservedUsername(req.getUsername())) {
            throw new BizException("该账号不可注册");
        }
        if (sysUserService.getUserByUsername(req.getUsername()) != null) {
            throw new BizException("账号已存在");
        }
        ProfileRules.require(req);
        // 注册场景必须携带手机验证码，用于证明手机号真实可用
        smsCodeService.verifyRequired(SmsScene.REGISTER, req.getPhone(), req.getCode());
        SysUser user = new SysUser();
        user.setUsername(req.getUsername());
        user.setPassword(req.getPassword());
        user.setRealName(req.getOwnerName());
        user.setPhone(req.getPhone());
        user.setRoleId(Constants.ROLE_RESIDENT);
        user.setStatus(1);
        try {
            if (!sysUserService.save(user) || user.getId() == null) {
                throw new BizException("注册失败，账号未能写入数据库");
            }
        } catch (DataIntegrityViolationException e) {
            throw new BizException("该用户名已被注册");
        }
        saveProfile(user.getId(), req, true);
        if (residentProfileMapper.selectByUserId(user.getId()) == null) {
            throw new BizException("注册失败，住户资料未能写入数据库");
        }
    }

    @Transactional
    public int updateLockedProfile(RegisterRequest req) {
        LoginUser loginUser = UserContext.require();
        if (!Constants.ROLE_RESIDENT_CODE.equals(loginUser.getRoleCode())) {
            throw BizException.forbidden("仅住户可修改资料");
        }
        ResidentProfile exist = residentProfileMapper.selectByUserId(loginUser.getUserId());
        if (exist == null || !Constants.on(exist.getProfileCompleted())) {
            throw new BizException("请先完善房间和个人信息");
        }
        int quota = exist.getModifyQuota() == null ? 0 : exist.getModifyQuota();
        if (quota <= 0) {
            throw new BizException("资料已锁定，需超级管理员发放修改次数");
        }
        ProfileRules.requirePersonal(req);
        if (!req.getPhone().equals(exist.getPhone())) {
            // 换绑手机号：必须校验新号码收到的验证码
            smsCodeService.verifyRequired(SmsScene.BIND_PHONE, req.getPhone(), req.getCode());
        }
        exist.setPhone(req.getPhone());
        exist.setEmergencyPhone(req.getEmergencyPhone());
        exist.setEmail(req.getEmail());
        exist.setCheckInTime(req.getCheckInTime());
        exist.setArea(req.getArea());
        exist.setOwnerName(req.getOwnerName());
        exist.setIdCard(req.getIdCard());
        exist.setModifyQuota(quota - 1);
        residentProfileMapper.updateById(exist);
        // Personal edits never change the shared property archive.
        SysUser patch = new SysUser();
        patch.setId(loginUser.getUserId());
        patch.setRealName(req.getOwnerName());
        patch.setPhone(req.getPhone());
        sysUserService.updateById(patch);
        return quota - 1;
    }

    @Transactional
    public void completeProfile(RegisterRequest req) {
        LoginUser loginUser = UserContext.require();
        if (!Constants.ROLE_RESIDENT_CODE.equals(loginUser.getRoleCode())) {
            throw BizException.forbidden("仅住户需要完善资料");
        }
        ProfileRules.require(req);
        saveProfile(loginUser.getUserId(), req, true);
        SysUser patch = new SysUser();
        patch.setId(loginUser.getUserId());
        patch.setRealName(req.getOwnerName());
        patch.setPhone(req.getPhone());
        sysUserService.updateById(patch);
    }

    public Map<String, Object> me() {
        LoginUser loginUser = UserContext.require();
        SysUser dbUser = sysUserService.getById(loginUser.getUserId());
        Map<String, Object> data = new HashMap<>();
        fillUserView(data, dbUser, loginUser.getRoleCode());
        return data;
    }

    public Map<String, Object> sendResetCode(String rawPhone, HttpServletRequest request) {
        String phone = ProfileRules.requirePhone(rawPhone);
        List<ResidentProfile> profiles = residentProfileMapper.listByPhone(phone);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("maskedPhone", PrivacyUtils.maskPhone(phone));
        data.put("expireSeconds", 300);
        if (profiles == null || profiles.isEmpty()) {
            queryLogService.recordEvent(request, "找回密码验证码", true, 200, "unknown");
            return data;
        }
        if (profiles.size() > 1) {
            throw new BizException("该手机号绑定了多个账号，请联系物业管理处");
        }
        ResidentProfile profile = profiles.get(0);
        SysUser user = sysUserService.getById(profile.getUserId());
        if (user == null || !Constants.roleIs(user.getRoleId(), Constants.ROLE_RESIDENT)) {
            queryLogService.recordEvent(request, "找回密码验证码", true, 200, "unknown");
            return data;
        }
        if (!Constants.on(user.getStatus())) {
            throw new BizException("账号已禁用，请联系物业管理处");
        }
        return smsCodeService.send(SmsScene.RESET_PASSWORD, phone, user.getId(), request);
    }

    @Transactional
    public void resetPasswordByPhone(String rawPhone, String code, String password, HttpServletRequest request) {
        String phone = ProfileRules.requirePhone(rawPhone);
        int codeLength = smsCodeService.codeLength();
        if (!StringUtils.hasText(code) || !code.trim().matches("^\\d{" + codeLength + "}$")) {
            throw new BizException("请输入 " + codeLength + " 位验证码");
        }
        ProfileRules.requireAccount("resetuser", password);
        Long userId = smsCodeService.verifyAlways(SmsScene.RESET_PASSWORD, phone, code.trim());
        SysUser user = sysUserService.getById(userId);
        if (user == null || !Constants.roleIs(user.getRoleId(), Constants.ROLE_RESIDENT)) {
            throw new BizException("账号不存在");
        }
        SysUser patch = new SysUser();
        patch.setId(userId);
        patch.setPassword(password);
        patch.setAuthVersion((user.getAuthVersion()==null?0:user.getAuthVersion())+1);
        sysUserService.updateById(patch);
        queryLogService.recordEvent(request, "找回密码重置", true, 200, user.getUsername());
    }

    /**
     * 验证码登录：手机号 + 验证码。验证码即凭证，校验成功立即消费。
     * 账号不存在时同样先消费验证码并返回统一提示，避免被用来枚举手机号。
     */
    public Map<String, Object> loginByCode(String rawPhone, String code, HttpServletRequest request) {
        String phone = ProfileRules.requirePhone(rawPhone);
        rateLimitService.assertLoginAllowed(phone);
        smsCodeService.verifyAlways(SmsScene.LOGIN, phone, code);
        List<ResidentProfile> profiles = residentProfileMapper.listByPhone(phone);
        if (profiles == null || profiles.isEmpty()) {
            rateLimitService.recordLoginFail(phone);
            queryLogService.recordEvent(request, "验证码登录失败", true, 401, "unknown");
            throw new BizException(401, "手机号或验证码不正确");
        }
        if (profiles.size() > 1) {
            throw new BizException("该手机号绑定了多个账号，请联系物业管理处");
        }
        SysUser user = sysUserService.getById(profiles.get(0).getUserId());
        if (user == null || !Constants.roleIs(user.getRoleId(), Constants.ROLE_RESIDENT)) {
            rateLimitService.recordLoginFail(phone);
            queryLogService.recordEvent(request, "验证码登录失败", true, 401, "unknown");
            throw new BizException(401, "手机号或验证码不正确");
        }
        if (!Constants.on(user.getStatus())) {
            throw new BizException(401, "账号已禁用");
        }
        rateLimitService.clearLoginFail(phone);
        return issueToken(user, request);
    }

    public Map<String, Object> issueToken(SysUser dbUser, HttpServletRequest request) {
        if (dbUser == null) {
            throw new BizException("账号不存在");
        }
        String roleCode = Constants.roleCode(dbUser.getRoleId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", jwtUtils.createToken(dbUser.getId(), roleCode, dbUser.getAuthVersion()));
        fillUserView(data, dbUser, roleCode);
        if (request != null) {
            queryLogService.recordEvent(request, "登录成功", true, 200, dbUser.getUsername());
        }
        return data;
    }

    public long propertyAccountCount() {
        return sysUserService.count(new LambdaQueryWrapper<SysUser>().eq(SysUser::getRoleId, Constants.ROLE_PROPERTY));
    }

    private void fillUserView(Map<String, Object> data, SysUser dbUser, String roleCode) {
        data.put("userId", dbUser.getId());
        data.put("username", dbUser.getUsername());
        data.put("realName", dbUser.getRealName());
        data.put("roleId", dbUser.getRoleId());
        data.put("roleCode", roleCode);
        boolean completed = true;
        boolean process = false;
        boolean editPage = false;
        if (Constants.ROLE_RESIDENT_CODE.equals(roleCode)) {
            ResidentProfile profile = residentProfileMapper.selectByUserId(dbUser.getId());
            completed = businessStore.count("SELECT COUNT(*) FROM house_membership m JOIN community_site c ON c.id=m.community_id JOIN house h ON h.id=m.house_id WHERE m.user_id=? AND m.status=1 AND c.status=1 AND h.status=1 AND (m.expires_at IS NULL OR m.expires_at>NOW())", dbUser.getId()) > 0;
        }
        if (Constants.ROLE_PROPERTY_CODE.equals(roleCode)) {
            PropertyGrant grant = propertyGrantMapper.selectByUserId(dbUser.getId());
            process = grant != null && Constants.on(grant.getCanProcessResident());
            editPage = grant != null && Constants.on(grant.getCanEditPage());
        }
        if (Constants.ROLE_SUPER_ADMIN_CODE.equals(roleCode)) {
            process = true;
            editPage = true;
        }
        data.put("profileCompleted", completed);
        data.put("wxBound", StringUtils.hasText(dbUser.getWxOpenid()));
        data.put("canProcessResident", process);
        data.put("canEditPage", editPage);
    }

    private void saveProfile(Long userId, RegisterRequest req, boolean completed) {
        if (req.getHouseId() == null) throw new BizException("请选择已建档房屋");
        Map<String,Object> selected = businessStore.one("SELECT h.* FROM house h JOIN community_site c ON c.id=h.community_id WHERE h.id=? AND h.status=1 AND c.status=1 AND h.address_key IS NOT NULL",req.getHouseId());
        House house = new House();
        house.setId(req.getHouseId());
        house.setUnit((String)selected.get("unit"));
        house.setRoomNum(req.getRoomNum());
        house.setArea(req.getArea());
        house.setStatus(1);
        ResidentProfile exist = residentProfileMapper.selectByUserId(userId);
        housingService.apply(userId,req.getHouseId(),req.getRelation()==null?"OWNER":req.getRelation(),null);
        ResidentProfile profile = exist == null ? new ResidentProfile() : exist;
        profile.setUserId(userId);
        profile.setHouseId(house.getId());
        profile.setBuildingOwner(req.getBuildingOwner());
        profile.setBuildingNo((String)selected.get("buildingNo"));
        profile.setUnit((String)selected.get("unit"));
        profile.setRoomNum((String)selected.get("roomNum"));
        profile.setPhone(req.getPhone());
        profile.setEmergencyPhone(req.getEmergencyPhone());
        profile.setEmail(req.getEmail());
        profile.setCheckInTime(req.getCheckInTime());
        profile.setArea((java.math.BigDecimal)selected.get("area"));
        profile.setOwnerName(req.getOwnerName());
        profile.setIdCard(req.getIdCard());
        profile.setProfileCompleted(0);
        if (profile.getModifyQuota() == null) {
            profile.setModifyQuota(0);
        }
        if (exist == null) {
            residentProfileMapper.insert(profile);
        } else {
            residentProfileMapper.updateById(profile);
        }
    }
}
