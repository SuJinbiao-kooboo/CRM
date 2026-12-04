package com.ruoyi.web.controller.crm;

import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.domain.entity.SysDictData;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.crm.domain.CrmOfferRule;
import com.ruoyi.crm.service.ICrmOfferRuleService;
import com.ruoyi.system.service.ISysDictTypeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 好价Offer/INQ 规则配置。 */
@RestController
@RequestMapping("/crm/offerRule")
public class CrmOfferRuleController extends BaseController {

    @Autowired
    private ICrmOfferRuleService offerRuleService;

    @Autowired
    private ISysDictTypeService dictTypeService;

    @PreAuthorize("@ss.hasPermi('crm:offerRule:list')")
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false, defaultValue = "GOOD_OFFER") String ruleType) {
        startPage();
        List<CrmOfferRule> list = offerRuleService.selectRuleList(ruleType);
        return getDataTable(list);
    }

    /** 页面下拉选项：规则类型、消费/服务、产品类型、品牌、合作方向。 */
    @PreAuthorize("@ss.hasPermi('crm:offerRule:list')")
    @GetMapping("/options")
    public AjaxResult options(@RequestParam(required = false, defaultValue = "GOOD_OFFER") String ruleType) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ruleTypes", new Object[]{
                option(ICrmOfferRuleService.RULE_TYPE_GOOD_OFFER, "好价Offer规则"),
                option(ICrmOfferRuleService.RULE_TYPE_INQ, "INQ规则")
        });
        data.put("usageSegments", new Object[]{"消费级", "服务器"});
        data.put("productTypes", offerRuleService.listProductTypeOptions());
        data.put("brands", offerRuleService.listBrandOptions());
        List<SysDictData> directions = dictTypeService.selectDictDataByType(
                ICrmOfferRuleService.DIRECTION_DICT_TYPE);
        List<SysDictData> allowed = new java.util.ArrayList<>();
        if (directions != null) {
            for (SysDictData direction : directions) {
                if (direction != null && offerRuleService.isDirectionAllowed(ruleType, direction.getDictLabel())) {
                    allowed.add(direction);
                }
            }
        }
        data.put("directions", allowed);
        return success(data);
    }

    @PreAuthorize("@ss.hasPermi('crm:offerRule:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable Long id) {
        return success(offerRuleService.selectRuleById(id));
    }

    @PreAuthorize("@ss.hasPermi('crm:offerRule:add')")
    @Log(title = "好价Offer规则", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody CrmOfferRule rule) {
        return toAjax(offerRuleService.insertRule(rule));
    }

    @PreAuthorize("@ss.hasPermi('crm:offerRule:edit')")
    @Log(title = "好价Offer规则", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody CrmOfferRule rule) {
        return toAjax(offerRuleService.updateRule(rule));
    }

    @PreAuthorize("@ss.hasPermi('crm:offerRule:remove')")
    @Log(title = "好价Offer规则", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids) {
        return toAjax(offerRuleService.deleteRuleByIds(ids));
    }

    /** 把合作方向字典新增项同步为默认规则；已有规则保持不变。 */
    @PreAuthorize("@ss.hasPermi('crm:offerRule:sync')")
    @Log(title = "好价Offer规则同步合作方向", businessType = BusinessType.INSERT)
    @PostMapping("/sync")
    public AjaxResult sync(@RequestParam(required = false, defaultValue = "GOOD_OFFER") String ruleType) {
        return success(offerRuleService.syncDirections(ruleType));
    }

    private Map<String, Object> option(String value, String label) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("value", value);
        item.put("label", label);
        return item;
    }
}
