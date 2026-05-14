package com.seu.tap.service;

import com.seu.tap.common.exception.RuleConvertException;
import com.seu.tap.config.TapProperties;
import com.seu.tap.entity.TapRule;
import freemarker.template.Configuration;
import freemarker.template.Template;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import javax.tools.*;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

/**
 * 规则转微服务核心链路(对应论文 4.1.3 节)。
 *
 * 完整流水线:
 *  1. {@link #convertRuleToJar(TapRule)} 接收一条 TapRule
 *  2. {@link #generateSource(TapRule, String)} 用 FreeMarker 渲染出 .java
 *  3. {@link #compile(String)} 用 JDK 内置 JavaCompiler 编译成 .class
 *  4. {@link #packageJar(String)} 用 JarOutputStream 打成标准 JAR
 *  5. 返回 JAR 绝对路径,交给 ServiceRegistryService 做动态加载与 Dubbo 注册
 *
 * 面试讲解口径:
 *   "整个规则服务化的本质是:静态规则在运行时被 FreeMarker 渲染成 Java 源码,
 *    再被 JavaCompiler 编译、打成 JAR、用独立 ClassLoader 加载、最后注册到 Dubbo,
 *    一条规则 ≈ 一个独立可调用的微服务。"
 */
@Slf4j
@Service
public class RuleConverterService {

    @Autowired
    private TapProperties tapProperties;

    @Autowired
    @Qualifier("ruleFreemarker")
    private Configuration freemarker;

    /** 入口:把一条规则转成可部署 JAR,返回 JAR 路径 */
    public ConvertResult convertRuleToJar(TapRule rule) {
        try {
            String packageName = tapProperties.getPackagePrefix() + ".rule" + rule.getId();
            String interfaceName = "Rule" + rule.getId() + "Service";
            String className     = "Rule" + rule.getId() + "ServiceImpl";
            String appClassName  = "Rule" + rule.getId() + "Application";
            String serviceName   = sanitize(rule.getName()) + "-" + rule.getId();

            // step1: 模板 -> 源码
            String sourceDir = generateSource(rule, packageName, interfaceName, className, appClassName, serviceName);
            // step2: 编译
            File classesDir = compile(sourceDir);
            // step3: 打包
            String jarPath = packageJar(packageName, classesDir);

            log.info("[convertRuleToJar] rule={} -> jar={}", rule.getId(), jarPath);

            ConvertResult r = new ConvertResult();
            r.setJarPath(jarPath);
            r.setInterfaceName(packageName + "." + interfaceName);
            r.setImplClass(packageName + "." + className);
            return r;
        } catch (Exception e) {
            throw new RuleConvertException("convert rule " + rule.getId() + " failed: " + e.getMessage(), e);
        }
    }

    // ====================================================================
    // step 1: 代码生成
    // ====================================================================
    private String generateSource(TapRule rule, String packageName, String interfaceName,
                                  String className, String appClassName, String serviceName) throws Exception {

        File sourcesRoot = new File(tapProperties.getRuntime().getSourcesDir(), "rule" + rule.getId());
        if (sourcesRoot.exists()) deleteRecursively(sourcesRoot);
        File packageDir = new File(sourcesRoot, packageName.replace(".", File.separator));
        packageDir.mkdirs();

        // 共享模板数据
        Map<String, Object> model = new HashMap<>();
        model.put("packageName", packageName);
        model.put("interfaceName", interfaceName);
        model.put("className", className);
        model.put("appClassName", appClassName);
        model.put("ruleId", rule.getId());
        model.put("ruleName", rule.getName());
        model.put("ruleDescription", rule.getDescription());
        model.put("ruleTrigger", rule.getTriggerCondition());
        model.put("ruleAction", rule.getAction());
        model.put("serviceVersion", "1.0.0");
        model.put("serviceName", serviceName);
        model.put("frequencyLevel", rule.getFrequencyLevel() == null ? "MEDIUM" : rule.getFrequencyLevel().name());
        model.put("registryAddress", "N/A");
        model.put("serverPort", "0");

        // 1) 接口
        render("InterfaceTemplate.ftl", model, new File(packageDir, interfaceName + ".java"));
        // 2) 服务基础实现
        render("ServiceTemplate.ftl", model, new File(packageDir, className + ".java"));
        // 3) 启动类(可选,作为独立进程运行时使用)
        render("ServiceAppTemplate.ftl", model, new File(packageDir, appClassName + ".java"));
        // 4) properties 配置(放到 sources 根方便后续打包)
        render("application.properties.ftl", model, new File(sourcesRoot, "application.properties"));

        log.debug("[generateSource] sources written to {}", sourcesRoot.getAbsolutePath());
        return sourcesRoot.getAbsolutePath();
    }

