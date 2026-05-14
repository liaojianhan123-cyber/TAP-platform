package com.seu.tap.service;

import com.seu.tap.common.enums.FrequencyLevel;
import com.seu.tap.common.enums.ServiceStatus;
import com.seu.tap.common.exception.ServiceNotFoundException;
import com.seu.tap.entity.TapRule;
import com.seu.tap.entity.TapService;
import com.seu.tap.mapper.RuleMapper;
import com.seu.tap.mapper.ServiceMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.ServiceConfig;
import org.apache.dubbo.config.bootstrap.DubboBootstrap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 服务注册中心模块(对应论文 4.1 节)。
 *
 * 核心职责:
 *   1. 把一条 TapRule 走完"代码生成 -> 编译 -> 打 JAR"的链路(委托给 RuleConverterService)
 *   2. 用独立 URLClassLoader 加载 JAR
 *   3. 反射实例化实现类
 *   4. 通过 Dubbo ServiceConfig 注册到注册中心(N/A 模式 = 仅本地暴露)
 *   5. 用状态机管理服务生命周期(STOPPED -> STARTING -> RUNNING -> STOPPING -> STOPPED)
 *
 * 面试重点:
 *   - 为什么每个服务一个独立 ClassLoader? -> 类隔离,卸载干净,避免类冲突
 *   - 为什么 ReentrantLock? -> Dubbo 内部对并发注册不友好,串行化保证安全
 *   - 失败怎么办? -> 状态置 FAILED,记录 errorMsg,资源回滚,等待人工介入
 */
@Slf4j
@Service
public class ServiceRegistryService {

    @Autowired private ServiceMapper serviceMapper;
    @Autowired private RuleMapper ruleMapper;
    @Autowired private RuleConverterService ruleConverterService;
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private ServiceConsumerService consumerService;

    /** 已注册的 Dubbo 服务配置 */
    private final Map<Long, ServiceConfig<?>> registeredServices = new ConcurrentHashMap<>();
    /** 每个服务的独立 ClassLoader,用于卸载时释放资源 */
    private final Map<Long, URLClassLoader> serviceClassLoaders = new ConcurrentHashMap<>();

    /**
     * 暴露给消费端 ReferenceConfig 使用——为了让消费端用同一个 ClassLoader
     * 加载接口 Class,否则会出现"接口同名但 Class 实例不同"的 ClassCastException。
     */
    public URLClassLoader getClassLoader(Long serviceId) {
        return serviceClassLoaders.get(serviceId);
    }

    public ServiceConfig<?> getServiceConfig(Long serviceId) {
        return registeredServices.get(serviceId);
    }

    /** Dubbo 注册操作的并发控制锁 */
    private final ReentrantLock dubboLock = new ReentrantLock();
    private final DubboBootstrap dubboBootstrap = DubboBootstrap.getInstance();
    private volatile boolean dubboBootstrapStarted = false;

    @PostConstruct
    public void init() {
        log.info("[ServiceRegistry] init done.");
    }

    @PreDestroy
    public void shutdown() {
        // 优雅停机:卸载所有服务、关闭 ClassLoader
        registeredServices.keySet().forEach(this::silentUnregister);
    }

    // ===================================================================
    // 公开 API
    // ===================================================================

    /**
     * 把规则部署成微服务:转换 + 注册 + 启动。
     * 如果 service 不存在则新建,存在则覆盖更新。
     */
    public TapService deployRule(Long ruleId) {
        TapRule rule = ruleMapper.selectById(ruleId);
        if (rule == null) {
            throw new ServiceNotFoundException("Rule not found: " + ruleId);
        }

        // step1: 规则 -> JAR
        RuleConverterService.ConvertResult cr = ruleConverterService.convertRuleToJar(rule);

        // step2: 落库 service 元数据
        TapService service = new TapService();
        service.setRuleId(ruleId);
        service.setServiceName(rule.getName() + "-svc");
        service.setInterfaceName(cr.getInterfaceName());
        service.setImplClass(cr.getImplClass());
        service.setVersion("1.0.0");
        service.setJarPath(cr.getJarPath());
        service.setStatus(ServiceStatus.STOPPED);
        service.setWeight(decideWeight(rule.getFrequencyLevel()));
        service.setCreateTime(new Date());
        service.setUpdateTime(new Date());
        serviceMapper.insert(service);

        // step3: 注册并启动
        registerService(service.getId());
        return serviceMapper.selectById(service.getId());
    }

