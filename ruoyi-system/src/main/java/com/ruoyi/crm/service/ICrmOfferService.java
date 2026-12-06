package com.ruoyi.crm.service;

import java.util.List;
import java.util.Map;
import org.springframework.web.multipart.MultipartFile;
import com.ruoyi.crm.domain.CrmOffer;
import com.ruoyi.crm.domain.CrmOfferPriceMode;
import com.ruoyi.crm.domain.OfferTextLine;

public interface ICrmOfferService {
    List<CrmOffer> selectOfferList(CrmOffer offer);

    CrmOffer selectOfferById(Long id);

    /**
     * 按单据明细 ITEM 料号匹配最近一条有效 Offer 的品牌和规格型号。
     * 返回 key：brand、spec；先精确匹配标准化料号，再用尾部“拆”字互换兜底。
     */
    Map<String, String> resolveOfferInfoByItemName(String itemName);

    int insertOffer(CrmOffer offer);

    int updateOffer(CrmOffer offer);

    int deleteOfferByIds(Long[] ids);

    int batchUpdate(List<Long> ids, CrmOffer offer);

    /** 按去重基础料号分批调用 AI 回填消费/服务，并批量更新同料号历史记录。 */
    Map<String, Object> refreshUsageSegmentBatch(int limit);

    /** 统计仍待回填消费/服务的基础料号数量。 */
    long countPendingUsageSegments();

    Map<String, Object> importOffers(MultipartFile file, String supplierCode, String supplierName, String inqOfferType, Map<String, String> colMap, Double profitRatio);

    /** AI智能录入：调用AI把物料内容整理为结构化数据并批量入库，返回成功条数 */
    int aiEntryOffers(String supplierCode, String supplierName, String inqOfferType, Double profitRatio, String content);

    /**
     * AI智能录入（返回入库明细）：逻辑同 aiEntryOffers，额外返回本次成功入库的Offer列表（含料号/价格），
     * 供录入完成后做近1个月同料号价格比较
     */
    List<CrmOffer> aiEntryOffersReturning(String supplierCode, String supplierName, String inqOfferType, Double profitRatio, String content);

    /**
     * 系统任务专用 AI 录入：复用 AI录入按钮的完整解析与入库逻辑，但使用显式操作人，
     * 不依赖线程登录上下文；同时写入微信来源字段，供幂等与审计回查。
     */
    List<CrmOffer> aiEntryOffersReturningAsSystem(String supplierCode, String supplierName,
                                                   String inqOfferType, Double profitRatio, String content,
                                                   String operator, String wechatServerId,
                                                   String wechatUsername, long wechatLocalId, String remark);

    /** 系统任务专用 AI 录入：显式指定价格模式，供微信自动录入按消息方向处理。 */
    List<CrmOffer> aiEntryOffersReturningAsSystem(String supplierCode, String supplierName,
                                                   String inqOfferType, Double profitRatio, String content,
                                                   CrmOfferPriceMode priceMode, String operator,
                                                   String wechatServerId, String wechatUsername,
                                                   long wechatLocalId, String remark);

    /**
     * AI录入后比价：查询料号集合最近1个月内（Offer日期口径：库存日期优先、为空回退创建时间）的INQ/OFFER记录，
     * 按Offer日期倒序返回；每条含 物料编号/供应商编号/成本价格/Offer价格/Offer日期/详情/数量/交期/DC/类型；
     * 料号为空时返回空列表（不抛异常，避免影响录入成功提示）
     */
    List<Map<String, Object>> compareRecentOffers(List<String> partNumbers);

    /**
     * AI料号查询：调用AI从物料内容中提取完整料号，查询各料号最近1个月内的INQ/OFFER历史记录，按料号分组返回
     * 每组格式：{ partNumber, offers: [{ supplierName, inqOfferType, quantity, priceOffer, createTime, offerDate, deliveryTime, productDetail }] }
     */
    List<Map<String, Object>> aiQueryHistory(String content);

    /**
     * 复制Offer（当日料号比价）：取当日录入的全部Offer去重料号，按料号查询最近1个月内的INQ/OFFER历史记录，
     * 返回与AI料号查询相同的分组结构（{ partNumber, offers:[...] }），由前端按价格优势阈值自动勾选；当日无Offer时返回空列表
     */
    List<Map<String, Object>> todayCopyGroups(int days);

