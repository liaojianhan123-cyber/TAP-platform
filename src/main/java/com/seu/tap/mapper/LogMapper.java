package com.seu.tap.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seu.tap.entity.ServiceLog;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface LogMapper extends BaseMapper<ServiceLog> {
    default List<ServiceLog> selectByService(Long serviceId, int limit) {
        return selectList(new QueryWrapper<ServiceLog>()
                .eq("service_id", serviceId)
                .orderByDesc("timestamp")
                .last("limit " + limit));
    }
}
