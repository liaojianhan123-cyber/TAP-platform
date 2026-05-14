package com.seu.tap.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.seu.tap.common.enums.FrequencyLevel;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * TAP 规则:用户定义的"If This Then That"静态描述。
 * 对应论文 3.2.1 (1) 规则管理需求 / 表 1。
 */
@Data
@TableName("tap_rule")
public class TapRule implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 规则名称(同时也是后续生成包名/类名的基础) */
    private String name;
    private String description;

    /** 触发类型:TIMER / DEVICE / WEBHOOK ... */
    private String triggerType;
    /** 触发条件表达式,如 "temperature > 30" */
    private String triggerCondition;

    /** 动作类型 */
    private String actionType;
    /** 动作描述,如 "turnOn(airConditioner)" */
    private String action;

    /** 优先级,1=最高 */
    private Integer priority;

    /** 调用频率级别,决定后续部署实例数与负载均衡策略 */
    private FrequencyLevel frequencyLevel;

    private Integer enabled;
    private Date createTime;
    private Date updateTime;
}
