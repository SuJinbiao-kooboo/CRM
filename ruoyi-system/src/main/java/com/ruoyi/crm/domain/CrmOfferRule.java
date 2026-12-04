package com.ruoyi.crm.domain;

import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;

/**
 * 好价Offer/INQ 规则：按供应商合作方向配置产品适用范围。
 *
 * <p>usageSegment、productTypes、brands 三个条件之间为 AND，同一字段内多个值为 OR；
 * 字段为空表示该条件不限制。</p>
 */
@Data
public class CrmOfferRule extends BaseEntity {
    private static final long serialVersionUID = 1L;

    private Long id;
    /** 规则类型：GOOD_OFFER=好价Offer规则，INQ=INQ规则 */
    private String ruleType;
    /** 合作方向（字典 crm_supplier_cooperation_direction 的 dict_label） */
    private String direction;
    /** 消费级 / 服务器；为空表示不限 */
    private String usageSegment;
    /** 产品类型，多个用逗号分隔；为空表示不限 */
    private String productTypes;
    /** 产品品牌，多个用逗号分隔；为空表示不限 */
    private String brands;
    /** 是否启用：1启用，0停用 */
    private Integer enabled;
    /** 合作方向字典排序，用于列表稳定排序 */
    private Integer directionSort;
}
