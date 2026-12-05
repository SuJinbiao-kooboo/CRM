package com.ruoyi.crm.service.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.common.core.redis.RedisCache;
import com.ruoyi.common.core.domain.entity.SysDictData;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.common.utils.SecurityUtils;
import com.ruoyi.crm.domain.CrmOffer;
import com.ruoyi.crm.mapper.CrmOfferMapper;
import com.ruoyi.crm.util.OfferMaterialNormalizer;
import com.ruoyi.system.service.ISysDictTypeService;
import com.ruoyi.system.service.ISysConfigService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * DeepSeek AI 接口服务（OpenAI 兼容协议）
 * 用于 Offer AI智能录入：将用户粘贴的无规则物料文本整理为结构化数据
 */
@Component
public class DeepSeekAiService {

    private static final Logger log = LoggerFactory.getLogger(DeepSeekAiService.class);


    @Autowired
    private ISysConfigService sysConfigService;

    /** AI 通道统一服务：负责渠道配置（sys.ai.*）、请求发起与主/备渠道故障切换 */
    @Autowired
    private AiChannelService aiChannelService;

    /** 产品类型/品牌以系统字典为唯一可维护来源，新增字典项后自动加入 AI 提示词。 */
    @Autowired
    private ISysDictTypeService dictTypeService;

    /** 品牌确定性查询：AI 不得凭料号前缀猜品牌，先按完整料号读取最近有效 Offer 的品牌。 */
    @Autowired
    private CrmOfferMapper offerMapper;

    /** 解析示例参数键：用户在系统参数配置中维护，内容为整理规范与输入输出对照示例 */
    private static final String TIPS_CONFIG_KEY = "sys.offer.resolve.tips";

    /** 基础提示词参数键：用户在系统参数配置中维护；未配置或为空时使用下方默认基础提示词 */
    private static final String TIPS_BASE_CONFIG_KEY = "sys.offer.resolve.tips.base";

    private static final String DICT_PRODUCT_TYPE = "crm_product_type";
    private static final String DICT_PRODUCT_BRAND = "crm_product_brand";
    private static final String DEFAULT_PRODUCT_TYPES = "SSD、HDD、RAM、CPU、GPU、Motherboard、颗粒、光模块、其他";
    private static final String DEFAULT_PRODUCT_BRANDS = "Samsung、Intel、NVIDIA、AMD、Western Digital、Seagate、Micron、SK hynix、Solidigm、Kingston、Crucial、SanDisk、Kioxia";

    /** 单次录入最多查询的品牌料号数，避免超长附件把提示词和 SQL 放大。 */
    private static final int MAX_BRAND_LOOKUP_PNS = 200;

    /** 会话复用开关参数键：1=启用（有效期内复用同一会话上下文）；0=每次新建会话 */
    private static final String SESSION_ENABLED_KEY = "sys.ai.session.enabled";

    /** 会话有效期参数键（天）：默认2天，超过有效期自动新建会话 */
    private static final String SESSION_TTL_KEY = "sys.ai.session.ttl.days";

    /** 会话保留轮数参数键：默认3轮（1轮=一问一答），防止历史消息无限累积导致请求越来越慢 */
    private static final String SESSION_MAX_TURNS_KEY = "sys.ai.session.max.turns";

    /** 会话缓存key前缀：按登录用户隔离（AI录入与料号查询共用物料解析会话） */
    private static final String SESSION_KEY_PREFIX = "ai:session:material:";

    /** Excel/CSV报价附件通常包含多条物料，单次解析比普通粘贴文本耗时更长，至少保留5分钟。 */
    private static final int ATTACHMENT_TIMEOUT_MS = 5 * 60 * 1000;

    /** 长文本分段后单段至少保留的字符数，避免系统参数误配导致切得过碎。 */
    private static final int ENTRY_CHUNK_MIN_CHARS = 800;

    /** 长文本分段后单段超时：每段30行左右，最多3分钟，避免一段长时间卡住整个录入。 */
    private static final int ENTRY_CHUNK_TIMEOUT_MS = 3 * 60 * 1000;

    @Autowired
    private RedisCache redisCache;

    /** 数据库提示词版本标记：旧版配置缺少此标记时自动使用内置精简版，避免历史长提示词覆盖拆机修复。 */
    private static final String PROMPT_VERSION_MARK = "v2026-11-16";

