package com.ruoyi.crm.util;

import com.ruoyi.crm.domain.CrmOffer;
import com.ruoyi.crm.domain.CrmOfferRule;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 好价Offer/INQ 规则匹配：消费级/服务器、产品类型、产品品牌三条件同时满足。 */
public final class CrmOfferRuleMatcher {

    private static final Map<String, String> BRAND_ALIASES = new HashMap<>();
    private static final Map<String, String> TYPE_ALIASES = new HashMap<>();

    static {
        alias(BRAND_ALIASES, "NVIDIA", "NVIDIA", "NVIDA");
        alias(BRAND_ALIASES, "WESTERNDIGITAL", "WESTERNDIGITAL", "WD", "西数");
        alias(BRAND_ALIASES, "SKHYNIX", "SKHYNIX", "SK海力士", "海力士");
        alias(BRAND_ALIASES, "YMTC", "YMTC", "长江存储", "长存");
        alias(BRAND_ALIASES, "CXMT", "CXMT", "长鑫", "长鑫存储");
        alias(BRAND_ALIASES, "MELLANOX", "MELLANOX", "脉络思");
        alias(BRAND_ALIASES, "SOLIDIGM", "SOLIDIGM");
        alias(BRAND_ALIASES, "KINGSTON", "KINGSTON", "金士顿");
        alias(BRAND_ALIASES, "MICRON", "MICRON", "美光");
        alias(BRAND_ALIASES, "SAMSUNG", "SAMSUNG", "三星");
        alias(BRAND_ALIASES, "SEAGATE", "SEAGATE", "希捷");
        alias(BRAND_ALIASES, "TOSHIBA", "TOSHIBA", "东芝");
        alias(BRAND_ALIASES, "BROADCOM", "BROADCOM", "博通");
        alias(BRAND_ALIASES, "KIOXIA", "KIOXIA", "铠侠");
        alias(BRAND_ALIASES, "SANDISK", "SANDISK", "闪迪");
        alias(BRAND_ALIASES, "INTEL", "INTEL", "英特尔");
        alias(BRAND_ALIASES, "AMD", "AMD");

        alias(TYPE_ALIASES, "CPU", "CPU");
        alias(TYPE_ALIASES, "GPU", "GPU", "显卡");
        alias(TYPE_ALIASES, "RAM", "RAM", "内存");
        alias(TYPE_ALIASES, "SSD", "SSD", "固态硬盘", "固态");
        alias(TYPE_ALIASES, "HDD", "HDD", "机械硬盘", "机械");
        alias(TYPE_ALIASES, "MOTHERBOARD", "MOTHERBOARD", "主板");
        alias(TYPE_ALIASES, "NETWORKCARD", "NETWORKCARD", "网卡", "交换机");
        alias(TYPE_ALIASES, "光模块", "光模块");
        alias(TYPE_ALIASES, "颗粒", "颗粒");
    }

    private CrmOfferRuleMatcher() {
    }

    public static boolean matches(CrmOfferRule rule, CrmOffer offer) {
        return rule != null && offer != null
                && ruleEnabled(rule)
                && matchesSegment(rule.getUsageSegment(), offer.getUsageSegment())
                && matchesProductType(rule.getProductTypes(), offer.getProductType())
                && matchesBrand(rule.getBrands(), offer.getProductBrand());
    }

    public static boolean matchesAny(List<CrmOfferRule> rules, CrmOffer offer) {
        if (rules == null || rules.isEmpty()) {
            return false;
        }
        for (CrmOfferRule rule : rules) {
            if (matches(rule, offer)) {
                return true;
            }
        }
        return false;
    }

    private static boolean ruleEnabled(CrmOfferRule rule) {
        return rule.getEnabled() == null || rule.getEnabled() == 1;
    }

    private static boolean matchesSegment(String ruleSegment, String offerSegment) {
        String wanted = normalizeSegment(ruleSegment);
        if (wanted.isEmpty()) {
            return true;
        }
        return wanted.equals(normalizeSegment(offerSegment));
    }

    private static boolean matchesProductType(String ruleTypes, String offerType) {
        List<String> wanted = splitValues(ruleTypes);
        if (wanted.isEmpty()) {
            return true;
        }
        List<String> actual = splitValues(offerType);
        for (String ruleType : wanted) {
            if ("ALL".equalsIgnoreCase(ruleType)) {
                return true;
            }
            String expected = canonicalType(ruleType);
            for (String type : actual) {
                if (expected.equals(canonicalType(type))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean matchesBrand(String ruleBrands, String offerBrand) {
        List<String> wanted = splitValues(ruleBrands);
        if (wanted.isEmpty()) {
            return true;
        }
        String actual = canonicalBrand(offerBrand);
        if (actual.isEmpty()) {
            return false;
        }
        for (String ruleBrand : wanted) {
            if ("ALL".equalsIgnoreCase(ruleBrand)) {
                return true;
            }
            String expected = canonicalBrand(ruleBrand);
            if (!expected.isEmpty()
                    && (expected.equals(actual) || actual.contains(expected) || expected.contains(actual))) {
                return true;
            }
        }
        return false;
    }

    public static List<String> splitValues(String raw) {
        List<String> values = new ArrayList<>();
        if (StringUtils.isBlank(raw)) {
            return values;
        }
        for (String part : raw.split("[,，/、;；|]")) {
            String value = StringUtils.trimToEmpty(part);
            if (!value.isEmpty() && !values.contains(value)) {
                values.add(value);
            }
        }
        return values;
    }

    public static String joinValues(String raw) {
        return String.join(",", splitValues(raw));
    }

    /** Direction alias fallback for legacy supplier values. */  
    public static List<String> directionCandidates(String raw) {  
        List<String> list = new ArrayList<>();  
        String value = StringUtils.deleteWhitespace(StringUtils.defaultString(raw)).replace(",", "");  
        if (value.isEmpty()) {  
            return list;  
        }  
        addCandidate(list, value);  
        String aliased = value.replace("\u663e\u5361", "GPU");  
        addCandidate(list, aliased);  
        String body = aliased.replaceFirst("^[\u4e70\u5356]+", "");  
        if (!body.isEmpty()) {  
            addCandidate(list, body);  
        }  
        return list;  
    }  
  
    private static void addCandidate(List<String> list, String value) {  
        if (StringUtils.isNotBlank(value) && !list.contains(value)) {  
            list.add(value);  
        }  
    }  
  
    private static String normalizeSegment(String raw) {
        String value = normalizeToken(raw);
        if (value.isEmpty() || "ALL".equals(value) || "不限".equals(raw == null ? "" : raw.trim())) {
            return "";
        }
        if ("服务器".equals(value) || "服务".equals(value)) {
            return "服务器";
        }
        if ("消费级".equals(value) || "消费".equals(value)) {
            return "消费级";
        }
        return value;
    }

    private static String canonicalType(String raw) {
        String value = normalizeToken(raw);
        return TYPE_ALIASES.getOrDefault(value, value);
    }

    private static String canonicalBrand(String raw) {
        String value = normalizeToken(raw);
        if (value.isEmpty()) {
            return "";
        }
        return BRAND_ALIASES.getOrDefault(value, value);
    }

    private static String normalizeToken(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toUpperCase(Locale.ROOT)
                .replaceAll("[\\s,，/、;；|_\\-()（）\\[\\]]+", "");
    }

    private static void alias(Map<String, String> target, String canonical, String... values) {
        for (String value : Arrays.asList(values)) {
            target.put(normalizeToken(value), canonical);
        }
    }
}
