package com.ruoyi.wexinAuto.service;

import java.util.Set;

/** 合作方向回归：买卖ALL 必须覆盖 Motherboard 等非白名单类型。 */
public class WeChatPartyDirectionTest {

    public static void main(String[] args) {
        WeChatPartyService service = new WeChatPartyService(null, null);
        Set<String> motherboard = service.directionTokens("Motherboard", "SuperMicro");
        assertTrue(!motherboard.isEmpty(), "Motherboard 应能生成合作方向令牌");
        assertTrue(service.matchesDirection("买卖ALL", motherboard, "卖"), "买卖ALL 应匹配 Motherboard 的供应商询价");
        assertTrue(service.matchesDirection("买卖ALL", motherboard, "买"), "买卖ALL 应匹配 Motherboard 的客户推送");
        assertTrue(service.matchesDirection("买Motherboard", motherboard, "买"), "买Motherboard 应匹配 Motherboard 的客户推送");
        assertTrue(!service.matchesDirection("买Motherboard", motherboard, "卖"), "买Motherboard 不应匹配 Motherboard 的供应商询价");
        Set<String> unknown = service.directionTokens("Switch", null);
        assertTrue(!unknown.isEmpty(), "未识别类型也应保留全部产品令牌");
        assertTrue(service.matchesDirection("买卖ALL", unknown, "卖"), "未识别类型仍应匹配买卖ALL");
        assertTrue(!service.matchesDirection("买Switch", unknown, "买"), "未识别类型不应匹配具体产品方向");
        Set<String> other = service.directionTokens("其他", null);
        assertTrue(other.isEmpty(), "其他类型仍走人工复核");
        Set<String> intelSsd = service.directionTokens("SSD", "Intel");
        assertTrue(service.matchesDirection("卖服务器SSD-Solidigm", intelSsd, "卖"),
                "Intel SSD 应匹配 Solidigm 供应商");
        assertTrue(service.matchesDirection("卖服务器SSD-Intel", intelSsd, "卖"),
                "Intel SSD 应匹配 Intel 供应商");
        assertTrue(!service.matchesDirection("买服务器SSD-Solidigm", intelSsd, "卖"),
                "买方方向不应匹配供应商询价");
        Set<String> solidigmSsd = service.directionTokens("SSD", "Solidigm");
        assertTrue(service.matchesDirection("卖服务器SSD-Intel", solidigmSsd, "卖"),
                "Solidigm SSD 应匹配 Intel 供应商");
        Set<String> samsungSsd = service.directionTokens("SSD", "Samsung");
        assertTrue(service.matchesDirection("卖服务器SSD-Samsung", samsungSsd, "卖"),
                "服务器SSD-品牌方向应匹配");
        Set<String> kingstonSsd = service.directionTokens("SSD", "Kingston");
        assertTrue(service.matchesDirection("卖服务器SSD-Kingston", kingstonSsd, "卖"),
                "品牌比较应忽略大小写");
        System.out.println("WeChatPartyDirectionTest PASSED");
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
