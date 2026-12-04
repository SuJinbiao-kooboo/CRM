package com.ruoyi.crm.mapper;

import java.util.List;
import java.util.Map;
import java.util.Date;

import com.ruoyi.crm.domain.dto.CrmSendEmailTaskDTO;
import com.ruoyi.crm.domain.dto.CrmSupplierVO;
import com.ruoyi.crm.domain.dto.SubscribeEmailDTO;
import org.apache.ibatis.annotations.Param;
import com.ruoyi.crm.domain.CrmSupplier;

public interface CrmSupplierMapper {
    List<CrmSupplierVO> selectSupplierListJoined(CrmSupplier supplier);
    /** 采购群和销售群均为空的供应商，供定时预警和页面检查使用。 */
    List<CrmSupplier> selectSuppliersWithoutGroups(CrmSupplier supplier);
    CrmSupplier selectSupplierById(Long id);
    /** 按编码查询供应商（AI录入/批量导入提交时的数据权限校验用） */
    CrmSupplier selectSupplierByCode(@Param("supplierCode") String supplierCode);
    /** 统计供应商表与Offer表中占用该编码的记录数（编码唯一性校验，供应商编号自动生成时查重） */
    int countBySupplierCode(@Param("supplierCode") String supplierCode);
    int insertSupplier(CrmSupplier supplier);
    int updateSupplier(CrmSupplier supplier);
    /** 写跟进：仅更新跟进记录字段（上次/下次跟进时间、结论/目标富文本），全量覆盖以支持清空 */
    int updateFollowUp(CrmSupplier supplier);
    int deleteSupplierByIds(Long[] ids);
    int deleteSupplierById(Long id);
    int deleteContactsBySupplierId(Long supplierId);
    int deleteAttachmentsBySupplier(@Param("fromType") String fromType, @Param("fromId") Long fromId);
    List<CrmSupplier> selectSupplierOptions(CrmSupplier supplier);
    List<CrmSupplier> selectSupplierSimpleList(CrmSupplier supplier);
    /** 微信自动化的全量交易对手映射（含停用/缺编码，供两步解析）。 */
    List<CrmSupplier> selectAllForWeChat();
    /** 开启自动询Offer、启用且配置了销售群的供应商。 */
    List<CrmSupplier> selectAutoInquiryOfferSuppliers();
    /** 好价Offer推送对象：启用、合作等级S/A/B、有合作方向且配置了采购群的供应商。 */
    List<CrmSupplier> selectGoodOfferSuppliers();
    /** 记录微信自动录入来源对象；按供应商+聊天对象+发言人幂等去重。 */
    int upsertWeChatSource(@Param("supplierId") Long supplierId,
                           @Param("chatName") String chatName,
                           @Param("sender") String sender);
    /** 批量聚合供应商来源对象，仅供服务层管理员权限判断后组装返回。 */
    List<Map<String, Object>> selectWeChatSourceSummaries(@Param("supplierIds") List<Long> supplierIds);
    /** 手工创建任务弹窗的供应商候选：仅启用、有对应销售群/采购群，并排除未关联兜底供应商。 */
    List<CrmSupplier> selectManualTaskSuppliers(@Param("keyword") String keyword,
                                                @Param("direction") String direction,
                                                @Param("groupSide") String groupSide);
    /** 自动发送成功后更新交易对手跟进时间与结论。 */
    int updateWechatFollowUpByCodes(@Param("codes") List<String> codes,
                                    @Param("followTime") Date followTime,
                                    @Param("result") String result);
    /** 按编码批量查询供应商名称（Offer/AI查询/比价关联真实供应商名称用） */
    List<CrmSupplier> selectNamesByCodes(@Param("codes") List<String> codes);
    /** 跟进人昵称解析：登录名转昵称（存储为登录名保证唯一，展示用昵称） */
    List<String> selectNickNamesByUserNames(@Param("userNames") String userNames);
    /** 跟进人选择数据源：当前系统启用用户列表 */
    List<Map<String, Object>> selectUserOptions(@Param("keyword") String keyword);
    void batchInsertWithDefault(@Param("batchNo") String batchNo, @Param("emailList") List<String> emailList);
    void deleteAllTask();
    void updateSendResult(@Param("email")String email, @Param("result") String result, @Param("msg") String msg);
    List<CrmSendEmailTaskDTO> selectEmailResultList();
    List<SubscribeEmailDTO> selectSubscribeEmailList();
}
