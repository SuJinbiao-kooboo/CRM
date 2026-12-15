package com.ruoyi.wexinAuto.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.ruoyi.common.core.domain.BaseEntity;
import lombok.Data;

import java.util.Date;
import java.util.List;

/** 微信询报价待审批任务。 */
@Data
public class WeChatOfferTask extends BaseEntity {
    private Long id;
    private String sourceUsername;
    private Long sourceLocalId;
    private String sourceServerId;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date sourceMessageTime;
    private String sourceCategory;
    /** 任务来源：消息自动 / 人工手动 / 自动询Offer */
    private String taskSource;
    private String taskType;
    private String sendType;
    /** 发送方式：DIRECT 逐目标直发 / FORWARD 先发文件传输助手再微信转发 */
    private String deliveryMode;
    private String oriTarget;
    private String oriMsg;
    private String pnOriginal;
    private String pnNormalized;
    private String brand;
    private String productType;
    private String spec;
    private Integer qty;
    private Double oriPrice;
    private Double offerPrice;
    private String sendTarget;
    private String sendTargetSuccess;
    private String sendContent;
    private String handleStatus;
    private Integer sendAttempts;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date lastAttemptAt;
    private String lastError;
    private String matchedInqJson;
    private String offerJson;
    private String approvedBy;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date approvedAt;
    private String approvalReason;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date sentAt;

    private String beginTime;
    private String endTime;
    private String pnKeyword;
    private String queryKeyword;
    private Boolean exceptionOnly;
    private List<WeChatTaskTarget> targets;
    private List<WeChatTaskTarget> successTargets;
    private List<WeChatTaskPreview> previews;

    /** 发送目标聊天对象筛选：前端多选后按换行拼接。 */
    private String sendTargets;
    /** 拆分后的发送目标聊天对象名称，仅用于查询条件。 */
    @JsonIgnore
    private List<String> sendTargetNames;
}
