package com.community.controller;

import com.community.common.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import javax.annotation.Resource;
import org.springframework.http.ResponseEntity;
import com.community.config.ApplicationReadiness;

@RestController
public class HealthController {
    @Resource private ApplicationReadiness readiness;

    @GetMapping("/api/health")
    public ResponseEntity<Result<Map<String, Object>>> health() {
        return ResponseEntity.status(readiness.isReady()?200:503).body(Result.success(Map.of("ok", readiness.isReady(), "service", "smart-community")));
    }
}
