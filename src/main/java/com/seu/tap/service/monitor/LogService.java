package com.seu.tap.service.monitor;

import com.seu.tap.entity.ServiceLog;
import com.seu.tap.entity.TapService;
import com.seu.tap.mapper.LogMapper;
import com.seu.tap.mapper.ServiceMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.Random;

/**
 * 服务日志采集(对应论文 4.3.2,图 4-22)。
 * 每 30s 一次,模拟从规则服务采集运行日志并落库。
 */
@Slf4j
@Service
public class LogService {

    private static final String[] LEVELS = {"INFO", "INFO", "INFO", "DEBUG", "WARN", "ERROR"};
    private static final String[] SAMPLE_MSGS = {
            "rule triggered",
            "action executed",
            "device connection ok",
            "fallback to default channel",
            "downstream timeout",
            "retry attempt"
    };

    @Autowired private ServiceMapper serviceMapper;
    @Autowired private LogMapper logMapper;
    private final Random random = new Random();

    @Scheduled(fixedRate = 30_000L)
    public void collectLogs() {
        log.debug("[LogService] collecting logs...");
        List<TapService> runningServices = serviceMapper.selectByStatus("RUNNING");
        for (TapService service : runningServices) {
            try {
                int n = random.nextInt(5) + 1;
                for (int i = 0; i < n; i++) {
                    logMapper.insert(generateLog(service));
                }
            } catch (Exception e) {
                log.error("Error collecting logs for service {}: {}",
                        service.getId(), e.getMessage(), e);
            }
        }
    }

    private ServiceLog generateLog(TapService service) {
        ServiceLog l = new ServiceLog();
        l.setServiceId(service.getId());
        l.setTimestamp(new Date());
        l.setLevel(LEVELS[random.nextInt(LEVELS.length)]);
        l.setMessage(SAMPLE_MSGS[random.nextInt(SAMPLE_MSGS.length)] + " | sid=" + service.getId());
        if ("ERROR".equals(l.getLevel())) {
            l.setTrace("java.lang.RuntimeException: simulated failure at " + System.currentTimeMillis());
        }
        return l;
    }

    /** 平台内部直接写日志的便捷入口 */
    public void log(Long serviceId, String level, String message, String trace) {
        ServiceLog l = new ServiceLog();
        l.setServiceId(serviceId);
        l.setTimestamp(new Date());
        l.setLevel(level);
        l.setMessage(message);
        l.setTrace(trace);
        logMapper.insert(l);
    }
}
