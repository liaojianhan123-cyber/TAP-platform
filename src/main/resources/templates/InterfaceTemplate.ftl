package ${packageName};

/**
 * 自动生成 - TAP 规则服务接口。
 * 规则名称: ${ruleName}
 * 规则描述: ${ruleDescription!""}
 * 触发条件: ${ruleTrigger!""}
 * 执行动作: ${ruleAction!""}
 *
 * 该接口与平台公共 SPI {@code com.seu.tap.api.TapRuleService} 保持一致的方法约定,
 * 便于 Dubbo 消费端以统一姿势调用。
 */
public interface ${interfaceName} {

    /** 检查触发条件是否成立 */
    boolean check();

    /** 执行规则动作,返回结果摘要 */
    String execute();

    /** 一键执行:check 通过则 execute,否则跳过 */
    String run();
}