    /** 加载 JAR + 反射实例化 + Dubbo 注册(幂等) */
    public TapService registerService(Long serviceId) {
        TapService service = serviceMapper.selectById(serviceId);
        if (service == null) throw new ServiceNotFoundException("Service not found: " + serviceId);

        // ★ 幂等保护:已 RUNNING 且 ServiceConfig 在册,直接返回,不重复注册
        if (service.getStatus() == ServiceStatus.RUNNING && registeredServices.containsKey(serviceId)) {
            log.info("[register] service {} already RUNNING, idempotent return", serviceId);
            return service;
        }
        // ★ 失败/停止状态:先把残留的 ServiceConfig 从 Dubbo 内部彻底清掉,再重新注册
        forceCleanupForReRegister(serviceId, service.getInterfaceName(), service.getVersion());

        transit(service, ServiceStatus.STARTING, null);

        try {
            registerServiceFromJar(service);
            transit(service, ServiceStatus.RUNNING, null);
            log.info("[register] service {} -> RUNNING", serviceId);
        } catch (Exception e) {
            log.error("[register] service {} failed: {}", serviceId, e.getMessage(), e);
            transit(service, ServiceStatus.FAILED, e.getMessage());
            // 回滚资源
            cleanupOnFailure(serviceId);
            throw new RuntimeException("Register service failed: " + e.getMessage(), e);
        }
        return service;
    }

    /** 注销服务:从 Dubbo 移除 + 关闭 ClassLoader */
    public TapService unregisterService(Long serviceId) {
        TapService service = serviceMapper.selectById(serviceId);
        if (service == null) throw new ServiceNotFoundException("Service not found: " + serviceId);

        if (service.getStatus() != ServiceStatus.RUNNING) {
            log.warn("[unregister] service {} not RUNNING, current={}", serviceId, service.getStatus());
        }

        transit(service, ServiceStatus.STOPPING, null);

        dubboLock.lock();
        try {
            // 先清消费端引用,避免持有过期代理(typing 与 cl 一起报废)
            if (consumerService != null) consumerService.evict(serviceId);
            ServiceConfig<?> cfg = registeredServices.remove(serviceId);
            if (cfg != null) {
                cfg.unexport();
                log.info("[unregister] service {} unexported from Dubbo", serviceId);
            } else {
                log.warn("[unregister] service {} not in registeredServices map", serviceId);
            }
            URLClassLoader cl = serviceClassLoaders.remove(serviceId);
            if (cl != null) {
                try { cl.close(); } catch (Exception e) { log.warn("close classloader fail: {}", e.getMessage()); }
            }
            transit(service, ServiceStatus.STOPPED, null);
        } catch (Exception e) {
            log.error("[unregister] service {} failed", serviceId, e);
            transit(service, ServiceStatus.FAILED, e.getMessage());
            throw new RuntimeException("Unregister service failed: " + e.getMessage(), e);
        } finally {
            dubboLock.unlock();
        }
        return service;
    }

    // ===================================================================
    // 私有:核心动态注册流程(对应论文 图 4-2 / 图 4-3 / 图 4-9)
    // ===================================================================

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void registerServiceFromJar(TapService service) throws Exception {
        // -- 1. 校验 JAR --
        String jarPath = service.getJarPath();
        if (jarPath == null || jarPath.isEmpty()) {
            throw new IllegalArgumentException("Service JAR path is not specified");
        }
        File jarFile = new File(jarPath);
        if (!jarFile.exists()) {
            throw new IllegalArgumentException("Service JAR file does not exist: " + jarPath);
        }
        Long serviceId = service.getId();
        log.info("[registerFromJar] loading JAR for service {}: {}", serviceId, jarPath);

        // -- 2. 独立 ClassLoader(关键:每个服务一个) --
        URL jarUrl = jarFile.toURI().toURL();
        URLClassLoader classLoader = new URLClassLoader(
                new URL[]{jarUrl},
                Thread.currentThread().getContextClassLoader());
        serviceClassLoaders.put(serviceId, classLoader);

        // -- 3. 反射加载接口 & 实现类 --
        Class<?> interfaceClass = classLoader.loadClass(service.getInterfaceName());
        Class<?> implClass = classLoader.loadClass(service.getImplClass());
        if (!interfaceClass.isAssignableFrom(implClass)) {
            throw new IllegalStateException(
                    "Impl " + implClass + " does not implement " + interfaceClass);
        }
        Object serviceInstance = implClass.getDeclaredConstructor().newInstance();

        // -- 4. 构建 Dubbo ServiceConfig --
        ServiceConfig<Object> serviceConfig = new ServiceConfig<>();
        serviceConfig.setInterface((Class) interfaceClass);
        serviceConfig.setRef(serviceInstance);
        serviceConfig.setVersion(service.getVersion());
        // 关键:scope=local 让服务同时暴露到 InJVM 协议,
        // 这样在没有 ZK 的本地开发环境也能完成"真实 RPC 调用"
        serviceConfig.setScope("local");
        if (service.getWeight() != null) {
            serviceConfig.setWeight(service.getWeight());
        }
        Map<String, String> params = service.getParameterMap();
        if (params != null && !params.isEmpty()) {
            serviceConfig.setParameters(params);
        }

        // -- 5. 加锁注册(Dubbo 内部对并发注册不友好) --
        dubboLock.lock();
        try {
            dubboBootstrap.service(serviceConfig);
            if (!dubboBootstrapStarted) {
                log.info("[registerFromJar] starting DubboBootstrap...");
                dubboBootstrap.start();
                dubboBootstrapStarted = true;
            } else {
                // 已启动的情况下,export 单个服务
                serviceConfig.export();
            }
            registeredServices.put(serviceId, serviceConfig);
        } finally {
            dubboLock.unlock();
        }

        // -- 6. 写回 host/port 信息 --
        service.setHost("127.0.0.1");
        service.setPort(serviceConfig.getProtocol() != null && serviceConfig.getProtocol().getPort() != null
                ? serviceConfig.getProtocol().getPort() : 20880);
    }

