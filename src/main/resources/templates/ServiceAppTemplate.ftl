package ${packageName};

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 自动生成 - Spring Boot 启动类。
 * 当规则服务作为独立微服务进程部署时,此类作为应用入口,
 * 并通过 Dubbo 自动注册到注册中心。
 *
 * 规则: ${ruleName}
 */
@SpringBootApplication
public class ${appClassName} {
    public static void main(String[] args) {
        SpringApplication.run(${appClassName}.class, args);
    }
}
