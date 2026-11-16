package com.community.controller;

import com.community.common.Result;
import com.community.service.AppSchemaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.annotation.Resource;
import java.util.Map;

@RestController
@RequestMapping("/api/front")
@Tag(name = "前端接入")
public class FrontMetaController {

    @Resource
    private AppSchemaService appSchemaService;

    @GetMapping("/meta")
    @Operation(summary = "前端接入说明与全部接口清单，无需登录")
    public Result<Map<String, Object>> meta() {
        return Result.success(appSchemaService.frontMeta());
    }

    @GetMapping("/schema")
    @Operation(summary = "按系统获取菜单和表单结构，无需登录。scope=admin|property|resident")
    public Result<Map<String, Object>> schema(@RequestParam(defaultValue = "resident") String scope) {
        String role = scope == null ? "resident" : scope.trim().toLowerCase();
        if (!role.equals("admin") && !role.equals("property") && !role.equals("resident")) {
            role = "resident";
        }
        return Result.success(appSchemaService.schema(role));
    }
}
