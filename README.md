# 面向 TAP 平台的服务计算框架(复现版)

> 本项目对应毕设论文《面向 TAP 平台的服务计算框架设计与实现》的代码复现,
> 严格按论文章节结构组织,便于二面时按目录逐层讲解。

---

## 1. 项目是干嘛的(电梯演讲版)

为 IFTTT 这类 TAP(Trigger-Action Programming)平台设计的**底层服务计算框架**:
把用户写的"如果...就..."规则,变成可独立部署、可独立调用、可独立治理的微服务,
解决现有 IFTTT/Zapier 在**高并发、可扩展性、可维护性**上的不足。

核心链路一句话:
**FreeMarker 渲染 Java 源码 → JavaCompiler 编译 → JarOutputStream 打包 → URLClassLoader 加载 → Dubbo 注册 → Resilience4j 治理 → 定时任务采集监控数据**。

---

## 2. 模块对应论文章节(背下来照着讲)

| 模块 | 论文章节 | 关键类 |
|---|---|---|
| 规则管理 | 3.2.1 / 表 1 | `RuleController` / `RuleMapper` / `TapRule` |
| 规则服务化(代码生成 + 编译 + 打包) | 4.1.3、4.1.4 / 图 4-6/7/8 | `RuleConverterService` + `templates/*.ftl` |
| 服务注册与生命周期管理 | 4.1.1、4.1.2 / 图 4-2/3/4/5 | `ServiceRegistryService` |
| 服务治理 - 熔断器 | 4.2.2 / 图 4-10 | `CircuitBreakerService` |
| 服务治理 - 限流器(令牌桶) | 4.2.3 / 图 4-12/13 | `RateLimiterService` |
| 服务治理 - 重试机制 | 4.2.4 / 图 4-16 | `RetryService` |
| 治理门面(三层装饰) | 4.2.1 | `GovernorService` |
| Dubbo 消费端(真实 RPC) | 4.1.1 调用部分 | `ServiceConsumerService` |
| Dubbo 负载均衡(按频率分组) | 4.2.5 / 图 4-18 | `decideWeight()` + Dubbo 配置 |
| 性能指标采集 | 4.3.1 / 图 4-20/21 | `MetricsService` |
| 日志采集 | 4.3.2 / 图 4-22 | `LogService` |

---

## 3. 目录结构

```
tap-platform/
├── pom.xml                            # Spring Boot 2.7 + Dubbo 3.2 + Resilience4j 1.7
├── README.md                          # 本文件 - 面试讲解指南
├── src/main/java/com/seu/tap/
│   ├── TapPlatformApplication.java    # 启动类
│   ├── api/TapRuleService.java        # 规则服务 SPI(InterfaceTemplate 的契约)
│   ├── common/
│   │   ├── enums/ServiceStatus.java   # 5态状态机
│   │   ├── enums/FrequencyLevel.java  # 高/中/低频分级
│   │   ├── exception/*.java
│   │   └── Result.java
│   ├── entity/
│   │   ├── TapRule.java               # 静态规则
│   │   ├── TapService.java            # 运行时微服务元数据
│   │   ├── GovernorConfig.java        # 治理参数(熔断/限流/重试)
│   │   ├── ServiceMetrics.java
│   │   └── ServiceLog.java
│   ├── mapper/*.java                  # MyBatis-Plus
│   ├── config/
│   │   ├── FreemarkerCustomConfig.java
│   │   └── TapProperties.java
│   ├── service/
│   │   ├── RuleConverterService.java  # ★ 规则 → JAR 流水线
│   │   ├── ServiceRegistryService.java# ★ 动态加载 + Dubbo + 生命周期
│   │   ├── governance/
│   │   │   ├── CircuitBreakerService.java
│   │   │   ├── RateLimiterService.java
│   │   │   ├── RetryService.java
│   │   │   └── GovernorService.java   # ★ 三层装饰器门面
│   │   └── monitor/
│   │       ├── MetricsService.java    # @Scheduled 60s
│   │       └── LogService.java        # @Scheduled 30s
│   └── controller/
│       ├── RuleController.java
│       ├── ServiceController.java
│       ├── GovernorController.java
│       └── MonitorController.java
└── src/main/resources/
    ├── application.yml
    ├── schema.sql / data.sql          # H2 内嵌库
    └── templates/                     # ★ 5 个 FreeMarker 模板
        ├── InterfaceTemplate.ftl
        ├── ServiceTemplate.ftl
        ├── ServiceImplTemplate.ftl
        ├── ServiceAppTemplate.ftl
        └── application.properties.ftl
```

`★` 标记的三个 Service 是面试最容易问的核心类。

---

## 4. 怎么跑起来

