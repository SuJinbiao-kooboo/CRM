package com.ruoyi.crm.util;

import com.ruoyi.crm.domain.OfferTextLine;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

/** Offer 复制与微信发送的唯一文本生成器。 */
public final class OfferTextFormatter {

    private static final String[] EXTRA_FIELDS = {"supplierCode", "productDetail", "deliveryTime", "dc", "spec"};
    private static final String[] EXTRA_HEADERS = {"Supplier", "Detail", "Delivery", "DC", "Spec"};

    private OfferTextFormatter() {
    }

    public static String formatSendText(List<OfferTextLine> lines, boolean includePrice, List<String> extraFields) {
        return withOfferHeader(formatData(lines, includePrice, extraFields));
    }

    /** 供应商询价（INQ）文本：不带价格列，前缀为 INQ。 */
    public static String formatInqSendText(List<OfferTextLine> lines, List<String> extraFields) {
        List<OfferTextLine> rows = lines == null ? new ArrayList<OfferTextLine>() : new ArrayList<>(lines);
        if (rows.isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder("Part No.\tQty");
        for (int i = 0; i < EXTRA_FIELDS.length; i++) {
            if (extraFields != null && extraFields.contains(EXTRA_FIELDS[i])) {
                text.append('\t').append(EXTRA_HEADERS[i]);
            }
        }
        rows.sort(Comparator.comparing(row -> empty(row.getPartNumber())));
        for (OfferTextLine row : rows) {
            text.append('\n').append(formatRow(row, false, extraFields));
        }
        return withInqHeader(text.toString());
    }

    public static String withOfferHeader(String data) {
        return withOfferHeader(data, new Date());
    }

    public static String withOfferHeader(String data, Date date) {
        String body = data == null ? "" : data;
        if (hasSendHeader(body)) {
            return body;
        }
        return "M&E " + new SimpleDateFormat("yyyy-MM-dd").format(date) + " Offer：\n" + body;
    }

    public static String withInqHeader(String data) {
        return withInqHeader(data, new Date());
    }

    public static String withInqHeader(String data, Date date) {
        String body = data == null ? "" : data;
        if (hasSendHeader(body)) {
            return body;
        }
        return "M&E " + new SimpleDateFormat("yyyy-MM-dd").format(date) + " INQ：\n" + body;
    }

    private static boolean hasSendHeader(String text) {
        return text.matches("(?s)^M&E\\s+\\d{4}-\\d{2}-\\d{2}\\s+(Offer|INQ)：.*");
    }

    /** 去掉文本开头已有的 M&E 日期头和数据表头，避免合并发送时重复。 */
    public static String stripSendHeader(String text) {
        if (text == null) {
            return "";
        }
        String[] lines = text.split("\\R", -1);
        int start = 0;
        if (lines.length > 0 && lines[0].matches("^M&E\\s+\\d{4}-\\d{2}-\\d{2}\\s+(Offer|INQ)：\\s*$")) {
            start = 1;
        }
        if (start < lines.length && lines[start].trim().startsWith("Part No.")) {
            start++;
        }
        if (start == 0) {
            return text;
        }
        StringBuilder body = new StringBuilder();
        for (int i = start; i < lines.length; i++) {
            if (body.length() > 0) {
                body.append('\n');
            }
            body.append(lines[i]);
        }
        return body.toString();
    }

    public static String formatData(List<OfferTextLine> source, boolean includePrice, List<String> extraFields) {
        List<OfferTextLine> rows = source == null ? new ArrayList<OfferTextLine>() : new ArrayList<>(source);
        if (rows.isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder("Part No.\tQty");
        if (includePrice) {
            text.append("\tPrice");
        }
        for (int i = 0; i < EXTRA_FIELDS.length; i++) {
            if (extraFields != null && extraFields.contains(EXTRA_FIELDS[i])) {
                text.append('\t').append(EXTRA_HEADERS[i]);
            }
        }
        rows.sort(Comparator.comparing((OfferTextLine row) -> empty(row.getBrand()).isEmpty())
                .thenComparing(row -> empty(row.getBrand()))
                .thenComparing(row -> empty(row.getPartNumber())));
        String previousBrand = null;
        for (OfferTextLine row : rows) {
            String brand = empty(row.getBrand());
            if (!brand.equals(previousBrand)) {
                if (previousBrand == null) {
                    text.append('\n');
                } else {
                    text.append("\n\n");
                }
                previousBrand = brand;
                if (!brand.isEmpty()) {
                    text.append(brand);
                }
            }
            text.append('\n').append(formatRow(row, includePrice, extraFields));
        }
        return text.toString();
    }

    public static String formatRow(OfferTextLine row, boolean includePrice, List<String> extraFields) {
        if (row == null) {
            return "";
        }
        if (row.getRawLine() != null && !row.getRawLine().trim().isEmpty()) {
            return row.getRawLine();
        }
        StringBuilder line = new StringBuilder(empty(row.getPartNumber())).append('\t')
                .append(row.getQuantity() == null ? "" : row.getQuantity() + "pcs");
        if (includePrice) {
            line.append('\t').append(row.getPrice() == null ? "" : price(row.getPrice()) + "USD");
        }
        for (int i = 0; i < EXTRA_FIELDS.length; i++) {
            if (extraFields == null || !extraFields.contains(EXTRA_FIELDS[i])) {
                continue;
            }
            line.append('\t').append(extraValue(row, EXTRA_FIELDS[i]));
        }
        return line.toString();
    }

    private static String extraValue(OfferTextLine row, String field) {
        if ("supplierCode".equals(field)) return empty(row.getSupplierCode());
        if ("productDetail".equals(field)) return empty(row.getProductDetail());
        if ("deliveryTime".equals(field)) return empty(row.getDeliveryTime());
        if ("dc".equals(field)) return empty(row.getDc());
        if ("spec".equals(field)) return empty(row.getSpec());
        return "";
    }

    private static String price(Double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private static String empty(String value) {
        return value == null ? "" : value.trim();
    }
}
