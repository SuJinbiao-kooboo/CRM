package com.ruoyi.quartz.task;

import com.ruoyi.crm.domain.CrmOffer;
import com.ruoyi.crm.domain.CrmOfferRule;
import com.ruoyi.crm.domain.CrmSupplier;
import com.ruoyi.crm.mapper.CrmSupplierMapper;
import com.ruoyi.crm.service.ICrmOfferRuleService;
import com.ruoyi.crm.service.ICrmOfferService;
import com.ruoyi.crm.util.CrmOfferRuleMatcher;
import com.ruoyi.crm.util.SupplierDirectionUtils;
import com.ruoyi.wexinAuto.service.WeChatOfferTaskService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 好价Offer供应商采购群推送：每天 10:30、12:00、14:00、16:00、18:00 执行。
 *
 * <p>先取“复制Offer”同口径的全部待推送Offer（最近2天去重料号、CPU默认全选、其余按价格优势选中），
 * 再按供应商合作方向过滤：只取含“买”的方向，然后按方向规则匹配消费级/服务器、产品类型、产品品牌。
 * 同一供应商匹配到的Offer生成一份完整文本；文本完全相同的多个供应商合并成一条任务，发送目标合并去重。</p>
 */
@Slf4j
@Component("supplierGoodOfferScheduler")
public class SupplierGoodOfferScheduler {

    private static final int RECENT_DAYS = 2;
    private static final String RULE_TYPE = ICrmOfferRuleService.RULE_TYPE_GOOD_OFFER;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter RUN_KEY = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    private final ICrmOfferService offerService;
    private final ICrmOfferRuleService offerRuleService;
    private final CrmSupplierMapper supplierMapper;
    private final WeChatOfferTaskService taskService;

    public SupplierGoodOfferScheduler(ICrmOfferService offerService,
                                      ICrmOfferRuleService offerRuleService,
                                      CrmSupplierMapper supplierMapper,
                                      WeChatOfferTaskService taskService) {
        this.offerService = offerService;
        this.offerRuleService = offerRuleService;
        this.supplierMapper = supplierMapper;
        this.taskService = taskService;
    }

    /** Quartz 入口：单组失败不影响其他组。 */
    public void pushGoodOffers() {
        try {
            offerRuleService.syncDirections(RULE_TYPE);
        } catch (Exception e) {
            log.warn("好价Offer规则同步合作方向失败，将继续使用已有规则: {}", e.getMessage());
        }

        List<CrmOffer> goodRows = offerService.selectGoodOfferRows(RECENT_DAYS);
        if (goodRows == null || goodRows.isEmpty()) {
            log.info("好价Offer供应商推送：最近{}天没有达到复制Offer自动勾选条件的料号", RECENT_DAYS);
            return;
        }
        Map<String, List<CrmOfferRule>> ruleMap = offerRuleService.selectActiveRuleMap(RULE_TYPE);
        if (ruleMap.isEmpty()) {
            log.info("好价Offer供应商推送：没有启用的好价Offer规则");
            return;
        }
        List<CrmSupplier> suppliers = supplierMapper.selectGoodOfferSuppliers();
        if (suppliers == null || suppliers.isEmpty()) {
            log.info("好价Offer供应商推送：没有含“买”方向、配置采购群且合作等级S/A/B的启用供应商");
            return;
        }

        Map<String, OfferContentGroup> contentGroups = new LinkedHashMap<>();
        int skippedNoBuyDirection = 0;
        int skippedNoRule = 0;
        int skippedNoOffer = 0;
        for (CrmSupplier supplier : suppliers) {
            List<String> buyDirections = new ArrayList<>();
            for (String direction : SupplierDirectionUtils.split(supplier.getCooperationDirection())) {
                if (SupplierDirectionUtils.hasSide(direction, SupplierDirectionUtils.BUY)) {
                    buyDirections.add(direction);
                }
            }
            if (buyDirections.isEmpty()) {
                skippedNoBuyDirection++;
                continue;
            }

            Map<Long, CrmOffer> matched = new LinkedHashMap<>();
            boolean hasRule = false;
            for (String direction : buyDirections) {
                List<CrmOfferRule> directionRules = ruleMap.get(direction);
                if (directionRules == null || directionRules.isEmpty()) {
                    continue;
                }
                hasRule = true;
                for (CrmOffer offer : goodRows) {
                    if (CrmOfferRuleMatcher.matchesAny(directionRules, offer)) {
                        matched.put(offer.getId(), offer);
                    }
                }
            }
            if (!hasRule) {
                skippedNoRule++;
                continue;
            }
            if (matched.isEmpty()) {
                skippedNoOffer++;
                continue;
            }
            String content = offerService.buildCopyText(new ArrayList<>(matched.values()),
                    Collections.<String>emptyList());
            contentGroups.computeIfAbsent(content, key -> new OfferContentGroup()).suppliers.add(supplier);
        }

        String runKey = LocalDateTime.now(ZONE).format(RUN_KEY);
        int created = 0;
        int duplicates = 0;
        int failed = 0;
        for (Map.Entry<String, OfferContentGroup> entry : contentGroups.entrySet()) {
            List<CrmSupplier> groupSuppliers = entry.getValue().suppliers;
            try {
                Map<String, Object> result = taskService.createSupplierGoodOfferTask(
                        groupSuppliers, entry.getKey(), runKey);
                created += number(result.get("created"));
                duplicates += number(result.get("duplicates"));
                log.info("好价Offer任务生成: suppliers={}, targets={}, status={}",
                        groupSuppliers.size(), result.get("targetCount"), result.get("handleStatus"));
            } catch (Exception e) {
                failed++;
                log.error("好价Offer任务生成失败: suppliers={}", groupSuppliers.size(), e);
            }
        }
        log.info("好价Offer供应商推送完成: runKey={}, goodOffers={}, suppliers={}, contentGroups={}, created={}, "
                        + "duplicates={}, noBuyDirection={}, noRule={}, noMatchedOffer={}, failed={}",
                runKey, goodRows.size(), suppliers.size(), contentGroups.size(), created, duplicates,
                skippedNoBuyDirection, skippedNoRule, skippedNoOffer, failed);
    }

    private int number(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    private static final class OfferContentGroup {
        private final List<CrmSupplier> suppliers = new ArrayList<>();
    }
}