```bash
# 1) JDK 8 / Maven 3.6+
mvn -v

# 2) 编译运行(默认 H2 内嵌库 + Dubbo InJVM 模式,无需 ZK)
mvn spring-boot:run

# 3) 端点
#   - 控制台 UI: http://localhost:8080/tap/                  (推荐,4 个 Tab)
#   - H2 控制台: http://localhost:8080/tap/h2                (JDBC: jdbc:h2:mem:tapdb;MODE=MySQL;DB_CLOSE_DELAY=-1)
#   - REST API:  http://localhost:8080/tap/api/...

# 4) UI 操作流程(推荐这个)
#   ① 规则管理 Tab:点"+ 新建规则"或用预置 2 条
#   ② 点"部署":FreeMarker→编译→打 JAR→Dubbo 注册一气呵成
#   ③ 微服务 Tab:看到刚部署的服务为 RUNNING,点"调用"会走真实 RPC
#   ④ 服务治理 Tab:点"压测 50 次",观察熔断/限流/重试三个面板实时变化
#   ⑤ 监控仪表盘:CPU / 内存 / QPS / 响应时间 4 张时序图自动刷新

# 5) curl 走一遍(等价操作)
curl -X POST http://localhost:8080/tap/api/rules/1/deploy
curl -X POST http://localhost:8080/tap/api/services/1/invoke
curl -X POST 'http://localhost:8080/tap/api/services/1/invoke-batch?count=100'
curl http://localhost:8080/tap/api/governor/1/status
curl http://localhost:8080/tap/api/monitor/1/metrics?limit=10
```

如果要切真实 ZooKeeper(生产):
```yaml
dubbo:
  registry:
    address: zookeeper://127.0.0.1:2181
```
对应地把 `ServiceConsumerService` 里的 `ref.setInjvm(true)` 移除,
并把 `ServiceRegistryService` 里的 `serviceConfig.setScope("local")` 移除。

---

## 5. 面试问题预答(背诵版)

### Q1: 这个项目最核心解决了什么问题?
A: 解决 IFTTT/Zapier 这类 TAP 平台**规则之间没有隔离、热度差异无法体现、故障会雪崩**三个核心痛点。
具体做法是把每条规则在运行时通过"FreeMarker 模板渲染 → JavaCompiler 编译 → JarOutputStream 打包 → URLClassLoader 加载 → Dubbo 注册"这条链路,变成独立微服务,再用 Resilience4j 提供熔断/限流/重试三层韧性保障。

### Q2: 为什么不直接用 Groovy / Janino / SpEL 解释执行规则,反而费劲地编译成 JAR?
A: 三个原因:
1. **隔离性** —— 每个规则一个 URLClassLoader,一个规则崩了/卸载了不影响别的;解释执行的话所有规则在同一个 JVM 上下文里。
2. **性能** —— 编译成 Java 字节码后,后续调用直接走 JIT,无解释开销。
3. **可观测性** —— 编译成标准微服务后,Dubbo 的服务发现、负载均衡、监控指标都能直接接上。

### Q3: 类加载隔离怎么做的?为什么不用单个 ClassLoader?
A: 每个 `serviceId` 一个独立的 `URLClassLoader`,父加载器是 `Thread.currentThread().getContextClassLoader()`。
这样:
- 不同规则即使有同名类也不冲突(各自的 ClassLoader 是不同"命名空间")
- 卸载服务时直接 `classLoader.close()` + 从 map 里移除,JVM 会回收对应的 Class 对象,避免**Metaspace 泄漏**
- 如果用单个 ClassLoader,新版规则更新时旧版本类会一直驻留,典型的元空间泄漏问题

### Q4: Dubbo 注册为什么要加 ReentrantLock?
A: Dubbo 的 `DubboBootstrap.service()` + `start()/export()` 内部对并发注册不是完全友好的——`ServiceConfig` 内部状态机、协议绑定、注册中心连接初始化都有竞态点。我用 `ReentrantLock` 串行化了**注册和注销**这两个写操作,代价小、收益大。读路径(调用、状态查询)不加锁。

### Q5: 状态机为什么要 5 个状态,直接 STOPPED / RUNNING 不够吗?
A: 中间态对**容错和故障定位**很关键:
- `STARTING` / `STOPPING` 是过渡态,这期间不允许接新请求或重复注册
- `FAILED` 单独拎出来,带 `errorMsg`,运维能立刻看到失败原因
- 论文图 4-4 就强调了这一点,这也是我对传统"二态简化模型"的改进

### Q6: 熔断器三态(CLOSED / OPEN / HALF_OPEN)的转换条件?
A:
- CLOSED → OPEN:滑动窗口内**失败率 ≥ threshold**(默认 50%)
- OPEN → HALF_OPEN:等待 `waitDurationInOpenState`(默认 10s)
- HALF_OPEN → CLOSED:`permittedNumberOfCallsInHalfOpenState`(默认 3)个探测请求**全部成功**
- HALF_OPEN → OPEN:探测请求里出现失败

