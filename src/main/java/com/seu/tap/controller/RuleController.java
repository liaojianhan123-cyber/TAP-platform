package com.seu.tap.controller;

import com.seu.tap.common.Result;
import com.seu.tap.entity.TapRule;
import com.seu.tap.entity.TapService;
import com.seu.tap.mapper.RuleMapper;
import com.seu.tap.service.ServiceRegistryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.List;

/**
 * 规则管理 REST API(对应论文 3.2.1 表 1)。
 */
@RestController
@RequestMapping("/api/rules")
public class RuleController {

    @Autowired private RuleMapper ruleMapper;
    @Autowired private ServiceRegistryService registryService;

    @GetMapping
    public Result<List<TapRule>> list() {
        return Result.ok(ruleMapper.selectList(null));
    }

    @GetMapping("/{id}")
    public Result<TapRule> get(@PathVariable Long id) {
        return Result.ok(ruleMapper.selectById(id));
    }

    @PostMapping
    public Result<TapRule> create(@RequestBody TapRule rule) {
        rule.setCreateTime(new Date());
        rule.setUpdateTime(new Date());
        if (rule.getEnabled() == null) rule.setEnabled(1);
        ruleMapper.insert(rule);
        return Result.ok(rule);
    }

    @PutMapping("/{id}")
    public Result<TapRule> update(@PathVariable Long id, @RequestBody TapRule rule) {
        rule.setId(id);
        rule.setUpdateTime(new Date());
        ruleMapper.updateById(rule);
        return Result.ok(rule);
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        ruleMapper.deleteById(id);
        return Result.ok();
    }

    /** 部署规则:规则服务化 + 注册到 Dubbo */
    @PostMapping("/{id}/deploy")
    public Result<TapService> deploy(@PathVariable Long id) {
        return Result.ok(registryService.deployRule(id));
    }
}
