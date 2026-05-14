package com.seu.tap.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seu.tap.entity.ServiceMetrics;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface MetricsMapper extends BaseMapper<ServiceMetrics> {
    default List<ServiceMetrics> selectByService(Long serviceId, int limit) {
        return selectList(new QueryWrapper<ServiceMetrics>()
                .eq("service_id", serviceId)
                .orderByDesc("timestamp")
                .last("limit " + limit));
    }
}
