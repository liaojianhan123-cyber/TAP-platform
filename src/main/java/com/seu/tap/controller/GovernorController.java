package com.seu.tap.controller;

import com.seu.tap.common.Result;
import com.seu.tap.entity.GovernorConfig;
import com.seu.tap.service.governance.GovernorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 服务治理 REST API(对应论文 4.2 节)。
 */
@RestController
@RequestMapping("/api/governor")
public class GovernorController {

    @Autowired private GovernorService governorService;

    @GetMapping("/{serviceId}/config")
    public Result<GovernorConfig> getConfig(@PathVariable Long serviceId) {
        return Result.ok(governorService.getConfig(serviceId));
    }

    @PostMapping("/config")
    public Result<GovernorConfig> saveConfig(@RequestBody GovernorConfig config) {
        return Result.ok(governorService.saveConfig(config));
    }

    /** 治理仪表盘:CB + RL + Retry 实时状态 */
    @GetMapping("/{serviceId}/status")
    public Result<Map<String, Object>> status(@PathVariable Long serviceId) {
        return Result.ok(governorService.getStatus(serviceId));
    }
}
