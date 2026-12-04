-- 2026-11-28 供应商好价Offer规则与采购群定时推送
-- 规则按合作方向自动生成，可页面调整消费级/服务器、产品类型、产品品牌三个条件。

CREATE TABLE IF NOT EXISTS crm_offer_rule (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    rule_type VARCHAR(32) NOT NULL DEFAULT 'GOOD_OFFER' COMMENT '规则类型：GOOD_OFFER好价Offer/INQ询价',
    direction VARCHAR(128) NOT NULL COMMENT '合作方向(字典 crm_supplier_cooperation_direction)',
    usage_segment VARCHAR(16) NULL COMMENT '消费级/服务器，空=不限',
    product_types VARCHAR(512) NULL COMMENT '产品类型，多个逗号分隔，空=不限',
    brands VARCHAR(1024) NULL COMMENT '产品品牌，多个逗号分隔，空=不限',
    enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用:1启用,0停用',
    direction_sort INT NOT NULL DEFAULT 0 COMMENT '合作方向字典排序',
    remark VARCHAR(500) NULL COMMENT '备注',
    create_by VARCHAR(64) NULL COMMENT '创建人',
    create_time DATETIME NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_by VARCHAR(64) NULL COMMENT '更新人',
    update_time DATETIME NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_offer_rule_type_direction (rule_type, direction),
    KEY idx_offer_rule_type_enabled (rule_type, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='好价Offer/INQ规则';

-- 菜单：CRM管理 -> 好价Offer规则
INSERT INTO sys_menu
    (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type,
     visible, status, perms, icon, create_by, create_time, remark)
SELECT 2257, '好价Offer规则', 1200, 92, 'offerRule', 'crm/offerRule/index', 1, 0, 'C',
       '0', '0', 'crm:offerRule:list', 'validCode', 'admin', NOW(),
       '按合作方向配置好价Offer/INQ的消费级服务器、产品类型、产品品牌规则'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_menu WHERE perms = 'crm:offerRule:list' AND menu_type = 'C'
);

INSERT INTO sys_menu
    (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type,
     visible, status, perms, icon, create_by, create_time, remark)
SELECT 2258, '规则查询', 2257, 1, '', '', 1, 0, 'F', '0', '0', 'crm:offerRule:query', '#', 'admin', NOW(), ''
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'crm:offerRule:query');

INSERT INTO sys_menu
    (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type,
     visible, status, perms, icon, create_by, create_time, remark)
SELECT 2259, '规则新增', 2257, 2, '', '', 1, 0, 'F', '0', '0', 'crm:offerRule:add', '#', 'admin', NOW(), ''
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'crm:offerRule:add');

INSERT INTO sys_menu
    (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type,
     visible, status, perms, icon, create_by, create_time, remark)
SELECT 2260, '规则修改', 2257, 3, '', '', 1, 0, 'F', '0', '0', 'crm:offerRule:edit', '#', 'admin', NOW(), ''
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'crm:offerRule:edit');

INSERT INTO sys_menu
    (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type,
     visible, status, perms, icon, create_by, create_time, remark)
SELECT 2261, '规则删除', 2257, 4, '', '', 1, 0, 'F', '0', '0', 'crm:offerRule:remove', '#', 'admin', NOW(), ''
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'crm:offerRule:remove');

INSERT INTO sys_menu
    (menu_id, menu_name, parent_id, order_num, path, component, is_frame, is_cache, menu_type,
     visible, status, perms, icon, create_by, create_time, remark)
SELECT 2262, '同步合作方向', 2257, 5, '', '', 1, 0, 'F', '0', '0', 'crm:offerRule:sync', '#', 'admin', NOW(), ''
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE perms = 'crm:offerRule:sync');

-- 菜单授权：超级管理员(1)、普通角色(2) 与 管理员(100)，与现有 CRM 菜单保持一致
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
FROM (SELECT 1 AS role_id UNION SELECT 2 UNION SELECT 100) r
CROSS JOIN (
    SELECT 2257 AS menu_id UNION SELECT 2258 UNION SELECT 2259 UNION SELECT 2260
    UNION SELECT 2261 UNION SELECT 2262
) m
WHERE NOT EXISTS (
    SELECT 1 FROM sys_role_menu rm WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id
);

-- 定时任务：同一入口拆为两个 cron，精确覆盖 10:30 / 12:00 / 14:00 / 16:00 / 18:00
INSERT INTO sys_job
    (job_name, job_group, invoke_target, cron_expression, misfire_policy, concurrent, status,
     allowed_ips, create_by, create_time, remark)
SELECT '好价Offer-供应商采购群-10:30', 'WECHAT',
       'supplierGoodOfferScheduler.pushGoodOffers()', '0 30 10 * * ?', '3', '1', '0',
       COALESCE((SELECT MAX(allowed_ips) FROM sys_job WHERE job_group = 'WECHAT' AND allowed_ips <> ''), ''),
       'admin', NOW(),
       '每天10:30按合作方向规则推送好价Offer到B级及以上供应商采购群；审批状态读取供应商自动审批'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_job WHERE job_name = '好价Offer-供应商采购群-10:30'
);

INSERT INTO sys_job
    (job_name, job_group, invoke_target, cron_expression, misfire_policy, concurrent, status,
     allowed_ips, create_by, create_time, remark)
SELECT '好价Offer-供应商采购群-12/14/16/18', 'WECHAT',
       'supplierGoodOfferScheduler.pushGoodOffers()', '0 0 12,14,16,18 * * ?', '3', '1', '0',
       COALESCE((SELECT MAX(allowed_ips) FROM sys_job WHERE job_group = 'WECHAT' AND allowed_ips <> ''), ''),
       'admin', NOW(),
       '每天12:00/14:00/16:00/18:00按合作方向规则推送好价Offer到B级及以上供应商采购群；审批状态读取供应商自动审批'
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM sys_job WHERE job_name = '好价Offer-供应商采购群-12/14/16/18'
);
