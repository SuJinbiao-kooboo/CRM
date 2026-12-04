package com.ruoyi.wexinAuto.service;

import com.ruoyi.crm.domain.CrmSupplier;
import com.ruoyi.crm.mapper.CrmSupplierMapper;
import com.ruoyi.crm.util.SupplierDirectionUtils;
import com.ruoyi.wexinAuto.config.WeChatAutomationConfig;
import com.ruoyi.wexinAuto.model.PartyMatch;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 供应商群映射、我方成员识别和合作方向收件人筛选。 */
@Service
public class WeChatPartyService {

    /** 未关联聊天对象的固定供应商编码；该供应商只用于兜底归档，不参与自动选群和手工群发。 */
    public static final String UNLINKED_SUPPLIER_CODE = "UNLINKED";

    private final CrmSupplierMapper supplierMapper;
    private final WeChatAutomationConfig config;

    public WeChatPartyService(CrmSupplierMapper supplierMapper, WeChatAutomationConfig config) {
        this.supplierMapper = supplierMapper;
        this.config = config;
    }

    public PartyMatch resolve(String chatName) {
        String name = StringUtils.trimToEmpty(chatName);
        if (name.isEmpty()) {
            return PartyMatch.of(PartyMatch.UNMAPPED, "群名为空，无法映射交易对手");
        }
        String normalizedName = normalizeGroupName(name);
        List<CrmSupplier> matched = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        CrmSupplier unlinkedSupplier = null;
        for (CrmSupplier supplier : supplierMapper.selectAllForWeChat()) {
            if (isUnlinkedSupplier(supplier)) {
                unlinkedSupplier = supplier;
            }
            if (containsGroup(supplier.getSalesGroup(), normalizedName)
                    || containsGroup(supplier.getPurchaseGroup(), normalizedName)) {
                if (supplier.getId() != null && seen.add(supplier.getId())) {
                    matched.add(supplier);
                }
            }
        }
        if (matched.isEmpty()) {
            if (isUsableSupplier(unlinkedSupplier)) {
                return PartyMatch.ok(unlinkedSupplier);
            }
            return PartyMatch.of(PartyMatch.UNMAPPED, "群未映射到供应商档案");
        }
        if (matched.size() > 1) {
            return PartyMatch.of(PartyMatch.AMBIGUOUS, "群同时映射到多个供应商档案，已停止自动处理");
        }
        CrmSupplier supplier = matched.get(0);
        if (supplier.getStatus() == null || supplier.getStatus() != 1) {
            return PartyMatch.of(PartyMatch.INACTIVE, "供应商档案已停用");
        }
        if (StringUtils.isBlank(supplier.getSupplierCode())) {
            return PartyMatch.of(PartyMatch.MISSING_CODE, "供应商档案缺少供应商编码");
        }
        return PartyMatch.ok(supplier);
    }

    public boolean isSelf(String sender) {
        String value = StringUtils.trimToEmpty(sender);
        for (String name : config.selfNames()) {
            if (name.equalsIgnoreCase(value)) {
                return true;
            }
        }
        return false;
    }

    /** 内部 Offer 转发群：我方成员把供应商私聊的 INQ/OFFER 转发进群，发送人始终是我方。 */
    public boolean isInternalOfferChat(String chatName) {
        return config.isInternalOfferChat(chatName);
    }

    /**
     * 内部群消息按首行、末行的供应商名称/简称/别名做模糊匹配。
     * 首行优先，其次末行；同一行内按供应商 id 升序取第一个命中，命中即返回。
     */
    public CrmSupplier matchSupplierFromMessage(String content) {
        List<String> lines = nonEmptyLines(content);
        if (lines.isEmpty()) {
            return null;
        }
        CrmSupplier first = matchSupplierLine(lines.get(0));
        if (first != null) {
            return first;
        }
        String last = lines.get(lines.size() - 1);
        return last.equals(lines.get(0)) ? null : matchSupplierLine(last);
    }

    /** 单行模糊匹配：供应商全称、简称、公司别名（支持 , ， / 、 ; 分隔）任一被该行包含即命中。 */
    public CrmSupplier matchSupplierLine(String line) {
        String text = normalizeText(line);
        if (text.length() < 2) {
            return null;
        }
        List<CrmSupplier> suppliers = new ArrayList<>(supplierMapper.selectAllForWeChat());
        suppliers.sort(Comparator.comparing(CrmSupplier::getId, Comparator.nullsLast(Long::compareTo)));
        for (CrmSupplier supplier : suppliers) {
            if (isUnlinkedSupplier(supplier) || !isUsableSupplier(supplier)) {
                continue;
            }
            for (String candidate : supplierKeys(supplier)) {
                String key = normalizeText(candidate);
                if (key.length() >= 2 && text.contains(key)) {
                    return supplier;
                }
            }
        }
        return null;
    }

