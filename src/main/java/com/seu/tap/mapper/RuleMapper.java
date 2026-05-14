package com.seu.tap.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seu.tap.entity.TapRule;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface RuleMapper extends BaseMapper<TapRule> {
}