### Q7: 令牌桶 vs 漏桶,你为什么选令牌桶?
A: 令牌桶能**容忍突发流量**(桶里有余量时一瞬间能放过 N 个请求),漏桶是严格等速的。TAP 场景里很多规则是事件驱动的,事件天然有突发性(比如某个时刻一堆设备同时上报),令牌桶更友好。
配置上:`limit-for-period` 决定长期平均速率,桶容量决定突发能力,`timeoutDuration` 决定无 token 时是立即拒绝还是等待。

### Q8: 三层装饰器为什么是 熔断器→限流→重试 这个顺序?
A: 这是**最关键**的设计选择:
- **熔断在最外层**:整条链路被熔断时直接快速失败,**不消耗令牌、不触发重试**,避免雪崩时被无意义放大
- **限流在中间**:控制并发量,避免大量重试同时打过去把自己搞挂(重试风暴)
- **重试在最内层**:只针对真实业务失败做重试,不会被限流/熔断的"拒绝"信号误判为可重试错误

如果反过来"重试 → 限流 → 熔断",一个被熔断器拒掉的请求会被重试 3 次,反而放大故障。

### Q9: 按调用频率分配资源的策略具体怎么落地?
A: 三个动作:
1. 数据层:`tap_rule` 表有 `frequency_level` 字段(HIGH/MEDIUM/LOW)
2. 注册层:`ServiceRegistryService.decideWeight()` 高频权重 300、中频 100、低频 50 → 直接喂给 Dubbo `ServiceConfig.setWeight()`,Dubbo 会按权重做加权负载均衡
3. 治理层:可以为高频服务配大令牌桶 + 低熔断阈值(高频样本多,可以更敏感),低频服务配小令牌桶 + 高熔断阈值(避免偶发误熔断)

### Q10: 监控数据是怎么采集的?
A: 用 Spring 的 `@Scheduled`:
- `MetricsService.collectMetrics()` 每 60s 跑一次,扫所有 `RUNNING` 服务,通过 OSBean 拿 CPU/内存,业务层指标(QPS、平均响应时间、错误率)真实场景接 Micrometer + Dubbo Metrics。
- `LogService.collectLogs()` 每 30s 一次,采集运行日志按级别落库。
落库的数据通过 `MonitorController` 暴露为 REST,前端可以拉来画时间序列图。

### Q11-B: 消费端怎么调到 provider 的?接口名是运行时生成的,编译期都不知道。
A: 三步:
1. **同一 ClassLoader 加载接口** —— 这是关键。`ServiceRegistryService.getClassLoader(serviceId)` 把 provider 当时用的 URLClassLoader 暴露给 `ServiceConsumerService`,后者用这同一个 ClassLoader `loadClass(interfaceName)`,这样 provider 和 consumer 看到的 `Class<?>` 是同一个对象,Dubbo 内部的 instanceof 检查才能通过(不然典型的 "Class A is not assignable from Class A" 异常)。
2. **走 InJVM 协议** —— `ReferenceConfig.setInjvm(true)`,本地直连,免 ZK。生产环境改成普通 Registry 即可。
3. **反射调用 `run()`** —— 接口名编译期不知道,只能 `proxy.getClass().getMethod("run").invoke(proxy)`。

### Q11: 项目中最难的一点是什么?
A: 是**类加载与 Dubbo 注册的并发安全**。
踩过的坑:
1. 一开始没给每个服务独立 ClassLoader,卸载后旧类一直驻留,跑久了 Metaspace 撑爆
2. 没有锁的情况下并发 `dubboBootstrap.service()` 会出现状态机错乱,服务"看起来注册成功但实际没暴露"
3. 卸载顺序:必须先 `unexport()` 再 `classLoader.close()`,反过来会因为 Dubbo 内部还在引用导致 ClassLoader 关不掉

最后的方案:`ConcurrentHashMap<serviceId, classLoader>` + `ReentrantLock` + 严格的 try/finally 资源回收。

---

## 6. 给二面的"出招"建议

1. **开场**:用第 1 节那句电梯演讲,**90 秒内**把"是什么 / 为什么 / 怎么做"讲清楚。
2. **如果面试官没打断**,主动展开"规则服务化"这一块——这是最有亮点的部分,讲一遍 `RuleConverterService` 那 3 个 step。
3. **被问技术选型**,用 Q2、Q7、Q8 那几个对比答案。
4. **被问难点**,用 Q11 的"踩过的坑"——比单纯讲设计更有可信度。
5. **如果时间够**,提一句"未来改进":接入机器学习自适应调整治理参数 + 接入 LLM 让用户用自然语言写规则。这两个是论文第五章的展望,显得你有持续思考。

祝二面顺利。