    private List<String> supplierKeys(CrmSupplier supplier) {
        List<String> keys = new ArrayList<>();
        addKey(keys, supplier.getSupplierName());
        addKey(keys, supplier.getSupplierShortName());
        String aliases = supplier.getSupplierAlias();
        if (StringUtils.isNotBlank(aliases)) {
            for (String alias : aliases.split("[,，/、;；|]")) {
                addKey(keys, alias);
            }
        }
        return keys;
    }

    private void addKey(List<String> keys, String value) {
        String key = StringUtils.trimToEmpty(value);
        if (key.length() >= 2 && !keys.contains(key)) {
            keys.add(key);
        }
    }

    private List<String> nonEmptyLines(String content) {
        List<String> lines = new ArrayList<>();
        if (StringUtils.isBlank(content)) {
            return lines;
        }
        for (String raw : content.replace("\r", "\n").split("\n")) {
            String value = StringUtils.trimToEmpty(raw);
            if (!value.isEmpty() && !value.startsWith("<")) {
                lines.add(value);
            }
        }
        return lines;
    }

    private String normalizeText(String raw) {
        return StringUtils.trimToEmpty(raw)
                .replace('\u00A0', ' ')
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    public List<CrmSupplier> directionTargets(String productType, String brand,
                                              String groupField, Long excludeSupplierId) {
        Set<String> wanted = directionTokens(productType, brand);
        List<CrmSupplier> out = new ArrayList<>();
        if (wanted.isEmpty()) {
            return out;
        }
        String side = "sales".equalsIgnoreCase(groupField)
                ? SupplierDirectionUtils.SELL : SupplierDirectionUtils.BUY;
        for (CrmSupplier supplier : supplierMapper.selectAllForWeChat()) {
            if (isUnlinkedSupplier(supplier)) {
                continue;
            }
            if (excludeSupplierId != null && excludeSupplierId.equals(supplier.getId())) {
                continue;
            }
            if (supplier.getStatus() == null || supplier.getStatus() != 1
                    || StringUtils.isBlank(supplier.getSupplierCode())) {
                continue;
            }
            String groups = "sales".equalsIgnoreCase(groupField)
                    ? supplier.getSalesGroup() : supplier.getPurchaseGroup();
            if (groups(groups).isEmpty() || !matchesDirection(supplier.getCooperationDirection(), wanted, side)) {
                continue;
            }
            out.add(supplier);
        }
        return out;
    }

    /** 是否为未关联兜底供应商。 */
    public boolean isUnlinkedSupplier(CrmSupplier supplier) {
        return supplier != null && UNLINKED_SUPPLIER_CODE.equalsIgnoreCase(
                StringUtils.trimToEmpty(supplier.getSupplierCode()));
    }

    /** 是否为未关联兜底匹配结果。 */
    public boolean isUnlinkedSupplier(PartyMatch match) {
        return match != null && match.isOk() && isUnlinkedSupplier(match.getSupplier());
    }

    /**
     * 记录微信自动录入时实际使用的聊天对象和发言人。
     * 同一供应商、聊天对象、发言人的组合只保留一条，并刷新最后出现时间。
     */
    public void recordSource(CrmSupplier supplier, String chatName, String sender) {
        if (supplier == null || supplier.getId() == null) {
            return;
        }
        String chat = StringUtils.trimToEmpty(chatName);
        if (chat.isEmpty()) {
            return;
        }
        String speaker = StringUtils.defaultIfBlank(StringUtils.trimToEmpty(sender), "未知");
        supplierMapper.upsertWeChatSource(supplier.getId(), chat, speaker);
    }

    private boolean isUsableSupplier(CrmSupplier supplier) {
        return supplier != null && supplier.getStatus() != null && supplier.getStatus() == 1
                && StringUtils.isNotBlank(supplier.getSupplierCode());
    }

    public boolean matchesDirection(String supplierDirections, Set<String> wanted) {
        return matchesDirection(supplierDirections, wanted, null);
    }

    /**
     * 合作方向按“买/卖”分边后匹配产品范围：销售群/供应商询价只找含“卖”的方向，
     * 采购群/客户推送只找含“买”的方向；传空 side 时保持旧行为。
     */
    public boolean matchesDirection(String supplierDirections, Set<String> wanted, String side) {
        if (wanted == null || wanted.isEmpty()) {
            return false;
        }
        for (String raw : split(supplierDirections)) {
            if (StringUtils.isNotBlank(side) && !SupplierDirectionUtils.hasSide(raw, side)) {
                continue;
            }
            String direction = SupplierDirectionUtils.stripTradeSide(raw);
            if ("全部产品".equals(direction) || "ALL".equalsIgnoreCase(direction)) {
                return true;
            }
            if (containsIgnoreCase(wanted, direction)) {
                return true;
            }
        }
        return false;
    }

    private boolean containsIgnoreCase(Set<String> values, String target) {
        for (String value : values) {
            if (value != null && value.equalsIgnoreCase(target)) {
                return true;
            }
        }
        return false;
    }

    public Set<String> directionTokens(String productType, String brand) {
        Set<String> tokens = new LinkedHashSet<>();
        String type = StringUtils.trimToEmpty(productType).toUpperCase(Locale.ROOT);
        if (type.isEmpty() || "其他".equals(type) || "未知".equals(type)
                || "OTHER".equals(type) || "UNKNOWN".equals(type)) {
            return tokens;
        }
        String normalizedBrand = normalizeBrand(brand);
        if (type.contains("SSD")) {
            tokens.add("服务器SSD");
            tokens.add("消费级SSD");
            if (!normalizedBrand.isEmpty()) {
                for (String brandToken : ssdBrandTokens(normalizedBrand)) {
                    tokens.add("服务器SSD-" + brandToken);
                    tokens.add("消费级SSD-" + brandToken);
                    tokens.add("SSD-" + brandToken);
                }
            }
        }
        if (type.contains("CPU")) {
            tokens.add("服务器CPU");
            tokens.add("消费级CPU");
        }
        if (type.contains("RAM") || type.contains("MEMORY")) {
            tokens.add("消费级RAM");
            if (!normalizedBrand.isEmpty()) {
                tokens.add("服务器RAM-" + normalizedBrand);
            } else {
                tokens.addAll(Arrays.asList("服务器RAM-Samsung", "服务器RAM-Micron", "服务器RAM-SKhynix"));
            }
        }
        if (type.contains("HDD")) {
            if (!normalizedBrand.isEmpty()) {
                tokens.add("HDD-" + normalizedBrand);
            } else {
                tokens.addAll(Arrays.asList("HDD-WD", "HDD-Seagate", "HDD-Toshiba"));
            }
        }
        if (type.contains("GPU") || type.contains("显卡")) {
            if ("Nvida".equals(normalizedBrand) || "AMD".equals(normalizedBrand)) {
                tokens.add("显卡-" + normalizedBrand);
            } else {
                tokens.add("显卡-Nvida");
                tokens.add("显卡-AMD");
            }
        }
        if (type.contains("MOTHERBOARD") || type.contains("主板")) {
            tokens.add("Motherboard");
            tokens.add("主板");
        }
        if (type.contains("NETWORKCARD") || type.contains("网卡")) {
            tokens.add("NetworkCard");
            tokens.add("网卡");
        }
        if (type.equals("IC") || type.contains("芯片")) {
            tokens.add("IC");
            tokens.add("芯片");
        }
        if (type.contains("RAIDCARD") || type.contains("RAID卡")) {
            tokens.add("RaidCard");
            tokens.add("Raid卡");
        }
        if (type.contains("光模块") || type.contains("OPTICAL")) {
            tokens.add("光模块");
            tokens.add("OpticalModule");
        }
        // 未列出的产品类型不再直接放弃，保留全部产品令牌，让买卖ALL等全品类方向仍可匹配。
        tokens.add("全部产品");
        return tokens;
    }

    public List<String> groups(String raw) {
        return split(raw);
    }

    /** 群名来自微信和供应商档案时可能夹带制表符、连续空格；匹配前统一折叠空白。 */
    private boolean containsGroup(String raw, String normalizedName) {
        for (String group : groups(raw)) {
            if (normalizedName.equalsIgnoreCase(normalizeGroupName(group))) {
                return true;
            }
        }
        return false;
    }

    private String normalizeGroupName(String raw) {
        return StringUtils.trimToEmpty(raw)
                .replace('\u00A0', ' ')
                .replaceAll("\\s+", " ");
    }

    private List<String> split(String raw) {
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

    private String normalizeBrand(String raw) {
        String value = StringUtils.trimToEmpty(raw).toUpperCase(Locale.ROOT);
        if (value.isEmpty()) {
            return "";
        }
        if (value.contains("SAMSUNG")) return "Samsung";
        if (value.contains("MICRON") || value.equals("MT")) return "Micron";
        if (value.contains("SKHYNIX") || value.contains("HYNIX")) return "SKhynix";
        if (value.contains("KIOXIA")) return "Kioxia";
        if (value.contains("SANDISK")) return "SanDisk";
        if (value.contains("YMTC") || value.contains("长江存储")) return "YMTC";
        if (value.contains("SOLIDIGM")) return "Solidigm";
        if (value.contains("INTEL")) return "Intel";
        if (value.contains("SEAGATE")) return "Seagate";
        if (value.contains("TOSHIBA")) return "Toshiba";
        if (value.contains("WESTERN") || value.equals("WD")) return "WD";
        if (value.contains("NVIDIA") || value.contains("NVIDA")) return "Nvida";
        if (value.contains("AMD")) return "AMD";
        return StringUtils.substring(value, 0, 32);
    }

    /** SSD 品牌别名：Intel SSD 业务已并入 Solidigm，两个品牌按同一供货范围匹配。 */
    private List<String> ssdBrandTokens(String brand) {
        List<String> values = new ArrayList<>();
        values.add(brand);
        if ("Intel".equalsIgnoreCase(brand) || "Solidigm".equalsIgnoreCase(brand)) {
            if (!"Intel".equalsIgnoreCase(brand)) {
                values.add("Intel");
            }
            if (!"Solidigm".equalsIgnoreCase(brand)) {
                values.add("Solidigm");
            }
        }
        return values;
    }
}
