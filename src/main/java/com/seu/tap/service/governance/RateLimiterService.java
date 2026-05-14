package com.seu.tap.service.governance;

import com.seu.tap.entity.GovernorConfig;
import com.seu.tap.mapper.GovernorConfigMapper;
import com.seu.tap.mapper.ServiceMapper;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 限流器服务(对应论文 4.2.3 节,图 4-13)。
 * 基于令牌桶算法,limit-for-period / refresh-period 控制速率,
 * timeout 控制无 token 时的等待时间。
 */
@Slf4j
@Service
public class RateLimiterService {

    @Autowired private RateLimiterRegistry rateLimiterRegistry;
    @Autowired private ServiceMapper serviceMapper;
    @Autowired private GovernorConfigMapper governorConfigMapper;

    private final Map<Long, RateLimiter> rateLimiters = new ConcurrentHashMap<>();

    public RateLimiter getRateLimiter(Long serviceId) {
        return rateLimiters.computeIfAbsent(serviceId, this::createRateLimiter);
    }

    public <T> T executeWithRateLimiter(Long serviceId, Supplier<T> supplier) {
        RateLimiter rl = getRateLimiter(serviceId);
        // RateLimiter.decorateSupplier 是静态方法,不是实例方法(与 CircuitBreaker 不一致)
        return RateLimiter.decorateSupplier(rl, supplier).get();
    }

    public Map<String, Object> getRateLimiterStatus(Long serviceId) {
        RateLimiter rl = rateLimiters.get(serviceId);
        if (rl == null) return null;
        Map<String, Object> s = new HashMap<>();
        s.put("metrics", collectMetrics(rl));
        s.put("config", configSnapshot(serviceId));
        return s;
    }

    private Map<String, Object> collectMetrics(RateLimiter rl) {
        Map<String, Object> m = new HashMap<>();
        m.put("availablePermissions", rl.getMetrics().getAvailablePermissions());
        m.put("numberOfWaitingThreads", rl.getMetrics().getNumberOfWaitingThreads());
        return m;
    }

    private RateLimiter createRateLimiter(Long serviceId) {
        GovernorConfig gc = loadOrDefault(serviceId);
        RateLimiterConfig cfg = RateLimiterConfig.custom()
                .limitForPeriod(gc.getRlLimitForPeriod())
                .limitRefreshPeriod(Duration.ofMillis(gc.getRlRefreshPeriodMs()))
                .timeoutDuration(Duration.ofMillis(gc.getRlTimeoutMs()))
                .build();
        RateLimiter rl = rateLimiterRegistry.rateLimiter("svc-" + serviceId, cfg);
        log.info("[RL] created RateLimiter for service {} limit={}/period={}ms",
                serviceId, gc.getRlLimitForPeriod(), gc.getRlRefreshPeriodMs());
        return rl;
    }

    private Map<String, Object> configSnapshot(Long serviceId) {
        GovernorConfig gc = loadOrDefault(serviceId);
        Map<String, Object> m = new HashMap<>();
        m.put("enabled", gc.getRlEnabled() == 1);
        m.put("limitForPeriod", gc.getRlLimitForPeriod());
        m.put("refreshPeriodMs", gc.getRlRefreshPeriodMs());
        m.put("timeoutMs", gc.getRlTimeoutMs());
        return m;
    }

    private GovernorConfig loadOrDefault(Long serviceId) {
        GovernorConfig gc = governorConfigMapper.selectByServiceId(serviceId);
        if (gc == null) { gc = new GovernorConfig(); gc.setServiceId(serviceId); }
        return gc;
    }

    public void refresh(Long serviceId) {
        rateLimiters.remove(serviceId);
        log.info("[RL] refreshed for service {}", serviceId);
    }
}
