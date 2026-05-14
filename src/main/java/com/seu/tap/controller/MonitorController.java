package com.seu.tap.controller;

import com.seu.tap.common.Result;
import com.seu.tap.entity.ServiceLog;
import com.seu.tap.entity.ServiceMetrics;
import com.seu.tap.mapper.LogMapper;
import com.seu.tap.mapper.MetricsMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 监控仪表盘 REST API(对应论文 4.3 节,需求表 4)。
 */
@RestController
@RequestMapping("/api/monitor")
public class MonitorController {

    @Autowired private MetricsMapper metricsMapper;
    @Autowired private LogMapper logMapper;

    /** 拿最近 N 条性能指标,绘制时间序列图 */
    @GetMapping("/{serviceId}/metrics")
    public Result<List<ServiceMetrics>> metrics(@PathVariable Long serviceId,
                                                @RequestParam(defaultValue = "60") int limit) {
        return Result.ok(metricsMapper.selectByService(serviceId, limit));
    }

    /** 拿最近 N 条日志 */
    @GetMapping("/{serviceId}/logs")
    public Result<List<ServiceLog>> logs(@PathVariable Long serviceId,
                                         @RequestParam(defaultValue = "100") int limit) {
        return Result.ok(logMapper.selectByService(serviceId, limit));
    }
}
