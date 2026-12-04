package com.ruoyi.crm.util;

import com.ruoyi.crm.domain.CrmOffer;

import java.util.Collection;
import java.util.Locale;

/**
 * Offer 产品类型判断的统一入口。
 *
 * <p>复制 Offer、好价 Offer 推送、微信任务选品都使用这里的方法，避免 CPU 默认全选逻辑
 * 在不同入口各自实现后出现偏差。</p>
 */
public final class OfferProductTypeUtils {

    private OfferProductTypeUtils() {
    }

    public static boolean isCpuProductType(String productType) {
        if (productType == null || productType.trim().isEmpty()) {
            return false;
        }
        for (String value : productType.split("[,，/、;；\\s]+")) {
            String normalized = value.trim().toUpperCase(Locale.ROOT);
            if ("CPU".equals(normalized) || "服务器CPU".equals(normalized) || "消费级CPU".equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    /** 料号组内任意一条记录是 CPU 即视为 CPU 默认全选。 */
    public static boolean containsCpu(Collection<CrmOffer> offers) {
        if (offers == null || offers.isEmpty()) {
            return false;
        }
        for (CrmOffer offer : offers) {
            if (offer != null && isCpuProductType(offer.getProductType())) {
                return true;
            }
        }
        return false;
    }
}
