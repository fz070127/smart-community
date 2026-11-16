package com.community.controller;
import com.community.common.Result;
import com.community.service.HousingService;
import org.springframework.web.bind.annotation.*;
import javax.annotation.Resource;
@RestController
public class ResidentCatalogController {
    @Resource private HousingService housing;
    @GetMapping("/api/resident/catalog") public Result<?> catalog(){return Result.success(housing.catalog());}
}
