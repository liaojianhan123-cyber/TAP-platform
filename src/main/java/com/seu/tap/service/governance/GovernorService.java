package com.seu.tap.service.governance;

import com.seu.tap.entity.GovernorConfig;
import com.seu.tap.mapper.GovernorConfigMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 统一治理门面(对应论文 4.2.1 节)。
 *
 * 把三大治理组件用"装饰器叠加"的方式串起来:
 *   外层: CircuitBreaker
 *   中层: RateLimiter
 *   内层: Retry
 *   核心: 用户业务 Supplier
 *
 * 调用顺序的设计意图:
 *  - 熔断器在最外层 -> 整个链路被熔断时直接快速失败,不浪费令牌、不重试
 *  - 限流器在中间 -> 控制并发量,避免重试风暴打垮自己
 *  - 重试在最内层 -> 只针对真实失败做重试,不会被熔断/限流误伤
 */
@Slf4j
@Service
public class GovernorService {

    @Autowired private CircuitBreakerService circuitBreakerService;
    @Autowired private RateLimiterService rateLimiterService;
    @Autowired private RetryService retryService;
    @Autowired private GovernorConfigMapper governorConfigMapper;

    /** 用熔断 + 限流 + 重试三层装饰执行业务 */
    public <T> T execute(Long serviceId, Supplier<T> business) {
        GovernorConfig gc = loadOrDefault(serviceId);

        Supplier<T> decorated = business;
        // 内层:重试
        if (gc.getRtEnabled() != null && gc.getRtEnabled() == 1) {
            final Supplier<T> inner = decorated;
            decorated = () -> retryService.executeWithRetry(serviceId, inner);
        }
        // 中层:限流
        if (gc.getRlEnabled() != null && gc.getRlEnabled() == 1) {
            final Supplier<T> mid = decorated;
            decorated = () -> rateLimiterService.executeWithRateLimiter(serviceId, mid);
        }
        // 外层:熔断
        if (gc.getCbEnabled() != null && gc.getCbEnabled() == 1) {
            final Supplier<T> outer = decorated;
            decorated = () -> circuitBreakerService.executeWithCircuitBreaker(serviceId, outer);
        }
        return decorated.get();
    }

    /** 聚合所有治理组件状态,便于 UI 仪表盘展示 */
    public Map<String, Object> getStatus(Long serviceId) {
        Map<String, Object> m = new HashMap<>();
        m.put("circuitBreaker", circuitBreakerService.getCircuitBreakerStatus(serviceId));
        m.put("rateLimiter",    rateLimiterService.getRateLimiterStatus(serviceId));
        m.put("retry",          retryService.getRetryStatus(serviceId));
        return m;
    }

    public GovernorConfig getConfig(Long serviceId) {
        return loadOrDefault(serviceId);
    }

    /** 保存/更新治理配置,并刷新三大组件 */
    public GovernorConfig saveConfig(GovernorConfig cfg) {
        GovernorConfig exist = governorConfigMapper.selectByServiceId(cfg.getServiceId());
        if (exist == null) {
            governorConfigMapper.insert(cfg);
        } else {
            cfg.setId(exist.getId());
            governorConfigMapper.updateById(cfg);
        }
        // 配置变更后,清缓存,下次调用会用新参数重建
        circuitBreakerService.refresh(cfg.getServiceId());
        rateLimiterService.refresh(cfg.getServiceId());
        retryService.refresh(cfg.getServiceId());
        log.info("[Governor] config refreshed for service {}", cfg.getServiceId());
        return cfg;
    }

    private GovernorConfig loadOrDefault(Long serviceId) {
        GovernorConfig gc = governorConfigMapper.selectByServiceId(serviceId);
        if (gc == null) { gc = new GovernorConfig(); gc.setServiceId(serviceId); }
        return gc;
    }
}
