package com.seu.tap.common.enums;

/**
 * 规则调用频率分级,对应论文 4.2.5 的"按热度分配资源"策略:
 *  - HIGH:   多实例 + 最少活跃调用负载均衡,大令牌桶,低熔断阈值
 *  - MEDIUM: 中等实例 + 轮询
 *  - LOW:    少实例 + 轮询,小令牌桶,高熔断阈值(避免偶发误熔断)
 */
public enum FrequencyLevel {
    HIGH, MEDIUM, LOW
}
