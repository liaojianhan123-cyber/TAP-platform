package com.seu.tap;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * TAP 平台服务计算框架主入口。
 *
 * 论文章节对应:
 *  - 第三章 系统总体架构
 *  - 第四章 设计与实现(注册中心 + 治理 + 观测)
 */
@SpringBootApplication
@EnableScheduling
@MapperScan("com.seu.tap.mapper")
public class TapPlatformApplication {
    public static void main(String[] args) {
        SpringApplication.run(TapPlatformApplication.class, args);
    }
}