    /**
     * 复制Offer（最近N天料号比价）：按产品类型（逗号分隔）过滤源Offer料号，productTypes为空表示全部类型
     */
    List<Map<String, Object>> todayCopyGroups(int days, String productTypes);

        /**
     * 供应商名称详情（点击列表供应商名称时实时查询）：先判数据权限，
     * 有权限（admin/manager角色）返回供应商表真实名称（查不到返回"未找到名称"），
     * 无权限返回"您无权查看"（不泄露任何供应商信息）
     */
    String supplierNameDetail(String code);

    /**
     * 复制Offer：查询最近days天内的INQ/OFFER记录，按品牌排序、相同料号取成本最低（无价格记录也保留），
     * 组装为"料号 数量(带pcs) 品牌 DC 交期 详情 报价(带USD)"制表符分隔文本返回，首行为英文表头
     * （不输出成本，内容会发给客户）
     */
    String buildCopyOfferText(int days);

    /**
     * 一键复制Offer（AI录入比价/AI查询共用）：按料号集合+最近天数（1=当天0点至当前，N=N-1天前0点至当前；Offer日期口径）查询Offer记录，
     * 每个料号取Offer价格最低（同价取Offer日期最新）的一条；默认输出 料号/数量(带pcs)/Offer价格(带USD)，
     * extraFields 勾选（supplierCode/productDetail/deliveryTime/dc）后按固定顺序追加对应列，
     * 组装为制表符分隔文本返回，首行为英文表头（随勾选字段变化）
     */
    String buildAiQueryCopyText(List<String> partNumbers, int days, List<String> extraFields);

    /**
     * 一键复制 Offer（按产品类型拆分）：筛选与最低价规则同 buildAiQueryCopyText，
     * 返回“产品类型 -> 该类型的 Offer 文本”，供飞书推送按产品类型分多条发送。
     */
    Map<String, String> buildAiQueryCopyTextByProductType(List<String> partNumbers, int days, List<String> extraFields);

    /**
     * 好价Offer选品：与“复制Offer”弹窗自动勾选完全一致——最近 days 天录入手动 Offer 去重料号，
     * CPU 料号默认选中，其余按价格优势阈值选中，再按每料号最低 Offer 取一行并返回完整 CrmOffer。
     */
    List<CrmOffer> selectGoodOfferRows(int days);

    /**
     * 好价Offer选品（指定候选范围）：从候选 Offer 中取料号，再按与“复制Offer”完全相同的规则选品——
     * CPU 默认选中、其余按价格优势阈值选中，最后取窗口内每个料号报价最低的一条 Offer。
     */
    List<CrmOffer> selectGoodOfferRowsForOffers(List<CrmOffer> sourceOffers, int days);

    /** 把 CrmOffer 转为复制/发送共用的文本行。 */
    List<OfferTextLine> buildOfferTextLines(List<CrmOffer> rows);

    /** 按“复制Offer”相同格式生成一份完整文本（M&E 日期 Offer 表头 + 品牌分组）。 */
    String buildCopyText(List<CrmOffer> rows, List<String> extraFields);

    /** 按产品类型拆分生成“复制Offer”文本。 */
    Map<String, String> buildCopyTextByProductType(List<CrmOffer> rows, List<String> extraFields);

    /** 批量判断料号在最近 days 个自然日内是否具备价格优势（同一后端算法）。 */
    Map<String, Boolean> priceAdvantageBatch(List<String> partNumbers, int days);

    /** 使用指定阈值批量判断价格优势；threshold 为空时读取系统参数。 */
    Map<String, Boolean> priceAdvantageBatch(List<String> partNumbers, int days, Double threshold);

    /** 读取价格优势阈值（USD），配置缺失或非法时返回默认值 15。 */
    double getPriceAdvantageThreshold();

    /** 保存价格优势阈值（USD）到系统参数，供页面和定时推送共同使用。 */
    void savePriceAdvantageThreshold(double threshold);
    /** 批量失效：把指定id的Offer置为无效（status=0） */
    int invalidateOffers(List<Long> ids);
}
