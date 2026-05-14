package com.seu.tap.config;

import freemarker.template.Configuration;
import freemarker.template.TemplateExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Locale;

/**
 * 独立的 FreeMarker Configuration(指向 classpath:/templates),
 * 与 Spring 自身的视图层模板隔离,避免相互干扰。
 */
@Component
public class FreemarkerCustomConfig {

    @Bean(name = "ruleFreemarker")
    @Primary
    public Configuration ruleFreemarkerConfiguration() throws IOException {
        Configuration cfg = new Configuration(Configuration.VERSION_2_3_31);
        cfg.setClassLoaderForTemplateLoading(
                Thread.currentThread().getContextClassLoader(),
                "templates");
        cfg.setDefaultEncoding("UTF-8");
        cfg.setTemplateExceptionHandler(TemplateExceptionHandler.RETHROW_HANDLER);
        cfg.setLocale(Locale.CHINA);
        cfg.setLogTemplateExceptions(false);
        cfg.setWrapUncheckedExceptions(true);
        return cfg;
    }
}
