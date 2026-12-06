package com.ruoyi.crm.util;

import com.ruoyi.crm.domain.CrmOffer;
import com.ruoyi.crm.domain.CrmOfferRule;
import com.ruoyi.crm.domain.CrmSupplier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 好价Offer统一匹配器：从 {@code selectGoodOfferRows} 产出的好价Offer池中，
 * 按合作方向（只取含“买”的方向）及该方向的好价Offer规则筛选。
 *
 * <p>所有按合作方向+好价Offer规则匹配的场景共用这一套逻辑，避免多处规则不一致。</p>
 */
public final class CrmGoodOfferMatcher {

    private CrmGoodOfferMatcher() {
    }

    public static Match matchBuySide(CrmSupplier party, List<CrmOffer> goodRows,
                                     Map<String, List<CrmOfferRule>> ruleMap) {
        Match result = new Match();
        if (party == null || goodRows == null || goodRows.isEmpty()
                || ruleMap == null || ruleMap.isEmpty()) {
            return result;
        }
        Map<Long, CrmOffer> matched = new LinkedHashMap<>();
        for (String direction : SupplierDirectionUtils.split(party.getCooperationDirection())) {
            if (!SupplierDirectionUtils.hasSide(direction, SupplierDirectionUtils.BUY)) {
                continue;
            }
            List<CrmOfferRule> rules = ruleMap.get(direction);
            if (rules == null || rules.isEmpty()) {
                continue;
            }
            result.hasRule = true;
            for (CrmOffer offer : goodRows) {
                if (CrmOfferRuleMatcher.matchesAny(rules, offer)) {
                    matched.putIfAbsent(offer.getId(), offer);
                }
            }
        }
        result.offers = new ArrayList<>(matched.values());
        return result;
    }

    /** hasRule 表示该对象至少有一个含“买”的方向配置了好价Offer规则。 */
    public static final class Match {
        private boolean hasRule;
        private List<CrmOffer> offers = new ArrayList<>();

        public boolean hasRule() {
            return hasRule;
        }

        public List<CrmOffer> getOffers() {
            return offers;
        }
    }
}
