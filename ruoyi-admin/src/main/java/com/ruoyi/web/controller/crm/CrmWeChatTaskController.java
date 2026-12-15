package com.ruoyi.web.controller.crm;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.wexinAuto.model.WeChatManualTaskRequest;
import com.ruoyi.wexinAuto.model.WeChatOfferTask;
import com.ruoyi.wexinAuto.model.WeChatTaskBatchRequest;
import com.ruoyi.wexinAuto.service.WeChatOfferTaskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** 微信询报价任务审批与发送入口。 */
@RestController
@RequestMapping("/crm/wechat-task")
public class CrmWeChatTaskController extends BaseController {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private WeChatOfferTaskService taskService;

    @PreAuthorize("@ss.hasPermi('wechat:task:list')")
    @GetMapping("/list")
    public TableDataInfo list(WeChatOfferTask query) {
        if (StringUtils.isBlank(query.getBeginTime())) {
            query.setBeginTime(LocalDateTime.now().minusDays(30).format(TIME));
        }
        startPage();
        return getDataTable(taskService.selectTaskList(query));
    }

    /** 任务列表“发送目标”下拉数据：供应商销售群+采购群去重。 */
    @PreAuthorize("@ss.hasPermi('wechat:task:list')")
    @GetMapping("/target-options")
    public AjaxResult targetOptions() {
        return success(taskService.listSendTargetOptions());
    }

    /** 任务列表页自动生成、自动发送开关状态。 */
    @PreAuthorize("@ss.hasPermi('wechat:task:list')")
    @GetMapping("/config")
    public AjaxResult config() {
        return success(taskService.taskSwitches());
    }

