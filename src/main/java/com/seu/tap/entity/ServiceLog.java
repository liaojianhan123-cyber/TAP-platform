package com.seu.tap.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 服务运行日志(对应论文 4.3.2)。
 * 按级别 INFO/WARN/ERROR/DEBUG 分类入库。
 */
@Data
@TableName("service_log")
public class ServiceLog implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long serviceId;
    private Date timestamp;
    /** INFO / WARN / ERROR / DEBUG */
    private String level;
    private String message;
    private String trace;
}
