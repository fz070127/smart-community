package com.community.controller;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.community.common.Authz;
import com.community.common.Result;
import com.community.service.ResidentProfileService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@DS("resident")
public class AdminResidentController {

    @Resource
    private ResidentProfileService residentProfileService;

    @GetMapping("/residents")
    public Result<?> residents() {
        Authz.requireAdmin();
        return Result.success(residentProfileService.listAdminRows());
    }

    @PutMapping("/residents/{userId}/quota")
    public Result<?> quota(@PathVariable Long userId, @RequestBody Map<String, Integer> body) {
        Authz.requireAdmin();
        residentProfileService.updateQuota(userId, body.get("modifyQuota"));
        return Result.success("修改次数已更新");
    }
}
