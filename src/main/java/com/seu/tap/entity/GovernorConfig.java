package com.seu.tap.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 服务治理配置,一服务一条;对应论文 4.2 节熔断/限流/重试三组参数。
 */
@Data
@TableName("governor_config")
public class GovernorConfig implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long serviceId;

    // ===== 熔断器 (CircuitBreaker) =====
    private Integer cbEnabled = 1;
    /** 失败率阈值,百分比 */
    private Integer cbThreshold = 50;
    private Integer cbWindowSize = 10;
    private Integer cbRecoveryTimeMs = 10_000;
    private Integer cbPermittedCalls = 3;

    // ===== 限流器 (RateLimiter,令牌桶) =====
    private Integer rlEnabled = 1;
    private Integer rlLimitForPeriod = 50;
    private Integer rlRefreshPeriodMs = 1000;
    private Integer rlTimeoutMs = 500;

    // ===== 重试器 (Retry) =====
    private Integer rtEnabled = 1;
    private Integer rtMaxAttempts = 3;
    private Integer rtWaitMs = 500;
    private Integer rtExponentialBackoff = 0;
    private Double rtBackoffMultiplier = 2.0;
}
