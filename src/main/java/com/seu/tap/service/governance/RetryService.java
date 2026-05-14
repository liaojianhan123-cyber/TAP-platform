package com.seu.tap.service.governance;

import com.seu.tap.entity.GovernorConfig;
import com.seu.tap.mapper.GovernorConfigMapper;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * 重试服务(对应论文 4.2.4 节,图 4-16)。
 *
 * 支持三种退避策略:
 *  - 固定间隔(默认)
 *  - 线性递增(IntervalFunction.of(initial, attempt -> initial * attempt))
 *  - 指数退避(IntervalFunction.ofExponentialBackoff)
 */
@Slf4j
@Service
public class RetryService {

    @Autowired private RetryRegistry retryRegistry;
    @Autowired private GovernorConfigMapper governorConfigMapper;

    private final Map<Long, Retry> retries = new ConcurrentHashMap<>();

    public Retry getRetry(Long serviceId) {
        return retries.computeIfAbsent(serviceId, this::createRetry);
    }

    public <T> T executeWithRetry(Long serviceId, Supplier<T> supplier) {
        // 注意:重试这里直接 executeSupplier,以便完全接管执行流程(异常+计数)
        return getRetry(serviceId).executeSupplier(supplier);
    }

    public Map<String, Object> getRetryStatus(Long serviceId) {
        Retry r = retries.get(serviceId);
        if (r == null) return null;
        Map<String, Object> s = new HashMap<>();
        s.put("metrics", collectMetrics(r));
        s.put("config", configSnapshot(serviceId));
        return s;
    }

    private Map<String, Object> collectMetrics(Retry r) {
        Retry.Metrics m = r.getMetrics();
        Map<String, Object> out = new HashMap<>();
        out.put("numberOfSuccessfulCallsWithoutRetryAttempt", m.getNumberOfSuccessfulCallsWithoutRetryAttempt());
        out.put("numberOfSuccessfulCallsWithRetryAttempt", m.getNumberOfSuccessfulCallsWithRetryAttempt());
        out.put("numberOfFailedCallsWithoutRetryAttempt", m.getNumberOfFailedCallsWithoutRetryAttempt());
        out.put("numberOfFailedCallsWithRetryAttempt", m.getNumberOfFailedCallsWithRetryAttempt());
        return out;
    }

    private Retry createRetry(Long serviceId) {
        GovernorConfig gc = loadOrDefault(serviceId);

        RetryConfig.Builder<Object> b = RetryConfig.custom()
                .maxAttempts(gc.getRtMaxAttempts())
                .waitDuration(Duration.ofMillis(gc.getRtWaitMs()))
                .retryOnException(throwable -> !(throwable instanceof IllegalArgumentException));

        if (gc.getRtExponentialBackoff() != null && gc.getRtExponentialBackoff() == 1) {
            b.intervalFunction(io.github.resilience4j.core.IntervalFunction.ofExponentialBackoff(
                    gc.getRtWaitMs(),
                    gc.getRtBackoffMultiplier()));
        }

        Retry retry = retryRegistry.retry("svc-" + serviceId, b.build());
        retry.getEventPublisher().onRetry(evt ->
                log.warn("[Retry] service {} attempt#{}, last err={}",
                        serviceId, evt.getNumberOfRetryAttempts(),
                        evt.getLastThrowable() == null ? "n/a" : evt.getLastThrowable().getMessage()));
        return retry;
    }

    private Map<String, Object> configSnapshot(Long serviceId) {
        GovernorConfig gc = loadOrDefault(serviceId);
        Map<String, Object> m = new HashMap<>();
        m.put("enabled", gc.getRtEnabled() == 1);
        m.put("maxAttempts", gc.getRtMaxAttempts());
        m.put("waitMs", gc.getRtWaitMs());
        m.put("exponentialBackoff", gc.getRtExponentialBackoff() == 1);
        m.put("backoffMultiplier", gc.getRtBackoffMultiplier());
        return m;
    }

    private GovernorConfig loadOrDefault(Long serviceId) {
        GovernorConfig gc = governorConfigMapper.selectByServiceId(serviceId);
        if (gc == null) { gc = new GovernorConfig(); gc.setServiceId(serviceId); }
        return gc;
    }

    public void refresh(Long serviceId) {
        retries.remove(serviceId);
        log.info("[Retry] refreshed for service {}", serviceId);
    }
}
