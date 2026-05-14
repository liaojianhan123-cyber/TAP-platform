package com.seu.tap.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seu.tap.entity.GovernorConfig;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface GovernorConfigMapper extends BaseMapper<GovernorConfig> {

    default GovernorConfig selectByServiceId(Long serviceId) {
        return selectOne(new QueryWrapper<GovernorConfig>().eq("service_id", serviceId));
    }
}
