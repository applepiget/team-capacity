-- =====================================================================
-- M-04 配置与日历：全局配置种子（仅开发/联调环境）
-- 关联设计：docs/design/M-04-配置与日历-设计方案.md §3.5
-- 说明：M-03 产能核算样例的基准是「系数 1.20」，种子必须与之对齐，
--       否则 M-03 的 AC 基准（capacity=132.0）在本地跑不出来。
--       生产环境不执行本文件：首次读取时由 SettingWriteService 懒初始化。
-- =====================================================================

-- ===== up =====
INSERT INTO `team_setting`
  (`id`, `saturation_factor`, `online_excluded`, `near_days`, `created_at`, `updated_at`, `created_by`, `updated_by`)
VALUES
  (1, 1.20, 1, 7, '2026-12-07 10:00:00', '2026-12-07 10:00:00', 'system', 'system');

-- 期望值（与 M-03 核算样例对齐）：
--   saturation_factor = 1.20  → 5 人 × 22 工作日 × 1.20 = 132.0
--   online_excluded   = 1     → 已投产(status=50)移出已排期
--   near_days         = 7     → M-02 里程碑临近提醒 7 天

-- ===== down =====
-- DELETE FROM `team_setting` WHERE `id` = 1;