    /** 默认基础提示词：精简版，定义JSON格式、字段规则、料号特例和拆机识别（配合解析示例一起生效）。 */
    private static final String DEFAULT_SYSTEM_PROMPT_BASE = String.join("\n",
            "# Offer解析提示词 v2026-11-16",
            "你是IT硬件物料录入助手。把用户文本中的每条报价整理成JSON，只输出JSON：",
            "{\"items\":[{\"brand\":\"\",\"partNumber\":\"\",\"model\":\"\",\"spec\":\"\",\"quantity\":null,\"price\":null,\"currency\":\"USD\",\"dc\":\"\",\"coo\":\"\",\"deliveryTime\":\"\",\"productType\":\"\",\"usageSegment\":\"\",\"productDetail\":\"\",\"remark\":\"\"}]}",
            "",
            "规则：",
            "1. 每条报价一行；同一料号不同价格、数量或成色必须分行，禁止合并、遗漏。只有当内容仅表示无库存、且没有给出价格或数量（如单独回复“缺货”“没货”“no stock”）时才不生成行；若同时给出了价格或数量（如“缺货 offer: MMS4X00-NS400 500pcs $950”这种缺货报价/期货报价），必须照常生成物料行，并在remark标注“缺货”。",
            "2. 只提取原文或已确认型号支持的信息，禁止编造。字符串缺失填\"\"，数量/价格缺失填null。",
            "3. partNumber是唯一料号，不改写、不截断。CPU料号可能很短（如6338）；S-Spec（SRMM0、SA4R9）、MM#（FJ80/CL80/FH80/PK80/DC80/CM80开头）等辅助码不能当料号，也不能和型号用斜杠或空格拼在一起。",
            "4. quantity取整数：1k=1000，500+=500，40pcs=40。price只取数字，去掉货币符号；currency原文非USD时填代码（如CNY、EUR），否则USD。",
            "5. deliveryTime提取L/T、LT、3d、2w、4-6周、货期、现货等；dc提取批次/年份码；coo提取产地（NON CN、CN、MY、TW、JP、KR等），多个用逗号。",
            "6. productType按文末【产品类型候选】选择；根据料号前缀、描述判断，无法确定填“其他”。",
            "7. spec：SSD/HDD/RAM/颗粒必须写容量；HDD补接口、转速、尺寸，SSD补接口、形态，RAM补代际、速率、模组，颗粒补容量；CPU/GPU无明确规格可留空。productDetail写简短准确的型号和关键规格，不确定时用原文。",
            "8. brand优先使用文末【品牌候选】中的标准名称；候选外的品牌保留原文，不编造。",
            "9. usageSegment只能是“服务器”或“消费级”。服务器：Xeon/EPYC、RDIMM/LRDIMM/ECC Registered内存、企业级SSD/HDD、U.2/SAS/E1.S/E3.S、数据中心GPU、服务器主板/网卡/Raid卡、数据中心光模块（QSFP/QSFP-DD/OSFP/SFP+等）等；消费级：桌面或笔记本Core/Ryzen、GeForce/Radeon、UDIMM/SODIMM、消费级SSD/HDD、eMMC/LPDDR、USB移动存储等。根据料号、型号、规格判断；无法完全确定时按产品实际定位选最接近的一项，不得留空。",
            "",
            "料号特例：",
            "- AMD EPYC：EPYC9015/100-000001553 → partNumber=9015，model=EPYC 9015，OPN 100-000001553放productDetail。",
            "- Intel CPU：U7-366H/SA4R9 → partNumber=U7-366H；I7-1365U/SRMM0 + FJ8071505259101 → partNumber=I7-1365U；I7-4700EQ/SR17L → I7-4700EQ；J6413/SRKL7 → J6413；X6425E/SRKUE → X6425E；9470/SRMJC → 9470；W3-2423/SRM9L → W3-2423。S-Spec 和 MM# 只放 productDetail。",
            "- WD：0F62796-WUH722424ALE6L4 → partNumber=WUH722424ALE6L4；0F内部编码不作料号。",
            "- Samsung SSD：能确认系列时model写PM1655/PM1653/PM893/PM9A3/PM9A1，partNumber保留完整SKU；MZILG1T6/MZILG3T2→PM1655，MZILG960/MZILG1T9/MZILG3T8/MZILG7T6/MZILG15T/MZILG30T→PM1653。",
            "- NVIDIA：5090/RTX5090/RTX 5090（含涡轮、品牌、OC等）→partNumber=RTX 5090 32G，model=RTX 5090，spec=32GB GDDR7；PRO 6000 Server Edition/服务器版→PRO 6000 SE 96G / RTX PRO 6000 SE；Workstation Edition/工作站版→PRO 6000 WS 96G / RTX PRO 6000 WS；只写PRO 6000时保持PRO 6000，不猜SE/WS；5090D、5090D V2、PRO 6000D、MAX-Q保持原样。",
            "- 光模块/收发器：完整型号原样作partNumber（如MMS4X00-NS400、QSFP-28-100G-SR4、SFP+ 10G-SR），不截断、不拆成速率和接口，不要和数量/价格拼在一起；productType=光模块，model保留原文型号，spec写速率与封装（如400G QSFP-DD）；品牌按原文，未写品牌时按型号判断（如MMS开头为NVIDIA），无法确定填空字符串。",
            "输出前二次检查（必须逐行执行）：",
            "1. partNumber 只能是一个 CPU 型号；若出现“/S...”后缀、独立 S-Spec、或 FJ80/CL80/FH80/PK80/DC80/CM80 开头的 MM#，必须删掉这些辅助码，只保留前面的型号，并把辅助码移到 productDetail。",
            "2. 换行后的 MM# 属于上一行同一个 CPU，但绝不能把它并入 partNumber；换行后的数量也不能并入料号。",
            "3. 若 partNumber 只剩 S-Spec 或 MM#，说明已经解析错，必须回到原文找同一组里的 CPU 型号；找不到则不要生成该行。",
            "",
            "拆机/二手规则（最高优先级，适用于CPU、GPU、RAM、SSD、HDD、主板、颗粒等所有类型）：",
            "- 原文出现「拆」「拆机」「拆新」「拆箱」「拆件」「拆封」「二手」，或出现独立成词的「CP」「Pull」「Pulled」「Clean Pull」「Renew」「Renewed」「Refurb」「Refurbished」「Used」时，该行按拆机处理（CPU/PCS/PCIe中的CP不算）。",
            "- 该行partNumber=原带拆字料号+「拆」，中间不加空格（如6760P拆、9015拆、RTX 5090 32G拆）；料号已有「拆」不重复添加。",
            "- productDetail必须含「拆」；remark=partNumber（如6760P拆）。",
            "- 同一料号同时有全新和拆机报价时拆成两行；一行带拆，一行不带拆。",
            "- 「不拆」「未拆」「非拆」「勿拆」「无拆」「没有拆」「不是拆」不是拆机。");

