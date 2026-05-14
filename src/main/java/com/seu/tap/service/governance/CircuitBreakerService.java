package com.seu.tap.service.governance;

import com.seu.tap.common.exception.ServiceNotFoundException;
import com.seu.tap.entity.GovernorConfig;
import com.seu.tap.entity.TapService;
import com.seu.tap.mapper.GovernorConfigMapper;
import com.seu.tap.mapper.ServiceMapper;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 熔断器服务(对应论文 4.2.2 节,图 4-10)。
 *
 * 关键设计:
 *  - 每个 serviceId 一个独立的 CircuitBreaker 实例
 *  - ConcurrentHashMap.computeIfAbsent 实现线程安全的延迟加载
 *  - 配置来自 governor_config 表,可动态调整
 */
@Slf4j
@Service
public class CircuitBreakerService {

    @Autowired private CircuitBreakerRegistry circuitBreakerRegistry;
    @Autowired private ServiceMapper serviceMapper;
    @Autowired private GovernorConfigMapper governorConfigMapper;

    private final Map<Long, CircuitBreaker> circuitBreakers = new ConcurrentHashMap<>();

    public CircuitBreaker getCircuitBreaker(Long serviceId) {
        return circuitBreakers.computeIfAbsent(serviceId, this::createCircuitBreaker);
    }

    /** 用熔断器装饰业务逻辑 */
    public <T> T executeWithCircuitBreaker(Long serviceId, Supplier<T> supplier) {
        CircuitBreaker cb = getCircuitBreaker(serviceId);
        return cb.decorateSupplier(supplier).get();
    }

    public Map<String, Object> getCircuitBreakerStatus(Long serviceId) {
        CircuitBreaker cb = circuitBreakers.get(serviceId);
        if (cb == null) return null;

        Map<String, Object> status = new HashMap<>();
        status.put("state", cb.getState().name());
        status.put("metrics", collectMetrics(cb));
        status.put("config", getConfigSnapshot(serviceId));
        return status;
    }

    private Map<String, Object> collectMetrics(CircuitBreaker cb) {
        CircuitBreaker.Metrics m = cb.getMetrics();
        Map<String, Object> out = new HashMap<>();
        out.put("failureRate", m.getFailureRate());
        out.put("slowCallRate", m.getSlowCallRate());
        out.put("numberOfSuccessfulCalls", m.getNumberOfSuccessfulCalls());
        out.put("numberOfFailedCalls", m.getNumberOfFailedCalls());
        out.put("numberOfSlowCalls", m.getNumberOfSlowCalls());
        out.put("numberOfNotPermittedCalls", m.getNumberOfNotPermittedCalls());
        return out;
    }

    private CircuitBreaker createCircuitBreaker(Long serviceId) {
        TapService service = serviceMapper.selectById(serviceId);
        if (service == null) throw new ServiceNotFoundException("Service not found: " + serviceId);

        GovernorConfig gc = loadOrDefault(serviceId);
        CircuitBreakerConfig cfg = CircuitBreakerConfig.custom()
                .failureRateThreshold(gc.getCbThreshold())
                .slidingWindowSize(gc.getCbWindowSize())
                .waitDurationInOpenState(Duration.ofMillis(gc.getCbRecoveryTimeMs()))
                .permittedNumberOfCallsInHalfOpenState(gc.getCbPermittedCalls())
                .build();

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("svc-" + serviceId, cfg);
        cb.getEventPublisher().onStateTransition(evt ->
                log.info("[CB] service {} state transition: {} -> {}",
                        serviceId, evt.getStateTransition().getFromState(),
                        evt.getStateTransition().getToState()));
        return cb;
    }

    private Map<String, Object> getConfigSnapshot(Long serviceId) {
        GovernorConfig gc = loadOrDefault(serviceId);
        Map<String, Object> m = new HashMap<>();
        m.put("enabled", gc.getCbEnabled() == 1);
        m.put("threshold", gc.getCbThreshold());
        m.put("windowSize", gc.getCbWindowSize());
        m.put("recoveryTimeMs", gc.getCbRecoveryTimeMs());
        m.put("permittedCalls", gc.getCbPermittedCalls());
        return m;
    }

    private GovernorConfig loadOrDefault(Long serviceId) {
        GovernorConfig gc = governorConfigMapper.selectByServiceId(serviceId);
        if (gc == null) {
            gc = new GovernorConfig();
            gc.setServiceId(serviceId);
        }
        return gc;
    }

    /** 配置变更后强制重建,使新配置立刻生效 */
    public void refresh(Long serviceId) {
        CircuitBreaker old = circuitBreakers.remove(serviceId);
        if (old != null) log.info("[CB] refreshed circuit breaker for service {}", serviceId);
    }
}