    // ===================================================================
    // 状态机 & 工具
    // ===================================================================

    private void transit(TapService service, ServiceStatus next, String errMsg) {
        log.debug("[transit] service {} : {} -> {}", service.getId(), service.getStatus(), next);
        service.setStatus(next);
        service.setErrorMsg(errMsg);
        service.setUpdateTime(new Date());
        serviceMapper.updateById(service);
    }

    private void silentUnregister(Long id) {
        try { unregisterService(id); } catch (Exception ignored) {}
    }

    private void cleanupOnFailure(Long serviceId) {
        dubboLock.lock();
        try {
            ServiceConfig<?> c = registeredServices.remove(serviceId);
            if (c != null) {
                try { c.unexport(); } catch (Exception ignored) {}
                // ★ 必须从 Dubbo ConfigManager 移除,否则 (interface,version,group) 残留导致下次冲突
                try {
                    org.apache.dubbo.rpc.model.ApplicationModel.defaultModel()
                            .getDefaultModule().getConfigManager().removeConfig(c);
                } catch (Exception ignored) {}
            }
            URLClassLoader cl = serviceClassLoaders.remove(serviceId);
            if (cl != null) try { cl.close(); } catch (Exception ignored) {}
        } finally {
            dubboLock.unlock();
        }
    }

    /**
     * 给 register 用的"暴力清理"——通过遍历 Dubbo ConfigManager,
     * 把所有匹配 (interface, version) 的残留 ServiceConfig 都拔掉,
     * 解决"FAILED 后重试 still 冲突"的问题。
     */
    private void forceCleanupForReRegister(Long serviceId, String interfaceName, String version) {
        dubboLock.lock();
        try {
            // 清自己的 map
            ServiceConfig<?> c = registeredServices.remove(serviceId);
            if (c != null) try { c.unexport(); } catch (Exception ignored) {}
            URLClassLoader cl = serviceClassLoaders.remove(serviceId);
            if (cl != null) try { cl.close(); } catch (Exception ignored) {}

            if (interfaceName == null) return;
            // 遍历 Dubbo ConfigManager,移除所有同 interface+version 的 stale config
            try {
                org.apache.dubbo.config.context.ConfigManager mgr =
                        org.apache.dubbo.rpc.model.ApplicationModel.defaultModel()
                                .getDefaultModule().getConfigManager();
                java.util.Collection<org.apache.dubbo.config.ServiceConfigBase> services =
                        new java.util.ArrayList<>(mgr.getServices());
                for (org.apache.dubbo.config.ServiceConfigBase<?> sc : services) {
                    if (interfaceName.equals(sc.getInterface())
                            && java.util.Objects.equals(version, sc.getVersion())) {
                        try { sc.unexport(); } catch (Exception ignored) {}
                        try { mgr.removeConfig(sc); } catch (Exception ignored) {}
                        log.info("[forceCleanup] removed stale ServiceConfig: {}@{}",
                                interfaceName, version);
                    }
                }
            } catch (Exception e) {
                log.warn("[forceCleanup] failed: {}", e.getMessage());
            }
        } finally {
            dubboLock.unlock();
        }
    }

    /** 论文 4.2.5:按频率分配权重(简化体现"按热度分配资源"思想) */
    private int decideWeight(FrequencyLevel level) {
        if (level == null) return 100;
        switch (level) {
            case HIGH:   return 300;
            case MEDIUM: return 100;
            case LOW:    return 50;
            default:     return 100;
        }
    }
}
