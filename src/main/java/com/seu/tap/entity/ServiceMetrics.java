package com.seu.tap.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 服务性能指标(对应论文 4.3.1 图 4-21):
 *  - 系统层:CPU、内存、运行时长
 *  - 业务层:QPS、平均响应、错误率、活跃连接数
 */
@Data
@TableName("service_metrics")
public class ServiceMetrics implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long serviceId;
    private Date timestamp;

    private Double cpuUsage;
    private Double memoryUsage;
    private Double requestsPerSecond;
    private Double avgResponseTime;
    private Double errorRate;
    private Integer activeConnections;
    private Long uptime;
}
