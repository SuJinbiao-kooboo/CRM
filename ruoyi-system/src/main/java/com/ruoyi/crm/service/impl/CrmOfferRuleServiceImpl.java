package com.ruoyi.crm.service.impl;

import com.ruoyi.common.core.domain.entity.SysDictData;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.crm.domain.CrmOfferRule;
import com.ruoyi.crm.mapper.CrmOfferRuleMapper;
import com.ruoyi.crm.service.ICrmOfferRuleService;
import com.ruoyi.crm.util.CrmOfferRuleMatcher;
import com.ruoyi.crm.util.SupplierDirectionUtils;
import com.ruoyi.system.service.ISysDictTypeService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class CrmOfferRuleServiceImpl implements ICrmOfferRuleService {

    @Autowired
    private CrmOfferRuleMapper ruleMapper;

    @Autowired
    private ISysDictTypeService dictTypeService;

    @Override
    public List<CrmOfferRule> selectRuleList(String ruleType) {
        String type = normalizeRuleType(ruleType);
        syncDirections(type);
        return ruleMapper.selectRuleList(type, sideForType(type));
    }

    @Override
    public CrmOfferRule selectRuleById(Long id) {
        return ruleMapper.selectRuleById(id);
    }

    @Override
    public int insertRule(CrmOfferRule rule) {
        normalizeAndValidate(rule);
        if (!isDirectionAllowed(rule.getRuleType(), rule.getDirection())) {
            throw new ServiceException(ruleDirectionHint(rule.getRuleType()));
        }
        if (ruleMapper.countByTypeAndDirection(rule.getRuleType(), rule.getDirection(), null) > 0) {
            throw new ServiceException("该规则类型下合作方向已存在：" + rule.getDirection());
        }
        String operator = currentOperator();
        rule.setCreateBy(operator);
        rule.setUpdateBy(operator);
        return ruleMapper.insertRule(rule);
    }

    @Override
    public int updateRule(CrmOfferRule rule) {
        if (rule == null || rule.getId() == null) {
            throw new ServiceException("规则ID不能为空");
        }
        CrmOfferRule existing = ruleMapper.selectRuleById(rule.getId());
        if (existing == null) {
            throw new ServiceException("规则不存在：" + rule.getId());
        }
        rule.setRuleType(existing.getRuleType());
        normalizeAndValidate(rule);
        if (!isDirectionAllowed(rule.getRuleType(), rule.getDirection())) {
            throw new ServiceException(ruleDirectionHint(rule.getRuleType()));
        }
        if (ruleMapper.countByTypeAndDirection(rule.getRuleType(), rule.getDirection(), rule.getId()) > 0) {
            throw new ServiceException("该规则类型下合作方向已存在：" + rule.getDirection());
        }
        rule.setUpdateBy(currentOperator());
        return ruleMapper.updateRule(rule);
    }

    @Override
    public int deleteRuleByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return ruleMapper.deleteRuleByIds(ids);
    }

    @Override
    public int syncDirections(String ruleType) {
        String type = normalizeRuleType(ruleType);
        List<SysDictData> directions = dictTypeService.selectDictDataByType(DIRECTION_DICT_TYPE);
        if (directions == null || directions.isEmpty()) {
            return 0;
        }
        int inserted = 0;
        for (SysDictData dict : directions) {
            if (dict == null || StringUtils.isBlank(dict.getDictLabel())) {
                continue;
            }
            if (!isDirectionAllowed(type, dict.getDictLabel().trim())) {
                continue;
            }
            CrmOfferRule rule = buildDefaultRule(type, dict.getDictLabel().trim(),
                    dict.getDictSort() == null ? 0 : dict.getDictSort().intValue());
            inserted += ruleMapper.insertRuleIgnore(rule);
        }
        return inserted;
    }

    @Override
    public Map<String, List<CrmOfferRule>> selectActiveRuleMap(String ruleType) {
        Map<String, List<CrmOfferRule>> result = new LinkedHashMap<>();
        String type = normalizeRuleType(ruleType);
        for (CrmOfferRule rule : ruleMapper.selectRuleList(type, sideForType(type))) {
            if ((rule.getEnabled() == null || rule.getEnabled() == 1)
                    && isDirectionAllowed(rule.getRuleType(), rule.getDirection())) {
                result.computeIfAbsent(rule.getDirection(), key -> new ArrayList<>()).add(rule);
            }
        }
        Map<String, List<CrmOfferRule>> aliases = new LinkedHashMap<>();  
        for (Map.Entry<String, List<CrmOfferRule>> entry : result.entrySet()) {  
            for (String candidate : CrmOfferRuleMatcher.directionCandidates(entry.getKey())) {  
                aliases.putIfAbsent(candidate, entry.getValue());  
            }  
        }  
        for (Map.Entry<String, List<CrmOfferRule>> entry : aliases.entrySet()) {  
            result.putIfAbsent(entry.getKey(), entry.getValue());  
        }  
        return result;
    }

    @Override
    public List<String> listProductTypeOptions() {
        return ruleMapper.selectDistinctProductTypes();
    }

    @Override
    public List<String> listBrandOptions() {
        return ruleMapper.selectDistinctBrands();
    }

    @Override
    public boolean isDirectionAllowed(String ruleType, String direction) {
        String type = normalizeRuleType(ruleType);
        if (RULE_TYPE_GOOD_OFFER.equals(type)) {
            return SupplierDirectionUtils.hasSide(direction, SupplierDirectionUtils.BUY);
        }
        if (RULE_TYPE_INQ.equals(type)) {
            return SupplierDirectionUtils.hasSide(direction, SupplierDirectionUtils.SELL);
        }
        return true;
    }

    private String ruleDirectionHint(String ruleType) {
        return RULE_TYPE_INQ.equals(normalizeRuleType(ruleType))
                ? "INQ规则只能配置含“卖”的合作方向"
                : "好价Offer规则只能配置含“买”的合作方向";
    }

    private String sideForType(String ruleType) {
        return RULE_TYPE_INQ.equals(normalizeRuleType(ruleType))
                ? SupplierDirectionUtils.SELL : SupplierDirectionUtils.BUY;
    }

    private void normalizeAndValidate(CrmOfferRule rule) {
        if (rule == null) {
            throw new ServiceException("规则不能为空");
        }
        rule.setRuleType(normalizeRuleType(rule.getRuleType()));
        rule.setDirection(StringUtils.trimToEmpty(rule.getDirection()));
        if (rule.getDirection().isEmpty()) {
            throw new ServiceException("请选择合作方向");
        }
        String segment = StringUtils.trimToEmpty(rule.getUsageSegment());
        if (!segment.isEmpty() && !"消费级".equals(segment) && !"服务器".equals(segment)) {
            throw new ServiceException("消费级/服务器只能选择消费级、服务器或留空");
        }
        rule.setUsageSegment(segment.isEmpty() ? null : segment);
        rule.setProductTypes(nullIfBlank(CrmOfferRuleMatcher.joinValues(rule.getProductTypes())));
        rule.setBrands(nullIfBlank(CrmOfferRuleMatcher.joinValues(rule.getBrands())));
        if (rule.getEnabled() == null) {
            rule.setEnabled(1);
        }
        if (rule.getDirectionSort() == null) {
            rule.setDirectionSort(0);
        }
    }

    private String normalizeRuleType(String ruleType) {
        String type = StringUtils.trimToEmpty(ruleType).toUpperCase(Locale.ROOT);
        if (type.isEmpty()) {
            return RULE_TYPE_GOOD_OFFER;
        }
        if (!RULE_TYPE_GOOD_OFFER.equals(type) && !RULE_TYPE_INQ.equals(type)) {
            throw new ServiceException("规则类型只能为GOOD_OFFER或INQ");
        }
        return type;
    }

    private CrmOfferRule buildDefaultRule(String ruleType, String direction, int sort) {
        CrmOfferRule rule = new CrmOfferRule();
        rule.setRuleType(ruleType);
        rule.setDirection(direction);
        rule.setDirectionSort(sort);
        rule.setEnabled(1);
        rule.setCreateBy("system");
        rule.setUpdateBy("system");

        String body = direction.replaceFirst("^[买卖]+", "");
        if (body.contains("消费级")) {
            rule.setUsageSegment("消费级");
        } else if (body.contains("服务器")) {
            rule.setUsageSegment("服务器");
        }

        String brandPart = "";
        int dash = body.indexOf('-');
        if (dash < 0) {
            dash = body.indexOf('－');
        }
        if (dash >= 0) {
            brandPart = body.substring(dash + 1).trim();
            body = body.substring(0, dash);
        } else if (body.contains("脉络思")) {
            brandPart = "脉络思";
        }

        String productType = detectProductType(body);
        if (productType != null) {
            rule.setProductTypes(productType);
        }
        String brand = normalizeDirectionBrand(brandPart);
        if (brand != null) {
            rule.setBrands(brand);
        }
        rule.setRemark("由合作方向字典自动生成，可按实际收发规则调整");
        return rule;
    }

    private String detectProductType(String body) {
        String value = body.toUpperCase(Locale.ROOT);
        if (value.contains("CPU")) return "CPU";
        if (value.contains("SSD")) return "SSD";
        if (value.contains("RAM")) return "RAM";
        if (value.contains("HDD")) return "HDD";
        if (value.contains("GPU") || value.contains("显卡")) return "GPU";
        if (value.contains("MOTHERBOARD") || value.contains("主板")) return "Motherboard";
        if (value.contains("NETWORKCARD") || value.contains("网卡") || value.contains("交换机")) {
            return "NetworkCard";
        }
        if (value.contains("光模块")) return "光模块";
        if (value.contains("颗粒")) return "颗粒";
        if (value.contains("ALL") || value.contains("全部")) return null;
        return null;
    }

    private String normalizeDirectionBrand(String raw) {
        String brand = StringUtils.trimToEmpty(raw);
        if (brand.isEmpty()) {
            return null;
        }
        String key = brand.toUpperCase(Locale.ROOT).replace(" ", "");
        switch (key) {
            case "NVIDA":
            case "NVIDIA":
                return "NVIDIA";
            case "WD":
                return "Western Digital";
            case "SKHYNIX":
                return "SK hynix";
            case "SAMSUNG":
                return "Samsung";
            case "MICRON":
                return "Micron";
            case "SOLIDIGM":
                return "Solidigm";
            case "KINGSTON":
                return "Kingston";
            case "KIOXIA":
                return "Kioxia";
            case "SANDISK":
                return "SanDisk";
            case "SEAGATE":
                return "Seagate";
            case "TOSHIBA":
                return "Toshiba";
            case "BROADCOM":
                return "Broadcom";
            case "YMTC":
                return "YMTC";
            case "长存":
                return "YMTC";
            case "长鑫":
                return "CXMT";
            case "脉络思":
            case "MELLANOX":
                return "Mellanox";
            default:
                return brand;
        }
    }

    private String nullIfBlank(String value) {
        return StringUtils.isBlank(value) ? null : value;
    }

    private String currentOperator() {
        try {
            return StringUtils.defaultIfBlank(SecurityUtils.getUsername(), "system");
        } catch (Exception e) {
            return "system";
        }
    }
}
