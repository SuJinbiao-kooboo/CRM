package com.ruoyi.crm.util;

import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 供应商合作方向的买卖方向解析。
 *
 * <p>合作方向形如“买服务器CPU”“卖服务器CPU”“买卖服务器RAM-Samsung”。
 * “买”表示对方从我方采购，Offer/客户推送只能发给含“买”的方向；
 * “卖”表示对方向我方供货，INQ/供应商询价只能发给含“卖”的方向。</p>
 */
public final class SupplierDirectionUtils {

    public static final String BUY = "买";
    public static final String SELL = "卖";

    private SupplierDirectionUtils() {
    }

    public static List<String> split(String raw) {
        List<String> values = new ArrayList<>();
        if (StringUtils.isBlank(raw)) {
            return values;
        }
        for (String part : raw.split("[,，]")) {
            String value = StringUtils.trimToEmpty(part);
            if (!value.isEmpty() && !values.contains(value)) {
                values.add(value);
            }
        }
        return values;
    }

    /** 去掉方向前面的“买”“卖”“买卖”前缀，保留产品/品牌部分。 */
    public static String stripTradeSide(String raw) {
        return StringUtils.trimToEmpty(raw).replaceFirst("^[买卖]+", "");
    }

    /** 方向是否包含指定买卖方向；“买卖”同时包含买和卖。 */
    public static boolean hasSide(String raw, String side) {
        if (StringUtils.isBlank(raw) || StringUtils.isBlank(side)) {
            return false;
        }
        String value = StringUtils.trimToEmpty(raw);
        int index = 0;
        boolean found = false;
        while (index < value.length()) {
            char c = value.charAt(index);
            if (c != '买' && c != '卖') {
                break;
            }
            if (c == side.charAt(0)) {
                found = true;
            }
            index++;
        }
        return found;
    }

    public static boolean isAllProduct(String raw) {
        String value = stripTradeSide(raw);
        return "ALL".equalsIgnoreCase(value)
                || "全部产品".equals(value)
                || "全部".equals(value);
    }

    public static String normalizeForCompare(String raw) {
        return stripTradeSide(raw).toUpperCase(Locale.ROOT).replace(" ", "");
    }
}