    /**
     * 调用 DeepSeek 接口，把无规则的物料文本整理为结构化物料列表
     * 返回的每行 Map 包含键：brand、partNumber、model、spec、quantity、price
     * 会话复用：参数 sys.ai.session.enabled=1 时，同一用户2天内（sys.ai.session.ttl.days）
     * 的连续调用共享会话上下文（仅保留最近 sys.ai.session.max.turns 轮），AI可基于
     * 上一轮内容继续解析/修正，无需重复描述；开关为0或读取失败时退回每次全新会话
     */
    public List<Map<String, Object>> parseMaterialContent(String content) {
        if (!aiChannelService.enabled()) {
            throw new ServiceException("未配置AI接口参数，请在系统参数配置(sys.ai.api.key)中配置后重试");
        }
        if (content == null || content.trim().isEmpty()) {
            throw new ServiceException("待解析的物料内容不能为空");
        }
        boolean attachment = content.contains("【附件:");
        int chunkChars = Math.max(ENTRY_CHUNK_MIN_CHARS,
                configInt("sys.ai.entry.chunk.chars", AiTextChunker.DEFAULT_MAX_CHARS));
        int chunkLines = Math.max(5, Math.min(200,
                configInt("sys.ai.entry.chunk.lines", AiTextChunker.DEFAULT_MAX_LINES)));
        // 只有“每行自带料号+价格”的行式清单才分段；Excel复制的列式表格必须整段保留列对应关系。
        // 如仍有特殊格式担心被切分，可将 sys.ai.entry.chunk.enabled 设为0彻底关闭分段。
        boolean chunkEnabled = configInt("sys.ai.entry.chunk.enabled", 1) != 0;
        boolean rowOriented = chunkEnabled && AiTextChunker.looksLikeRowOrientedQuote(content);
        List<String> chunks = (attachment || !rowOriented)
                ? Collections.singletonList(content)
                : AiTextChunker.split(content, chunkChars, chunkLines);
        if (chunks.isEmpty()) {
            chunks = Collections.singletonList(content);
        }
        if (!attachment && !rowOriented && content.length() > chunkChars) {
            log.info("Offer长文本疑似表格/列式结构，保持整段解析不分段: chars={}", content.length());
        }
        boolean segmented = chunks.size() > 1;
        // 会话复用：开启时读取历史上下文（最近maxTurns轮）；关闭或非登录场景（如定时任务）则每次全新会话
        String sessionKey = null;
        List<Map<String, String>> history = null;
        if (!segmented && isSessionEnabled()) {
            sessionKey = buildSessionKey();
            if (sessionKey != null) {
                history = loadHistory(sessionKey);
            }
        }
        Map<String, String> promptBrands = lookupKnownBrands(
                OfferMaterialNormalizer.extractBrandLookupCandidates(content));
        String systemPrompt = buildSystemPrompt(buildBrandLookupPrompt(promptBrands));
        List<Map<String, Object>> result = new ArrayList<>();
        String firstAiContent = null;
        for (int i = 0; i < chunks.size(); i++) {
            String chunk = chunks.get(i);
            Map<String, Object> payload = buildPayload(systemPrompt, segmented ? null : history, chunk);
            // 整段最多10分钟；行式清单分段后每段最多3分钟。任一段失败都会整体失败，不会先写入部分数据。
            int timeoutMs = segmented
                    ? Math.max(60000, Math.min(aiChannelService.entryTimeoutMs(), ENTRY_CHUNK_TIMEOUT_MS))
                    : Math.max(aiChannelService.entryTimeoutMs(), ATTACHMENT_TIMEOUT_MS);
            String body = aiChannelService.chatCompletions(payload, timeoutMs);
            String aiContent = extractContent(body);
            if (firstAiContent == null) {
                firstAiContent = aiContent;
            }
            JSONArray items = extractItems(aiContent);
            if (items != null && !items.isEmpty()) {
                result.addAll(toRows(items));
            }
            if (segmented) {
                log.info("Offer长文本分段解析: {}/{} chars={} lines={} rows={}", i + 1, chunks.size(),
                        chunk.length(), chunk.split("\\n", -1).length, items == null ? 0 : items.size());
            }
        }
        if (result.isEmpty()) {
            throw new ServiceException(segmented
                    ? "AI未从分段内容中识别出有效物料，请检查粘贴内容后重试"
                    : "AI未从内容中识别出有效的物料信息，请检查粘贴内容后重试");
        }
        // 对可确定判断的料号格式统一归一化，保证 AI 录入与 AI 查询结果一致
        OfferMaterialNormalizer.normalizeItems(result, content);
        // AI 输出后再按归一化料号查一次数据库，覆盖 AI 记忆/前缀猜测得到的品牌；无记录时不推导。
        List<String> normalizedPartNumbers = new ArrayList<>();
        for (Map<String, Object> item : result) {
            normalizedPartNumbers.add(strVal(item.get("partNumber")));
        }
        Map<String, String> knownBrands = new LinkedHashMap<>(promptBrands);
        knownBrands.putAll(lookupKnownBrands(normalizedPartNumbers));
        OfferMaterialNormalizer.applyKnownBrands(result, content, knownBrands);
        // 调用成功后才把本轮问答追加进会话历史（带过期时间，自动续期）
        if (sessionKey != null && !segmented && firstAiContent != null) {
            saveHistory(sessionKey, history, content, firstAiContent);
        }
        return result;
    }

