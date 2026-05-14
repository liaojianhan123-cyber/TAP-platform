package com.seu.tap.service;

import com.seu.tap.common.exception.ServiceNotFoundException;
import com.seu.tap.entity.TapService;
import com.seu.tap.mapper.ServiceMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.dubbo.config.ReferenceConfig;
import org.apache.dubbo.config.bootstrap.DubboBootstrap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.PreDestroy;
import java.lang.reflect.Method;
import java.net.URLClassLoader;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Dubbo 消费端(对应论文 4.1 节"服务发现 & 调用",由于论文里没有展开,
 * 这里给出真实实现,让 /api/services/{id}/invoke 走完整 RPC 链路)。
 *
 * 关键设计:
 *  1. 接口 Class **必须**通过 ServiceRegistryService 暴露的 ClassLoader 加载,
 *     否则 provider 和 consumer 用不同 ClassLoader 加载同名类,Dubbo 内部的
 *     instanceof 检查会失败,出现 ClassCastException。
 *  2. ReferenceConfig 设置 setInjvm(true),走 InJVM 协议,无须 ZK / 网络。
 *     生产部署时改为常规 RegistryConfig + 取消 injvm 即可。
 *  3. 反射调用 run(),因为接口名是规则生成出来的,编译期未知。
 */
@Slf4j
@Service
public class ServiceConsumerService {

    @Autowired private ServiceMapper serviceMapper;
    @Autowired private ServiceRegistryService registryService;

    private final Map<Long, ReferenceConfig<Object>> refs = new ConcurrentHashMap<>();
    private final Map<Long, Object> proxies = new ConcurrentHashMap<>();
    private final ReentrantLock refLock = new ReentrantLock();
    private final DubboBootstrap bootstrap = DubboBootstrap.getInstance();

    /**
     * 真实的 RPC 调用入口:取代 ServiceController 里的"模拟字符串"。
     * 调用流程:ReferenceConfig.get() -> Dubbo InJVM 代理 -> 反射 run()
     */
    public String invokeRun(Long serviceId) {
        Object proxy = getOrCreateProxy(serviceId);
        try {
            // 接口的 run() 方法,实际通过 Dubbo 代理走到 provider 的实例
            Method m = proxy.getClass().getMethod("run");
            Object ret = m.invoke(proxy);
            return ret == null ? "null" : ret.toString();
        } catch (Exception e) {
            log.error("[ConsumerService] invokeRun for {} failed: {}", serviceId, e.getMessage(), e);
            throw new RuntimeException("RPC invoke failed: " + e.getMessage(), e);
        }
    }

    /** 拿到 Dubbo 动态代理,带缓存 */
    @SuppressWarnings("unchecked")
    public Object getOrCreateProxy(Long serviceId) {
        Object cached = proxies.get(serviceId);
        if (cached != null) return cached;

        refLock.lock();
        try {
            cached = proxies.get(serviceId);
            if (cached != null) return cached;

            TapService svc = serviceMapper.selectById(serviceId);
            if (svc == null) throw new ServiceNotFoundException("Service not found: " + serviceId);

            URLClassLoader cl = registryService.getClassLoader(serviceId);
            if (cl == null) {
                throw new IllegalStateException(
                        "ClassLoader for service " + serviceId + " not initialized; please register first.");
            }

            Class<?> intf;
            try {
                intf = cl.loadClass(svc.getInterfaceName());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("Interface class not found: " + svc.getInterfaceName(), e);
            }

            ReferenceConfig<Object> ref = new ReferenceConfig<>();
            ref.setInterface((Class<Object>) intf);
            ref.setVersion(svc.getVersion());
            ref.setInjvm(true);     // ★ 关键:走 InJVM,免依赖 ZK
            ref.setCheck(false);
            ref.setTimeout(3000);

            // 关联到统一的 DubboBootstrap
            bootstrap.reference(ref);

            Object proxy = ref.get();
            refs.put(serviceId, ref);
            proxies.put(serviceId, proxy);
            log.info("[ConsumerService] proxy ready for service {} -> {}", serviceId, svc.getInterfaceName());
            return proxy;
        } finally {
            refLock.unlock();
        }
    }

    /** 服务卸载时同步清理消费端缓存 */
    public void evict(Long serviceId) {
        refLock.lock();
        try {
            ReferenceConfig<?> r = refs.remove(serviceId);
            if (r != null) {
                try { r.destroy(); } catch (Exception ignored) {}
            }
            proxies.remove(serviceId);
            log.info("[ConsumerService] evicted proxy for service {}", serviceId);
        } finally {
            refLock.unlock();
        }
    }

    @PreDestroy
    public void shutdown() {
        refs.keySet().forEach(this::evict);
    }
}
