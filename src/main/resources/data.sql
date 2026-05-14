-- 示例规则:温度超过 30 度,自动打开空调(高频)
INSERT INTO tap_rule (name, description, trigger_type, trigger_condition, action_type, action, priority, frequency_level, enabled)
VALUES ('AutoAirConditioner', '温度高于30度自动开空调', 'DEVICE', 'temperature > 30', 'DEVICE', 'turnOn(airConditioner)', 1, 'HIGH', 1);

-- 示例规则:晚上 10 点关闭客厅灯(低频)
INSERT INTO tap_rule (name, description, trigger_type, trigger_condition, action_type, action, priority, frequency_level, enabled)
VALUES ('NightLightOff', '晚10点关闭客厅灯', 'TIMER', 'time == 22:00', 'DEVICE', 'turnOff(livingRoomLight)', 5, 'LOW', 1);
