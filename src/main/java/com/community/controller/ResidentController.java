package com.community.controller;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.common.Authz;
import com.community.common.BizException;
import com.community.common.Constants;
import com.community.common.ResidentAccess;
import com.community.common.ResidentViews;
import com.community.common.Result;
import com.community.common.UserContext;
import com.community.dto.RegisterRequest;
import com.community.entity.Complaint;
import com.community.entity.FeeBill;
import com.community.entity.Notice;
import com.community.entity.Repair;
import com.community.entity.ResidentProfile;
import com.community.mapper.ResidentProfileMapper;
import com.community.service.AuthService;
import com.community.service.ComplaintService;
import com.community.service.FeeBillService;
import com.community.service.MpAppService;
import com.community.service.NoticeService;
import com.community.service.RepairService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/resident")
@DS("resident")
@Tag(name = "住户服务")
public class ResidentController {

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
    @Resource
    private AuthService authService;
    @Resource
    private MpAppService mpAppService;
    @Resource private com.community.service.HousingService housing;
    @Resource private com.community.service.BillingService billing;
    @Resource private com.community.service.WorkOrderService work;
    @Resource private com.community.service.NoticeBusinessService noticeBusiness;

    @GetMapping("/home")
    @Operation(summary = "首页聚合数据，需登录")
    public Result<?> home() {
        return Result.success(mpAppService.home());
    }

    @GetMapping("/me")
    public Result<?> me() {
        Authz.requireResident();
        return Result.success(authService.me());
    }

    @PostMapping("/complete-profile")
    public Result<?> complete(@RequestBody RegisterRequest req) {
        Authz.requireResident();
        authService.completeProfile(req);
        return Result.success("资料已完善");
    }

    @GetMapping("/profile")
    public Result<?> profile() {
        return Result.success(ResidentViews.selfRow(housing.currentProfile(requireProfile())));
    }

    @PutMapping("/profile")
    public Result<?> updateProfile(@RequestBody RegisterRequest req) {
        Authz.requireResident();
        int left = authService.updateLockedProfile(req);
        return Result.success("修改成功，剩余次数 " + left);
    }

    @GetMapping("/bills")
    public Result<?> bills(@RequestParam(required = false) Integer payStatus,
                           @RequestParam(required = false) String keyword) {
        ResidentProfile profile = requireProfile();
        LambdaQueryWrapper<FeeBill> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(FeeBill::getHouseId, profile.getHouseId());
        if (payStatus != null) {
            wrapper.eq(FeeBill::getPayStatus, payStatus);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like(FeeBill::getFeeType, keyword);
        }
        wrapper.orderByDesc(FeeBill::getCreateTime);
        return Result.success(feeBillService.list(wrapper));
    }

    @PutMapping("/bills/{id}/pay")
    public Result<?> pay(@PathVariable Long id) { return Result.success(billing.pay(id)); }

    @GetMapping("/repairs")
    public Result<?> repairs() {
        Authz.requireResident();
        Long userId = UserContext.userId();
        List<Repair> list = repairService.list(new LambdaQueryWrapper<Repair>()
                .eq(Repair::getUserId, userId)
                .eq(Repair::getHouseId, com.community.common.CommunityScope.requireHouse())
                .orderByDesc(Repair::getCreateTime));
        return Result.success(list);
    }

    @PostMapping("/repairs")
    public Result<?> addRepair(@RequestBody Map<String,Object> body) { return Result.success(work.create("repair",body)); }

    @GetMapping("/repairs/{id}")
    public Result<?> repairDetail(@PathVariable Long id) {
        return Result.success(requireOwnRepair(id));
    }

    @PutMapping("/repairs/{id}/evaluate")
    public Result<?> evaluateRepair(@PathVariable Long id, @RequestBody Map<String, String> body) {
        Repair repair = requireOwnRepair(id);
        if (!Constants.is(repair.getStatus(), Constants.STATUS_DONE)) {
            throw new BizException("完成后才能评价");
        }
        if (StringUtils.hasText(repair.getEvaluate())) {
            throw new BizException("已评价");
        }
        String score = body.get("evaluate");
        if (score == null || !score.matches("[1-5]")) {
            throw new BizException("请选择 1 至 5 分");
        }
        repair.setEvaluate(score);
        Repair patch = new Repair(); patch.setEvaluate(score);
        boolean changed=repairService.update(patch,new LambdaQueryWrapper<Repair>()
                .eq(Repair::getId,id).eq(Repair::getUserId,UserContext.userId())
                .eq(Repair::getHouseId,com.community.common.CommunityScope.requireHouse())
                .eq(Repair::getStatus,Constants.STATUS_DONE)
                .and(w->w.isNull(Repair::getEvaluate).or().eq(Repair::getEvaluate,"")));
        if(!changed) throw new BizException("已评价或状态已变化，请刷新");
        return Result.success("评价已提交");
    }

    @GetMapping("/complaints")
    public Result<?> complaints() {
        Authz.requireResident();
        return Result.success(complaintService.list(new LambdaQueryWrapper<Complaint>()
                .eq(Complaint::getUserId, UserContext.userId())
                .eq(Complaint::getHouseId, com.community.common.CommunityScope.requireHouse())
                .orderByDesc(Complaint::getCreateTime)));
    }

    @PostMapping("/complaints")
    public Result<?> addComplaint(@RequestBody Map<String,Object> body) { return Result.success(work.create("complaint",body)); }

    @GetMapping("/notices")
    public Result<?> notices() { return Result.success(noticeBusiness.list(true)); }

    private Repair requireOwnRepair(Long id) {
        Repair repair = repairService.getById(id);
        if (repair == null || !UserContext.userId().equals(repair.getUserId()) || !Long.valueOf(com.community.common.CommunityScope.requireHouse()).equals(repair.getHouseId())) {
            throw new BizException("报修不存在");
        }
        return repair;
    }

    private ResidentProfile requireProfile() {
        return ResidentAccess.requireCompleted(residentProfileMapper);
    }
}