    private void render(String tplName, Map<String, Object> model, File outFile) throws Exception {
        Template tpl = freemarker.getTemplate(tplName);
        outFile.getParentFile().mkdirs();
        try (Writer writer = new FileWriter(outFile)) {
            tpl.process(model, writer);
        }
    }

    // ====================================================================
    // step 2: 动态编译(对应论文 图 4-7)
    // ====================================================================
    private File compile(String sourceDir) throws IOException {
        log.info("[compile] start, sourceDir={}", sourceDir);

        File classesDir = new File(tapProperties.getRuntime().getClassesDir(),
                new File(sourceDir).getName());
        if (!classesDir.exists()) classesDir.mkdirs();

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            // 关键报错:用了 JRE 而不是 JDK
            throw new IllegalStateException("No JavaCompiler found, please run on a JDK (not JRE).");
        }

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        StandardJavaFileManager fm = compiler.getStandardFileManager(diagnostics, null, null);

        List<File> javaFiles = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(Paths.get(sourceDir))) {
            paths.filter(p -> p.toString().endsWith(".java"))
                 .forEach(p -> javaFiles.add(p.toFile()));
        }
        if (javaFiles.isEmpty()) {
            log.warn("[compile] no .java files found under {}", sourceDir);
            return classesDir;
        }

        Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromFiles(javaFiles);
        List<String> options = Arrays.asList("-d", classesDir.getAbsolutePath(),
                                             "-encoding", "UTF-8");
        JavaCompiler.CompilationTask task = compiler.getTask(null, fm, diagnostics, options, null, units);
        boolean ok = task.call();
        try { fm.close(); } catch (IOException ignored) {}

        if (!ok) {
            StringBuilder err = new StringBuilder();
            for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
                err.append(d.toString()).append('\n');
            }
            throw new IOException("Compilation failed:\n" + err);
        }
        log.info("[compile] done, classes -> {}", classesDir.getAbsolutePath());
        return classesDir;
    }

    // ====================================================================
    // step 3: 打 JAR(对应论文 图 4-8)
    // ====================================================================
    private String packageJar(String packageName, File compiledClassesDir) throws IOException {
        File jarsDir = new File(tapProperties.getRuntime().getJarsDir());
        if (!jarsDir.exists()) jarsDir.mkdirs();

        String jarFileName = "service-" + packageName.replace(".", "-") + ".jar";
        File jarFile = new File(jarsDir, jarFileName);
        Path sourcePath = compiledClassesDir.toPath();

        try (JarOutputStream jos = new JarOutputStream(new FileOutputStream(jarFile))) {
            try (Stream<Path> paths = Files.walk(sourcePath)) {
                paths.filter(p -> p.toString().endsWith(".class"))
                     .forEach(p -> {
                         try {
                             String entryName = sourcePath.relativize(p).toString().replace('\\', '/');
                             JarEntry entry = new JarEntry(entryName);
                             jos.putNextEntry(entry);
                             Files.copy(p, jos);
                             jos.closeEntry();
                         } catch (IOException ex) {
                             throw new RuntimeException("write jar entry fail: " + p, ex);
                         }
                     });
            }
        }
        log.info("[packageJar] {} bytes -> {}", jarFile.length(), jarFile.getAbsolutePath());
        return jarFile.getAbsolutePath();
    }

    // ====================================================================
    private static String sanitize(String name) {
        if (name == null) return "rule";
        return name.replaceAll("[^a-zA-Z0-9]", "");
    }

    private static void deleteRecursively(File f) {
        if (f.isDirectory()) {
            File[] cs = f.listFiles();
            if (cs != null) for (File c : cs) deleteRecursively(c);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    @lombok.Data
    public static class ConvertResult {
        private String jarPath;
        private String interfaceName;
        private String implClass;
    }
}
