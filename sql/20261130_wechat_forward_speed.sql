-- 2026-11-30 微信任务转发提速
-- calm 档在 300 秒窗口内只允许 3 次写动作（send/forward），超出后强制冷却 60~150 秒。
-- 一次任务转发会消耗 2 次写动作（源消息 send + forward），因此每 1~2 批就会长时间停顿。
-- natural 档保留 2.5~6 秒拟人写间隔，但窗口内允许 6 次写动作，不再出现分钟级冷却。
UPDATE sys_dict_data
SET dict_value = 'natural',
    remark = '拟人节奏档位：calm(最慢/最保守) / natural(推荐) / fast(最快) / off(不节流，不建议)',
    update_time = NOW()
WHERE dict_type = 'wechat_send_config'
  AND dict_label = 'rhythm';
