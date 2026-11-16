package com.community.service;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.common.Authz;
import com.community.common.BizException;
import com.community.common.Constants;
import com.community.common.ResidentViews;
import com.community.common.UserContext;
import com.community.dto.WxBindRequest;
import com.community.dto.WxLoginRequest;
import com.community.dto.WxRegisterRequest;
import com.community.entity.Complaint;
import com.community.entity.FeeBill;
import com.community.entity.Notice;
import com.community.entity.Repair;
import com.community.entity.ResidentProfile;
import com.community.entity.SysUser;
import com.community.mapper.ResidentProfileMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@DS("resident")
public class MpAppService {

    @Resource
    private WeChatService weChatService;
    @Resource
    private WxSessionService wxSessionService;
    @Resource
    private SysUserService sysUserService;
    @Resource
    private AuthService authService;
    @Resource
    private AppSchemaService appSchemaService;
    @Resource
    private PageConfigService pageConfigService;
    @Resource
    private ResidentProfileMapper residentProfileMapper;
    @Resource
    private FeeBillService feeBillService;
    @Resource
    private RepairService repairService;
    @Resource
    private ComplaintService complaintService;
    @Resource
    private NoticeService noticeService;
    @Resource private HousingService housing;
    @Resource private NoticeBusinessService noticeBusiness;

    public Map<String, Object> wxLogin(WxLoginRequest req, HttpServletRequest request) {
        WeChatService.WxIdentity wx = weChatService.code2Session(
                req == null ? null : req.getCode(),
                req == null ? null : req.getOpenid());
        SysUser user = sysUserService.getUserByWxOpenid(wx.openid);
        if (user != null) {
            if (!Constants.roleIs(user.getRoleId(), Constants.ROLE_RESIDENT)) {
                throw new BizException("该微信未绑定住户账号");
            }
            if (!Constants.on(user.getStatus())) {
                throw new BizException(401, "账号已禁用");
            }
            Map<String, Object> data = authService.issueToken(user, request);
            data.put("bound", true);
            data.put("needBind", false);
            return data;
        }
        String sessionId = wxSessionService.put(wx);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bound", false);
        data.put("needBind", true);
        data.put("sessionId", sessionId);
        data.put("expireSeconds", 600);
        return data;
    }

    public Map<String, Object> wxBind(WxBindRequest req, HttpServletRequest request) {
        if (req == null || !StringUtils.hasText(req.getUsername()) || !StringUtils.hasText(req.getPassword())) {
            throw new BizException("请输入住户账号和密码完成绑定");
        }
        WeChatService.WxIdentity wx = wxSessionService.require(req.getSessionId());
        Map<String, Object> data = authService.login(req.getUsername(), req.getPassword(), request, Constants.ROLE_RESIDENT);
        SysUser user = sysUserService.getUserByUsername(req.getUsername().trim());
        attachOpenid(user, wx.openid);
        wxSessionService.remove(req.getSessionId());
        data.put("bound", true);
        data.put("wxBound", true);
        return data;
    }

    @Transactional
    public Map<String, Object> wxRegister(WxRegisterRequest req, HttpServletRequest request) {
        if (req == null) {
            throw new BizException("请填写注册信息");
        }
        WeChatService.WxIdentity wx = wxSessionService.require(req.getSessionId());
        authService.register(req);
        SysUser user = sysUserService.getUserByUsername(req.getUsername().trim());
        attachOpenid(user, wx.openid);
        wxSessionService.remove(req.getSessionId());
        Map<String, Object> data = authService.issueToken(sysUserService.getById(user.getId()), request);
        data.put("bound", true);
        data.put("needBind", false);
        return data;
    }

    public Map<String, Object> home() {
        Authz.requireResident();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("site", pageConfigService.site());
        data.put("user", authService.me());
        data.put("menus", appSchemaService.residentMenus());
        data.put("tabs", appSchemaService.mpTabs());
        data.put("dicts", appSchemaService.dicts());
        ResidentProfile profile = residentProfileMapper.selectByUserId(UserContext.userId());
        boolean completed = profile != null && com.community.common.CommunityScope.houseId()!=null;
        if(completed) profile=housing.currentProfile(profile);
        data.put("profileCompleted", completed);
        data.put("profile", completed ? ResidentViews.selfRow(profile) : null);
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("unpaidBills", 0);
        stats.put("pendingRepairs", 0);
        stats.put("pendingComplaints", 0);
        if (completed && profile.getHouseId() != null) {
            stats.put("unpaidBills", feeBillService.count(new LambdaQueryWrapper<FeeBill>()
                    .eq(FeeBill::getHouseId, profile.getHouseId())
                    .eq(FeeBill::getPayStatus, Constants.PAY_UNPAID)));
            stats.put("pendingRepairs", repairService.count(new LambdaQueryWrapper<Repair>()
                    .eq(Repair::getUserId, UserContext.userId())
                    .ne(Repair::getStatus, Constants.STATUS_DONE)));
            stats.put("pendingComplaints", complaintService.count(new LambdaQueryWrapper<Complaint>()
                    .eq(Complaint::getUserId, UserContext.userId())
                    .ne(Complaint::getStatus, Constants.STATUS_DONE)));
        }
        data.put("stats", stats);
        List<Map<String,Object>> notices = completed ? noticeBusiness.list(true) : List.of();

        data.put("notices", notices);
        return data;
    }

    private void attachOpenid(SysUser user, String openid) {
        if (user == null || user.getId() == null) {
            throw new BizException("账号不存在");
        }
        SysUser occupied = sysUserService.getUserByWxOpenid(openid);
        if (occupied != null && !occupied.getId().equals(user.getId())) {
            throw new BizException("该微信已绑定其他账号");
        }
        SysUser patch = new SysUser();
        patch.setId(user.getId());
        patch.setWxOpenid(openid);
        sysUserService.updateById(patch);
        user.setWxOpenid(openid);
    }
}
