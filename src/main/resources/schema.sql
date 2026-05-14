-- 规则表:用户定义的 TAP 规则(静态信息)
DROP TABLE IF EXISTS tap_rule;
CREATE TABLE tap_rule (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    name            VARCHAR(128) NOT NULL,
    description     VARCHAR(512),
    trigger_type    VARCHAR(64),           -- 触发类型:TIMER / DEVICE / WEBHOOK ...
    trigger_condition VARCHAR(1024),       -- 触发条件表达式
    action_type     VARCHAR(64),           -- 动作类型
    action          VARCHAR(1024),         -- 动作内容
    priority        INT DEFAULT 5,
    frequency_level VARCHAR(16) DEFAULT 'MEDIUM',  -- HIGH / MEDIUM / LOW
    enabled         TINYINT DEFAULT 1,
    create_time     TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 服务表:规则服务化之后的微服务运行时信息(动态信息)
DROP TABLE IF EXISTS tap_service;
CREATE TABLE tap_service (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    rule_id         BIGINT NOT NULL,
    service_name    VARCHAR(128) NOT NULL,
    interface_name  VARCHAR(256),
    impl_class      VARCHAR(256),
    version         VARCHAR(32) DEFAULT '1.0.0',
    jar_path        VARCHAR(512),
    host            VARCHAR(64),
    port            INT,
    status          VARCHAR(16) DEFAULT 'STOPPED',  -- STOPPED/STARTING/RUNNING/STOPPING/FAILED
    weight          INT DEFAULT 100,
    parameters      VARCHAR(1024),
    error_msg       VARCHAR(1024),
    create_time     TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 治理配置表
DROP TABLE IF EXISTS governor_config;
CREATE TABLE governor_config (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    service_id      BIGINT NOT NULL,
    -- 熔断器
    cb_enabled              TINYINT DEFAULT 1,
    cb_threshold            INT DEFAULT 50,      -- 失败率阈值(%)
    cb_window_size          INT DEFAULT 10,
    cb_recovery_time_ms     INT DEFAULT 10000,
    cb_permitted_calls      INT DEFAULT 3,
    -- 限流器
    rl_enabled              TINYINT DEFAULT 1,
    rl_limit_for_period     INT DEFAULT 50,
    rl_refresh_period_ms    INT DEFAULT 1000,
    rl_timeout_ms           INT DEFAULT 500,
    -- 重试器
    rt_enabled              TINYINT DEFAULT 1,
    rt_max_attempts         INT DEFAULT 3,
    rt_wait_ms              INT DEFAULT 500,
    rt_exponential_backoff  TINYINT DEFAULT 0,
    rt_backoff_multiplier   DOUBLE DEFAULT 2.0
);

-- 服务性能指标
DROP TABLE IF EXISTS service_metrics;
CREATE TABLE service_metrics (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    service_id          BIGINT NOT NULL,
    timestamp           TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    cpu_usage           DOUBLE,
    memory_usage        DOUBLE,
    requests_per_second DOUBLE,
    avg_response_time   DOUBLE,
    error_rate          DOUBLE,
    active_connections  INT,
    uptime              BIGINT
);

-- 服务日志
DROP TABLE IF EXISTS service_log;
CREATE TABLE service_log (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    service_id      BIGINT NOT NULL,
    timestamp       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    level           VARCHAR(16),
    message         VARCHAR(1024),
    trace           VARCHAR(2048)
);
