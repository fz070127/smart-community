package com.community.controller;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.community.common.Authz;
import com.community.common.BizException;
import com.community.common.Constants;
import com.community.common.Result;
import com.community.common.UserContext;
import com.community.entity.Complaint;
import com.community.entity.FeeBill;
import com.community.entity.Repair;
import com.community.entity.ResidentProfile;
import com.community.service.ComplaintService;
import com.community.service.FeeBillService;
import com.community.service.PropertyStatsService;
import com.community.service.RepairService;
import com.community.service.ResidentProfileService;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/property")
@DS("resident")
public class PropertyResidentController {

    @Resource
    private ResidentProfileService residentProfileService;
    @Resource
    private RepairService repairService;
    @Resource
    private ComplaintService complaintService;
    @Resource
    private FeeBillService feeBillService;
    @Resource
    private PropertyStatsService propertyStatsService;
    @Resource private com.community.service.WorkOrderService work;
    @Resource private com.community.service.BillingService billing;

    @GetMapping("/stats")
    public Result<?> stats() {
        Authz.requireProperty();
        return Result.success(propertyStatsService.overview());
    }

    @GetMapping("/residents")
    public Result<?> residents() {
        Authz.requireViewResident();
        return Result.success(residentProfileService.listPropertyRows(false));
    }

    @GetMapping("/residents/{userId}")
    public Result<?> residentDetail(@PathVariable Long userId) {
        Authz.requireViewResident();
        return Result.success(residentProfileService.propertyDetail(userId));
    }

    @GetMapping("/repairs")
    public Result<?> repairs() {
        Authz.requireHandleWork();
        List<Repair> list = repairService.list(new LambdaQueryWrapper<Repair>().orderByDesc(Repair::getCreateTime));
        residentProfileService.enrichNames(list, Repair::getUserId, Repair::setResidentName, Repair::setHouseLabel);
        return Result.success(list);
    }

    @PutMapping("/repairs/{id}/handle")
    public Result<?> handleRepair(@PathVariable Long id,@RequestBody Map<String,Object> body) { work.handle("repair",id,body); return Result.success("处理记录已保存"); }

    @GetMapping("/complaints")
    public Result<?> complaints() {
        Authz.requireHandleWork();
        List<Complaint> list = complaintService.list(new LambdaQueryWrapper<Complaint>().orderByDesc(Complaint::getCreateTime));
        residentProfileService.enrichNames(list, Complaint::getUserId, Complaint::setResidentName, Complaint::setHouseLabel);
        return Result.success(list);
    }

    @PutMapping("/complaints/{id}/handle")
    public Result<?> handleComplaint(@PathVariable Long id,@RequestBody Map<String,Object> body) { work.handle("complaint",id,body); return Result.success("处理记录已保存"); }

    @GetMapping("/bills")
    public Result<?> bills() {
        billing.chargePermission();
        List<FeeBill> list = feeBillService.list(new LambdaQueryWrapper<FeeBill>().orderByDesc(FeeBill::getCreateTime));
        Set<Long> houseIds = list.stream().map(FeeBill::getHouseId).filter(id -> id != null).collect(Collectors.toSet());
        Map<Long, ResidentProfile> byHouse = residentProfileService.mapByHouseIds(houseIds);
        for (FeeBill bill : list) {
            ResidentProfile profile = bill.getHouseId() == null ? null : byHouse.get(bill.getHouseId());
            if (profile != null) {
                bill.setOwnerName(profile.getOwnerName());
                bill.setHouseLabel(profile.houseLabel());
            }
        }
        return Result.success(list);
    }

    @PostMapping("/bills")
    public Result<?> addBill(@RequestBody Map<String,Object> body) { return Result.success(billing.single(body)); }
}
