package com.seu.tap.api;

/**
 * TAP 规则服务统一 SPI(对应论文 4.1.4 InterfaceTemplate 的契约定义)。
 * <p>
 * 所有由 FreeMarker 模板生成的规则服务接口都会继承本接口的设计约定:
 *   - check(): 检查触发条件是否成立
 *   - execute(): 执行动作
 *   - run(): 一键执行(check + execute),返回执行摘要
 */
public interface TapRuleService {

    /** 触发条件检查 */
    boolean check();

    /** 执行规则动作 */
    String execute();

    /** check + execute 一体化入口 */
    default String run() {
        if (check()) {
            return execute();
        }
        return "[skip] trigger condition not satisfied";
    }
}