    /** 组装 OpenAI 兼容请求体；长文本分段时不带会话历史，避免每段被旧上下文污染。 */
    private Map<String, Object> buildPayload(String systemPrompt, List<Map<String, String>> history,
                                             String content) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("temperature", 0);
        // 报价录入只需要结构化提取，不需要展示思考过程；关闭推理可显著缩短长清单响应时间。
        payload.put("reasoning_effort", "none");
        List<Map<String, String>> messages = new ArrayList<>();
        Map<String, String> sys = new HashMap<>();
        sys.put("role", "system");
        sys.put("content", systemPrompt);
        messages.add(sys);
        if (history != null) {
            messages.addAll(history);
        }
        Map<String, String> usr = new HashMap<>();
        usr.put("role", "user");
        usr.put("content", content);
        messages.add(usr);
        payload.put("messages", messages);
        Map<String, String> respFormat = new HashMap<>();
        respFormat.put("type", "json_object");
        payload.put("response_format", respFormat);
        return payload;
    }

    /** 将AI返回的items数组转为统一Map结构，过滤关键字段全空的无效行。 */
    private List<Map<String, Object>> toRows(JSONArray items) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (items == null) {
            return rows;
        }
        for (int i = 0; i < items.size(); i++) {
            JSONObject item = items.getJSONObject(i);
            if (item == null) {
                continue;
            }
            Map<String, Object> row = new HashMap<>();
            row.put("brand", strVal(item, "brand"));
            row.put("partNumber", strVal(item, "partNumber"));
            row.put("model", strVal(item, "model"));
            row.put("spec", strVal(item, "spec"));
            row.put("quantity", intVal(item, "quantity"));
            row.put("price", doubleVal(item, "price"));
            row.put("currency", strVal(item, "currency"));
            row.put("dc", strVal(item, "dc"));
            row.put("coo", strVal(item, "coo"));
            row.put("deliveryTime", strVal(item, "deliveryTime"));
            row.put("productType", strVal(item, "productType"));
            row.put("usageSegment", normalizeUsageSegment(strVal(item, "usageSegment")));
            row.put("productDetail", strVal(item, "productDetail"));
            row.put("remark", strVal(item, "remark"));
            if (isBlank((String) row.get("partNumber")) && isBlank((String) row.get("brand"))
                    && isBlank((String) row.get("model")) && isBlank((String) row.get("spec"))) {
                continue;
            }
            rows.add(row);
        }
        return rows;
    }

    /**
     * 批量判定消费/服务。输入项需含 index/partNumber/brand/productType/model/spec，
     * 返回 index -> 服务器/消费级。一次请求处理一批已去重料号，避免逐条调用消耗 Token。
     */
    public Map<Integer, String> classifyOfferUsageSegments(List<Map<String, Object>> items) {
        Map<Integer, String> result = new HashMap<>();
        if (items == null || items.isEmpty()) {
            return result;
        }
        if (!aiChannelService.enabled()) {
            throw new ServiceException("未配置AI接口参数，请在系统参数配置(sys.ai.api.key)中配置后重试");
        }
        String systemPrompt = String.join("\n",
                "# IT硬件产品定位分类 v2026-11-12",
                "只判断每条记录属于“服务器”还是“消费级”，并严格输出JSON：",
                "{\"items\":[{\"index\":1,\"usageSegment\":\"服务器\"}]}",
                "规则：",
                "1. usageSegment只能是“服务器”或“消费级”，每条都必须填写，不能留空。",
                "2. 服务器：服务器CPU（Intel Xeon、AMD EPYC等）、服务器内存（RDIMM/LRDIMM/ECC Registered）、企业级SSD/HDD（U.2/U.3/SAS/E1.S/E3.S、PM893/PM9A3/PM1653、Exos/Ultrastar等）、数据中心GPU（H100/A100/L40S等）、服务器主板/网卡/Raid卡。",
                "3. 消费级：桌面或笔记本处理器（Core、Ryzen等）、GeForce/Radeon显卡、UDIMM/SODIMM内存、消费级SSD/HDD、eMMC/LPDDR、USB移动存储及普通消费电子。",
                "4. 根据料号、品牌、产品类型、型号、规格综合判断；信息不足时按产品常见定位选择最接近的一项，不能猜测不存在的料号。",
                "5. index必须原样返回，不能遗漏、合并或改变顺序。");
        Map<String, Object> payload = new HashMap<>();
        payload.put("temperature", 0);
        payload.put("reasoning_effort", "none");
        List<Map<String, String>> messages = new ArrayList<>();
        Map<String, String> sys = new HashMap<>();
        sys.put("role", "system");
        sys.put("content", systemPrompt);
        messages.add(sys);
        Map<String, String> usr = new HashMap<>();
        usr.put("role", "user");
        Map<String, Object> userBody = new HashMap<>();
        userBody.put("items", items);
        usr.put("content", JSON.toJSONString(userBody));
        messages.add(usr);
        payload.put("messages", messages);
        Map<String, String> respFormat = new HashMap<>();
        respFormat.put("type", "json_object");
        payload.put("response_format", respFormat);
        int timeout = Math.min(180000, Math.max(30000, aiChannelService.timeoutMs()));
        String body = aiChannelService.chatCompletions(payload, timeout);
        JSONArray rows = extractItems(extractContent(body));
        if (rows == null || rows.isEmpty()) {
            throw new ServiceException("AI未返回消费/服务分类结果");
        }
        for (int i = 0; i < rows.size(); i++) {
            JSONObject row = rows.getJSONObject(i);
            if (row == null) {
                continue;
            }
            Integer index = intVal(row, "index");
            String segment = normalizeUsageSegment(strVal(row, "usageSegment"));
            if (index != null && !segment.isEmpty()) {
                result.put(index, segment);
            }
        }
        return result;
    }

    /** 统一消费/服务枚举值，兼容模型返回的英文或近似词。 */
    public static String normalizeUsageSegment(String value) {
        if (value == null) {
            return "";
        }
        String text = value.trim();
        if (text.isEmpty()) {
            return "";
        }
        String lower = text.toLowerCase();
        if (text.contains("服务器") || lower.contains("server") || lower.contains("enterprise")) {
            return "服务器";
        }
        if (text.contains("消费") || lower.contains("consumer") || lower.contains("client")) {
            return "消费级";
        }
        return "";
    }

    /** 会话复用开关：sys.ai.session.enabled=0 时每次新建会话；其余情况（含未配置）默认复用 */
    private boolean isSessionEnabled() {
        try {
            String v = sysConfigService.selectConfigByKey(SESSION_ENABLED_KEY);
            return !"0".equals(v);
        } catch (Exception e) {
            log.warn("读取会话复用开关参数{}失败，按默认开启处理", SESSION_ENABLED_KEY, e);
            return true;
        }
    }

    /** 读取整数型参数：sys_config 配置值非法或读取失败时回退默认值 */
    private int configInt(String key, int def) {
        try {
            String v = sysConfigService.selectConfigByKey(key);
            if (v != null && !v.trim().isEmpty()) {
                return Integer.parseInt(v.trim());
            }
        } catch (Exception e) {
            log.warn("读取整数参数{}失败，使用默认值{}", key, def, e);
        }
        return def;
    }


    /**
     * 构建会话缓存key：按登录用户隔离；非登录场景（定时任务、匿名调用）返回null表示本次不启用会话复用
     */
    private String buildSessionKey() {
        try {
            Long userId = SecurityUtils.getUserId();
            if (userId == null) {
                return null;
            }
            return SESSION_KEY_PREFIX + userId;
        } catch (Exception e) {
            // 定时任务/匿名调用等无登录上下文场景属正常，无需打印完整堆栈
            log.warn("非登录上下文(定时任务/匿名调用)，本次AI解析不启用会话复用: {}", e.getMessage());
            return null;
        }
    }

    /** 读取会话历史（最近maxTurns轮问答），无历史或已过期返回null */
    @SuppressWarnings("unchecked")
    private List<Map<String, String>> loadHistory(String sessionKey) {
        try {
            List<Map<String, String>> history = redisCache.getCacheObject(sessionKey);
            if (history == null || history.isEmpty()) {
                return null;
            }
            return trimToMaxTurns(history);
        } catch (Exception e) {
            log.warn("读取会话历史失败，key={}", sessionKey, e);
            return null;
        }
    }

    /** 保存会话历史：追加本轮一问一答后按maxTurns轮截断，并按ttl天数续期 */
    @SuppressWarnings("unchecked")
    private void saveHistory(String sessionKey, List<Map<String, String>> history, String userContent, String assistantContent) {
        try {
            List<Map<String, String>> newHistory = new ArrayList<>();
            if (history != null) {
                newHistory.addAll(history);
            }
            Map<String, String> userMsg = new HashMap<>();
            userMsg.put("role", "user");
            userMsg.put("content", userContent);
            newHistory.add(userMsg);
            Map<String, String> assistantMsg = new HashMap<>();
            assistantMsg.put("role", "assistant");
            assistantMsg.put("content", assistantContent);
            newHistory.add(assistantMsg);
            newHistory = trimToMaxTurns(newHistory);
            int ttlDays = Math.max(configInt(SESSION_TTL_KEY, 2), 1);
            redisCache.setCacheObject(sessionKey, newHistory, ttlDays * 24 * 3600, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("保存会话历史失败，key={}", sessionKey, e);
        }
    }

    /** 按maxTurns轮截断历史：1轮=一问一答（2条消息），超出部分丢弃最早的消息，防止历史无限累积 */
    private List<Map<String, String>> trimToMaxTurns(List<Map<String, String>> history) {
        // 历史轮数过多会明显拖慢每次录入；上限8轮，避免线上配置成30轮后请求越来越大。
        int maxTurns = Math.max(1, Math.min(configInt(SESSION_MAX_TURNS_KEY, 3), 8));
        int maxMessages = maxTurns * 2;
        if (history.size() <= maxMessages) {
            return history;
        }
        return new ArrayList<>(history.subList(history.size() - maxMessages, history.size()));
    }

    /** 组装系统提示词：数据库新版(base+tips)优先；检测到旧版配置时自动使用内置精简版，避免历史冗余提示词覆盖修复。 */
    private String buildSystemPrompt(String brandLookupContext) {
        String base = null;
        try {
            base = sysConfigService.selectConfigByKey(TIPS_BASE_CONFIG_KEY);
        } catch (Exception e) {
            log.warn("读取基础提示词参数{}失败，将使用默认基础提示词", TIPS_BASE_CONFIG_KEY, e);
        }
        boolean baseCurrent = base != null && !base.trim().isEmpty()
                && base.contains(PROMPT_VERSION_MARK);
        if (!baseCurrent) {
            if (base != null && !base.trim().isEmpty()) {
                log.warn("检测到旧版Offer解析基础提示词，自动使用内置精简版{}；可执行 sql/20261109_offer_prompt_compact.sql 同步系统参数",
                        PROMPT_VERSION_MARK);
            }
            base = DEFAULT_SYSTEM_PROMPT_BASE;
        }
        String tips = null;
        try {
            tips = sysConfigService.selectConfigByKey(TIPS_CONFIG_KEY);
        } catch (Exception e) {
            log.warn("读取解析示例参数{}失败，将仅使用基础提示词", TIPS_CONFIG_KEY, e);
        }
        // 旧版示例与精简版基础提示词大量重复/冲突，只接受带同一版本标记的示例
        if (tips != null && !tips.trim().isEmpty() && !tips.contains(PROMPT_VERSION_MARK)) {
            log.warn("检测到旧版Offer解析示例，与精简版基础提示词不兼容，已忽略；可执行 sql/20261109_offer_prompt_compact.sql 同步系统参数");
            tips = null;
        }
        String prompt = tips == null || tips.trim().isEmpty()
                ? base.trim()
                : base.trim() + "\n以下为数据整理规范与输入输出对照示例，必须严格遵守：\n" + tips.trim();
        return ensureJsonKeyword(prompt + buildDictionaryCandidates() + brandLookupContext);
    }

    /** 将字典中的产品类型/品牌追加到提示词；新增或停用字典项后自动生效。 */
    private String buildDictionaryCandidates() {
        String types = dictionaryValues(DICT_PRODUCT_TYPE, DEFAULT_PRODUCT_TYPES);
        String brands = dictionaryValues(DICT_PRODUCT_BRAND, DEFAULT_PRODUCT_BRANDS);
        return "\n\n字典配置（实时生效）：\n"
                + "【产品类型候选】" + types + "\n"
                + "【品牌候选】" + brands;
    }

    /** 将完整料号品牌查询结果注入提示词，要求 AI 使用数据库事实而不是按前缀猜品牌。 */
    private String buildBrandLookupPrompt(Map<String, String> brands) {
        StringBuilder context = new StringBuilder("\n\n【料号品牌数据库查询结果（实时）】\n");
        if (brands == null || brands.isEmpty()) {
            context.append("本次没有命中已录入的完整料号。品牌只按原文明确信息或已确认型号判断；")
                    .append("不得仅凭料号前缀猜测品牌，同一料号没有明确证据时留空。");
            return context.toString();
        }
        context.append("以下品牌由数据库按完整料号查询最近一条有效 Offer 得到：命中料号时必须使用该品牌；")
                .append("若原文同一行明确写出不同品牌，以原文明确品牌为准。不得按料号前缀或模型记忆臆测。\n");
        for (Map.Entry<String, String> entry : brands.entrySet()) {
            context.append(entry.getKey()).append('=').append(entry.getValue()).append('\n');
        }
        return context.toString();
    }

    /** 按完整料号批量读取最近有效 Offer 的品牌；查询失败不影响 AI 录入，只是不注入查询结果。 */
    private Map<String, String> lookupKnownBrands(List<String> partNumbers) {
        Map<String, String> result = new LinkedHashMap<>();
        if (partNumbers == null || partNumbers.isEmpty()) {
            return result;
        }
        LinkedHashSet<String> requestedKeys = new LinkedHashSet<>();
        LinkedHashSet<String> queryKeys = new LinkedHashSet<>();
        for (String pn : partNumbers) {
            String key = OfferMaterialNormalizer.brandLookupKey(pn);
            if (key.isEmpty() || requestedKeys.contains(key)) {
                continue;
            }
            requestedKeys.add(key);
            queryKeys.add(key);
            queryKeys.add(key + "拆");
            if (requestedKeys.size() >= MAX_BRAND_LOOKUP_PNS) {
                break;
            }
        }
        if (queryKeys.isEmpty()) {
            return result;
        }
        Map<String, String> byActualPn = new HashMap<>();
        try {
            List<CrmOffer> rows = offerMapper.selectLatestBrandsByPns(new ArrayList<>(queryKeys));
            if (rows != null) {
                for (CrmOffer row : rows) {
                    if (row == null) {
                        continue;
                    }
                    String pn = OfferMaterialNormalizer.brandLookupKey(row.getPnNormalized());
                    String brand = strVal(row.getProductBrand());
                    if (!pn.isEmpty() && !brand.isEmpty()) {
                        byActualPn.putIfAbsent(pn, brand);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("AI录入品牌确定性查询失败，本次不注入数据库品牌结果", e);
            return result;
        }
        for (String key : requestedKeys) {
            String brand = byActualPn.get(key);
            if (brand == null || brand.trim().isEmpty()) {
                brand = byActualPn.get(key + "拆");
            }
            if (brand != null && !brand.trim().isEmpty()) {
                result.put(key, brand.trim());
            }
        }
        return result;
    }

    private String dictionaryValues(String dictType, String fallback) {
        List<String> values = new ArrayList<>();
        for (String value : fallback.split("、")) {
            addCandidate(values, value);
        }
        try {
            List<SysDictData> dictData = dictTypeService.selectDictDataByType(dictType);
            if (dictData != null) {
                for (SysDictData item : dictData) {
                    if (item == null || !"0".equals(item.getStatus())) {
                        continue;
                    }
                    addCandidate(values, item.getDictValue());
                }
            }
        } catch (Exception e) {
            log.warn("读取字典{}失败，使用内置候选值: {}", dictType, e.toString());
        }
        return String.join("、", values);
    }

    /** 追加候选值并按不区分大小写去重，内置常见值优先、字典新增值随后。 */
    private void addCandidate(List<String> values, String candidate) {
        String value = candidate == null ? "" : candidate.trim();
        if (value.isEmpty()) {
            return;
        }
        for (String existing : values) {
            if (existing.equalsIgnoreCase(value)) {
                return;
            }
        }
        values.add(value);
    }

    /**
     * DeepSeek在启用response_format=json_object时要求提示词必须包含"json"字样，
     * 用户可能在参数配置中修改提示词时移除该字样导致接口报错，这里兜底补上输出格式说明
     */
    private String ensureJsonKeyword(String prompt) {
        if (prompt == null || prompt.toLowerCase().contains("json")) {
            return prompt;
        }
        return prompt + "\n请严格按照json格式输出结果，输出结构示例："
                + "{\"items\":[{\"brand\":\"品牌\",\"partNumber\":\"料号\",\"model\":\"型号\",\"spec\":\"规格\",\"quantity\":数量,\"price\":价格,\"currency\":\"币种\"}]}";
    }

    /** 从响应体提取 choices[0].message.content */
    private String extractContent(String body) {
        try {
            JSONObject root = JSON.parseObject(body);
            JSONArray choices = root.getJSONArray("choices");
            if (choices != null && !choices.isEmpty()) {
                JSONObject first = choices.getJSONObject(0);
                if (first != null && first.getJSONObject("message") != null) {
                    String content = first.getJSONObject("message").getString("content");
                    if (content != null && !content.trim().isEmpty()) return content.trim();
                }
            }
        } catch (Exception e) {
            log.error("解析DeepSeek响应失败, body={}", body, e);
        }
        throw new ServiceException("DeepSeek接口响应格式异常");
    }


    /** 提取AI返回的items数组：兼容json_object与纯数组两种返回格式，去除可能的代码块包裹 */
    private JSONArray extractItems(String aiContent) {
        String text = aiContent.trim();
        // 截取第一个{或[到最后一个对应的}或]，去除markdown代码块等包裹内容
        int startObj = text.indexOf('{');
        int startArr = text.indexOf('[');
        int start;
        char endChar;
        if (startObj >= 0 && (startArr < 0 || startObj < startArr)) {
            start = startObj;
            endChar = '}';
        } else if (startArr >= 0) {
            start = startArr;
            endChar = ']';
        } else {
            throw new ServiceException("AI返回内容不是有效JSON");
        }
        int end = text.lastIndexOf(endChar);
        if (end <= start) {
            throw new ServiceException("AI返回内容不是有效JSON");
        }
        String json = text.substring(start, end + 1);
        try {
            Object parsed = JSON.parse(json);
            if (parsed instanceof JSONArray) {
                return (JSONArray) parsed;
            }
            if (parsed instanceof JSONObject) {
                JSONObject obj = (JSONObject) parsed;
                JSONArray items = obj.getJSONArray("items");
                if (items != null) return items;
                // 兼容以其他键名包裹数组的情况
                for (String key : obj.keySet()) {
                    Object v = obj.get(key);
                    if (v instanceof JSONArray) return (JSONArray) v;
                }
            }
        } catch (Exception e) {
            log.error("解析AI返回JSON失败, content={}", aiContent, e);
        }
        throw new ServiceException("AI返回内容解析失败，请重试");
    }

    private String strVal(JSONObject o, String key) {
        Object v = o.get(key);
        return v == null ? "" : String.valueOf(v).trim();
    }

    private String strVal(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private Integer intVal(JSONObject o, String key) {
        Object v = o.get(key);
        if (v == null) return null;
        if (v instanceof Number) return ((Number) v).intValue();
        String s = String.valueOf(v).trim();
        if (s.isEmpty()) return null;
        try {
            return (int) Math.round(Double.parseDouble(s));
        } catch (Exception e) {
            return null;
        }
    }

    private Double doubleVal(JSONObject o, String key) {
        Object v = o.get(key);
        if (v == null) return null;
        if (v instanceof Number) return ((Number) v).doubleValue();
        String s = String.valueOf(v).trim();
        if (s.isEmpty()) return null;
        try {
            return Double.parseDouble(s);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
