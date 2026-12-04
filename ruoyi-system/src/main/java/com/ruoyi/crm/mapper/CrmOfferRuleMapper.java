package com.ruoyi.crm.mapper;

import com.ruoyi.crm.domain.CrmOfferRule;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 好价Offer/INQ 规则 Mapper。 */
public interface CrmOfferRuleMapper {
    List<CrmOfferRule> selectRuleList(@Param("ruleType") String ruleType,
                                      @Param("directionSide") String directionSide);

    CrmOfferRule selectRuleById(Long id);

    int countByTypeAndDirection(@Param("ruleType") String ruleType,
                                @Param("direction") String direction,
                                @Param("excludeId") Long excludeId);

    int insertRule(CrmOfferRule rule);

    /** 字典同步：已存在同类型同方向时跳过，不覆盖用户已调整的条件。 */
    int insertRuleIgnore(CrmOfferRule rule);

    int updateRule(CrmOfferRule rule);

    int deleteRuleByIds(Long[] ids);

    List<String> selectDistinctProductTypes();

    List<String> selectDistinctBrands();
}
