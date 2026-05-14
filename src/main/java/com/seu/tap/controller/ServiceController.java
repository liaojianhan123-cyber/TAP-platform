package com.seu.tap.controller;

import com.seu.tap.common.Result;
import com.seu.tap.entity.TapService;
import com.seu.tap.mapper.ServiceMapper;
import com.seu.tap.service.ServiceConsumerService;
import com.seu.tap.service.ServiceRegistryService;
import com.seu.tap.service.governance.GovernorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 微服务管理 REST API(对应论文 4.1 节)。
 */
@RestController
@RequestMapping("/api/services")
public class ServiceController {

    @Autowired private ServiceMapper serviceMapper;
    @Autowired private ServiceRegistryService registryService;
    @Autowired private ServiceConsumerService consumerService;
    @Autowired private GovernorService governorService;

    @GetMapping
    public Result<List<TapService>> list() {
        return Result.ok(serviceMapper.selectList(null));
    }

    @GetMapping("/{id}")
    public Result<TapService> get(@PathVariable Long id) {
        return Result.ok(serviceMapper.selectById(id));
    }

    @PostMapping("/{id}/register")
    public Result<TapService> register(@PathVariable Long id) {
        return Result.ok(registryService.registerService(id));
    }

    @PostMapping("/{id}/unregister")
    public Result<TapService> unregister(@PathVariable Long id) {
        return Result.ok(registryService.unregisterService(id));
    }

    /**
     * 真实的 Dubbo RPC 调用 + 三层治理装饰(熔断/限流/重试)。
     * 内层 lambda 会通过 Dubbo InJVM 代理实际调用 provider 的 run()。
     */
    @PostMapping("/{id}/invoke")
    public Result<Map<String, Object>> invoke(@PathVariable Long id) {
        long startNs = System.nanoTime();
        String result;
        boolean ok = true;
        String err = null;
        try {
            result = governorService.execute(id, () -> consumerService.invokeRun(id));
        } catch (Exception e) {
            ok = false;
            result = null;
            err = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        long costMs = (System.nanoTime() - startNs) / 1_000_000;

        Map<String, Object> resp = new HashMap<>();
        resp.put("ok", ok);
        resp.put("result", result);
        resp.put("error", err);
        resp.put("costMs", costMs);
        return Result.ok(resp);
    }

    /**
     * 批量调用(用于前端"压测"按钮),返回成功/失败/被限流/被熔断的统计。
     */
    @PostMapping("/{id}/invoke-batch")
    public Result<Map<String, Object>> invokeBatch(@PathVariable Long id,
                                                   @RequestParam(defaultValue = "20") int count) {
        int success = 0, fail = 0, rejected = 0;
        long totalMs = 0L;
        for (int i = 0; i < count; i++) {
            long t0 = System.nanoTime();
            try {
                governorService.execute(id, () -> consumerService.invokeRun(id));
                success++;
            } catch (Exception e) {
                String msg = String.valueOf(e.getMessage());
                if (msg.contains("RateLimiter") || msg.contains("CircuitBreaker")) {
                    rejected++;
                } else {
                    fail++;
                }
            }
            totalMs += (System.nanoTime() - t0) / 1_000_000;
        }
        Map<String, Object> resp = new HashMap<>();
        resp.put("total", count);
        resp.put("success", success);
        resp.put("fail", fail);
        resp.put("rejected", rejected);
        resp.put("avgMs", totalMs * 1.0 / count);
        return Result.ok(resp);
    }
}
