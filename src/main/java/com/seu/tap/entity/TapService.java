package com.seu.tap.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.seu.tap.common.enums.ServiceStatus;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * 规则服务化之后的"运行时微服务"。
 * 对应论文 4.1.1 节,JAR 路径、状态、版本、Dubbo 参数等。
 */
@Data
@TableName("tap_service")
public class TapService implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long ruleId;
    private String serviceName;
    private String interfaceName;
    private String implClass;
    private String version;

    /** 动态生成的 JAR 路径 */
    private String jarPath;

    private String host;
    private Integer port;

    private ServiceStatus status;

    /** Dubbo 调用权重,默认 100 */
    private Integer weight;

    /** Dubbo 透传参数(序列化为字符串保存) */
    private String parameters;

    private String errorMsg;

    private Date createTime;
    private Date updateTime;

    /** 不入库,仅运行时使用 */
    @TableField(exist = false)
    private Map<String, String> parameterMap = new HashMap<>();
}
