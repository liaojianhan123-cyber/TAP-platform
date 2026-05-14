package com.seu.tap.mapper;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seu.tap.entity.TapService;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface ServiceMapper extends BaseMapper<TapService> {

    default List<TapService> selectByStatus(String status) {
        return selectList(new QueryWrapper<TapService>().eq("status", status));
    }
}
