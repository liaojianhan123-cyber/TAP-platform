# 自动生成 - 规则服务运行配置
# 规则: ${ruleName}

server.port=${serverPort!"0"}
spring.application.name=${serviceName}

# Dubbo
dubbo.application.name=${serviceName}
dubbo.protocol.name=dubbo
dubbo.protocol.port=-1
dubbo.registry.address=${registryAddress!"N/A"}

# 业务参数(可在 Mapper 表里持久化)
tap.rule.id=${ruleId}
tap.rule.name=${ruleName}
tap.rule.frequency=${frequencyLevel!"MEDIUM"}

# 暴露 actuator 端点便于平台采集指标
management.endpoints.web.exposure.include=health,info,metrics
