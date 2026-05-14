package ${packageName};

/**
 * 自动生成 - TAP 规则服务基础实现。
 *
 * 规则名称: ${ruleName}
 * 描述    : ${ruleDescription!""}
 * 触发条件: ${ruleTrigger!""}
 * 执行动作: ${ruleAction!""}
 * 版本    : ${serviceVersion!"1.0.0"}
 *
 * 这是模板体系的"核心层":封装了 TAP 标准执行流程:
 *   1. check 检查触发条件
 *   2. execute 执行动作
 *   3. 异常统一捕获并返回错误摘要
 */
public class ${className} implements ${interfaceName} {

    /** 触发条件字面量,实际项目中可以接入表达式引擎(SpEL/QLExpress 等) */
    private static final String TRIGGER = "${ruleTrigger!""}";
    private static final String ACTION  = "${ruleAction!""}";

    @Override
    public boolean check() {
        // 演示用:简单返回 true,真实场景下接表达式引擎或上下文判断
        return TRIGGER != null && !TRIGGER.isEmpty();
    }

    @Override
    public String execute() {
        try {
            // 演示用:打印模拟动作。真实场景下转换为设备调用 / HTTP / MQTT 等
            String result = "[${ruleName}] action executed -> " + ACTION;
            System.out.println(result);
            return result;
        } catch (Exception e) {
            return "[${ruleName}] action failed: " + e.getMessage();
        }
    }

    @Override
    public String run() {
        if (check()) return execute();
        return "[${ruleName}] skipped: trigger not satisfied";
    }
}
