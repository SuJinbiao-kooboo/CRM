package com.ruoyi.crm.service;

import com.ruoyi.crm.domain.CrmOfferRule;

import java.util.List;
import java.util.Map;

/** 好价Offer/INQ 规则配置与字典同步。 */
public interface ICrmOfferRuleService {
    String RULE_TYPE_GOOD_OFFER = "GOOD_OFFER";
    String RULE_TYPE_INQ = "INQ";
    String DIRECTION_DICT_TYPE = "crm_supplier_cooperation_direction";

    List<CrmOfferRule> selectRuleList(String ruleType);

    CrmOfferRule selectRuleById(Long id);

    int insertRule(CrmOfferRule rule);

    int updateRule(CrmOfferRule rule);

    int deleteRuleByIds(Long[] ids);

    /** 按合作方向字典补齐缺失规则；已存在的规则不会被覆盖。 */
    int syncDirections(String ruleType);

    /** 启用规则按合作方向分组，供定时推送快速匹配。 */
    Map<String, List<CrmOfferRule>> selectActiveRuleMap(String ruleType);

    List<String> listProductTypeOptions();

    List<String> listBrandOptions();

    /** 合作方向是否属于该规则类型：好价Offer只允许含“买”，INQ只允许含“卖”。 */
    boolean isDirectionAllowed(String ruleType, String direction);
}
