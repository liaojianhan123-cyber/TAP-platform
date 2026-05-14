package ${packageName};

/**
 * 自动生成 - TAP 规则服务增强实现。
 * 规则: ${ruleName}
 *
 * 这是模板体系的"增强层":在基础实现之上增加运行时状态管理与统计指标,
 * 便于平台采集 cpu/qps/error 等监控数据。
 *
 * 实际生产中此类可注入 Spring 上下文,并接收外部配置。
 */
public class ${className} implements ${interfaceName} {

    private final java.util.concurrent.atomic.AtomicLong invokeCount = new java.util.concurrent.atomic.AtomicLong();
    private final java.util.concurrent.atomic.AtomicLong errorCount  = new java.util.concurrent.atomic.AtomicLong();
    private final long startTimeMs = System.currentTimeMillis();

    @Override
    public boolean check() {
        return true;
    }

    @Override
    public String execute() {
        invokeCount.incrementAndGet();
        try {
            String result = "[${ruleName}] (impl) executed -> ${ruleAction!""}";
            return result;
        } catch (Exception e) {
            errorCount.incrementAndGet();
            return "[${ruleName}] (impl) failed: " + e.getMessage();
        }
    }

    @Override
    public String run() {
        if (check()) return execute();
        return "[${ruleName}] (impl) skipped";
    }

    /** 平台可通过反射调用,采集业务指标 */
    public java.util.Map<String, Object> stats() {
        java.util.Map<String, Object> m = new java.util.HashMap<>();
        m.put("invokeCount", invokeCount.get());
        m.put("errorCount", errorCount.get());
        m.put("uptimeMs", System.currentTimeMillis() - startTimeMs);
        return m;
    }
}
