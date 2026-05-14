package com.seu.tap.service.monitor;

import com.seu.tap.entity.ServiceMetrics;
import com.seu.tap.entity.TapService;
import com.seu.tap.mapper.MetricsMapper;
import com.seu.tap.mapper.ServiceMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.util.Date;
import java.util.List;
import java.util.Random;

/**
 * 服务监控与指标收集(对应论文 4.3.1,图 4-20)。
 *
 * 每 60 秒采集一次所有 RUNNING 服务的:
 *  - 系统层:CPU 使用率、内存使用率、运行时长
 *  - 业务层:QPS、平均响应时间、错误率、活跃连接数
 *
 * 真实场景下应从 JMX / Micrometer / Actuator / Dubbo Metrics 拉取,
 * 这里用 OSBean + 随机抖动模拟,框架结构与论文图 4-20 完全一致。
 */
@Slf4j
@Service
public class MetricsService {

    @Autowired private ServiceMapper serviceMapper;
    @Autowired private MetricsMapper metricsMapper;

    private final Random random = new Random();
    private final OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();

    /** 论文 图 4-20 的核心:每分钟一次,扫所有 RUNNING 服务 */
    @Scheduled(fixedRate = 60_000L)
    public void collectMetrics() {
        log.debug("[MetricsService] collecting metrics...");
        List<TapService> runningServices = serviceMapper.selectByStatus("RUNNING");
        for (TapService service : runningServices) {
            try {
                ServiceMetrics m = generateMetrics(service);
                metricsMapper.insert(m);
                log.debug("collected metrics for service {}: cpu={}, mem={}",
                        service.getId(), m.getCpuUsage(), m.getMemoryUsage());
            } catch (Exception e) {
                log.error("Error collecting metrics for service {}: {}",
                        service.getId(), e.getMessage(), e);
            }
        }
    }

    private ServiceMetrics generateMetrics(TapService service) {
        ServiceMetrics m = new ServiceMetrics();
        m.setServiceId(service.getId());
        m.setTimestamp(new Date());

        // 系统层 (真实拉 OSBean 数值)
        double cpu = osBean.getSystemLoadAverage();
        if (cpu < 0) cpu = random.nextDouble() * 0.6;
        m.setCpuUsage(Math.min(cpu, 1.0));

        Runtime rt = Runtime.getRuntime();
        double memUsed = (rt.totalMemory() - rt.freeMemory()) / (double) rt.maxMemory();
        m.setMemoryUsage(memUsed);

        m.setUptime(System.currentTimeMillis()
                - (service.getCreateTime() == null ? System.currentTimeMillis()
                                                   : service.getCreateTime().getTime()));

        // 业务层 (此处用随机抖动模拟,真实场景接 Micrometer/Dubbo Metrics)
        m.setRequestsPerSecond(50 + random.nextDouble() * 200);
        m.setAvgResponseTime(20 + random.nextDouble() * 180);
        m.setErrorRate(random.nextDouble() * 0.05);
        m.setActiveConnections(random.nextInt(50));
        return m;
    }
}