    @PreAuthorize("@ss.hasPermi('wechat:task:generate')")
    @Log(title = "微信询报价任务自动生成开关", businessType = BusinessType.UPDATE)
    @PostMapping("/generate/config")
    public AjaxResult updateGenerateConfig(@RequestBody(required = false) Map<String, Object> body) {
        if (body == null || !body.containsKey("enabled")) {
            return error("缺少enabled参数");
        }
        String value = String.valueOf(body.get("enabled"));
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            return error("enabled只能为true或false");
        }
        return success(taskService.updateTaskGenerateEnabled(Boolean.parseBoolean(value)));
    }

    @PreAuthorize("@ss.hasPermi('wechat:task:send')")
    @Log(title = "微信询报价任务自动发送开关", businessType = BusinessType.UPDATE)
    @PostMapping("/send/config")
    public AjaxResult updateSendConfig(@RequestBody(required = false) Map<String, Object> body) {
        if (body == null || !body.containsKey("enabled")) {
            return error("缺少enabled参数");
        }
        String value = String.valueOf(body.get("enabled"));
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            return error("enabled只能为true或false");
        }
        return success(taskService.updateTaskSendEnabled(Boolean.parseBoolean(value)));
    }

    /** 供应商自动询Offer定时任务：新建任务是否自动审批。 */
    @PreAuthorize("@ss.hasPermi('wechat:task:approve')")
    @Log(title = "自动询Offer任务自动审批开关", businessType = BusinessType.UPDATE)
    @PostMapping("/auto-inquiry-offer-approve/config")
    public AjaxResult updateAutoInquiryOfferApproveConfig(@RequestBody(required = false) Map<String, Object> body) {
        if (body == null || !body.containsKey("enabled")) {
            return error("缺少enabled参数");
        }
        String value = String.valueOf(body.get("enabled"));
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            return error("enabled只能为true或false");
        }
        return success(taskService.updateAutoInquiryOfferAutoApproveEnabled(Boolean.parseBoolean(value)));
    }

    /** 好价Offer定时任务：新建任务是否自动审批。 */
    @PreAuthorize("@ss.hasPermi('wechat:task:approve')")
    @Log(title = "好价Offer任务自动审批开关", businessType = BusinessType.UPDATE)
    @PostMapping("/good-offer-approve/config")
    public AjaxResult updateGoodOfferApproveConfig(@RequestBody(required = false) Map<String, Object> body) {
        if (body == null || !body.containsKey("enabled")) {
            return error("缺少enabled参数");
        }
        String value = String.valueOf(body.get("enabled"));
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            return error("enabled只能为true或false");
        }
        return success(taskService.updateGoodOfferAutoApproveEnabled(Boolean.parseBoolean(value)));
    }

    @PreAuthorize("@ss.hasPermi('wechat:task:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable Long id) {
        return success(taskService.selectTaskById(id));
    }

    /**
     * 手工新增任务弹窗的供应商候选列表。
     *
     * <p>仅返回启用、已配置销售群或采购群且不是“未关联”兜底供应商的记录；
     * groupSide=sales/purchase/all，all 或空表示两种群任一即可；
     * keyword 支持供应商名称、编码和别名，direction 按合作方向匹配。</p>
     */
    @PreAuthorize("@ss.hasPermi('wechat:task:generate')")
    @GetMapping("/manual/suppliers")
    public AjaxResult manualSuppliers(@RequestParam(required = false) String keyword,
                                      @RequestParam(required = false) String direction,
                                      @RequestParam(required = false) String groupSide) {
        return success(taskService.listManualTaskSuppliers(keyword, direction, groupSide));
    }

    /**
     * 创建一条人工手动微信任务。
     *
     * <p>用户粘贴的原文会原样保存；一个任务可携带多个销售群或采购群发送目标，
     * 目标数量不设上限，群名/伙伴字段每个最多 300 字符。任务默认使用微信转发
     * （先发文件传输助手，再每批最多 9 个目标分别发送）。创建后进入待审批状态，
     * 复用现有批量审批和发送扫描流程。</p>
     */
    @PreAuthorize("@ss.hasPermi('wechat:task:generate')")
    @Log(title = "手工新增微信询报价任务", businessType = BusinessType.INSERT)
    @PostMapping("/manual")
    public AjaxResult createManual(@RequestBody WeChatManualTaskRequest request) {
        return success(taskService.createManualTask(request));
    }

    /**
     * 创建一条人工手动任务，并直接置为“已审批待发送”。
     *
     * <p>该入口跳过待审批状态，必须同时具备任务生成和任务审批权限；
     * 审批人记录为当前登录用户，后续由发送扫描按现有流程发送。</p>
     */
    @PreAuthorize("@ss.hasPermi('wechat:task:generate') and @ss.hasPermi('wechat:task:approve')")
    @Log(title = "手工新增已审批微信询报价任务", businessType = BusinessType.INSERT)
    @PostMapping("/manual/approved")
    public AjaxResult createManualApproved(@RequestBody WeChatManualTaskRequest request) {
        return success(taskService.createManualTask(request, true));
    }

    @PreAuthorize("@ss.hasPermi('wechat:task:approve')")
    @Log(title = "微信询报价任务审批", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/approve")
    public AjaxResult approve(@PathVariable Long id, @RequestBody WeChatOfferTask form) {
        form.setId(id);
        return toAjax(taskService.approve(form));
    }

    @PreAuthorize("@ss.hasPermi('wechat:task:approve')")
    @Log(title = "微信询报价任务批量审批", businessType = BusinessType.UPDATE)
    @PostMapping("/batch-approve")
    public AjaxResult batchApprove(@RequestBody WeChatTaskBatchRequest form) {
        return success(taskService.batchApprove(form.getIds(), form.getHandleStatus(), form.getApprovalReason()));
    }

    @PreAuthorize("@ss.hasPermi('wechat:task:generate')")
    @Log(title = "微信询报价任务生成", businessType = BusinessType.UPDATE)
    @PostMapping("/generate")
    public AjaxResult generate(@RequestBody(required = false) Map<String, Object> body) {
        Object chat = body == null ? null : body.get("chat");
        return success(taskService.generateOnce(chat == null ? null : String.valueOf(chat).trim(), true));
    }

    @PreAuthorize("@ss.hasPermi('wechat:task:send')")
    @Log(title = "微信询报价任务发送", businessType = BusinessType.UPDATE)
    @PostMapping("/send")
    public AjaxResult send() {
        return success(taskService.sendOnce(true));
    }

    @PreAuthorize("@ss.hasPermi('wechat:task:send')")
    @Log(title = "微信询报价任务确认未发送", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/confirm-not-sent")
    public AjaxResult confirmNotSent(@PathVariable Long id) {
        return toAjax(taskService.confirmNotSent(id));
    }

    @PreAuthorize("@ss.hasPermi('wechat:task:remove')")
    @Log(title = "微信询报价任务删除", businessType = BusinessType.DELETE)
    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable Long id) {
        return toAjax(taskService.deleteTask(id));
    }

    @PreAuthorize("@ss.hasPermi('wechat:task:remove')")
    @Log(title = "微信询报价任务批量删除", businessType = BusinessType.DELETE)
    @PostMapping("/batch-remove")
    public AjaxResult batchRemove(@RequestBody WeChatTaskBatchRequest form) {
        return success(taskService.batchRemove(form.getIds(), Boolean.TRUE.equals(form.getRevertSource())));
    }
}
