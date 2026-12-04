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
        System.out.println("WeChatPartyDirectionTest PASSED");
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
