package com.seu.tap.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 应用级配置,绑定 application.yml 中的 tap.* 项。
 */
@Data
@Component
@ConfigurationProperties(prefix = "tap")
public class TapProperties {

    private Runtime runtime = new Runtime();
    private String packagePrefix = "com.seu.tap.generated";

    @Data
    public static class Runtime {
        private String baseDir = "./runtime";
        private String sourcesDir = "./runtime/sources";
        private String classesDir = "./runtime/classes";
        private String jarsDir = "./runtime/jars";
    }
}
