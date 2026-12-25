-- =====================================================================
-- 任务状态口径调整：清除导入时回填的计划起止日期（2026-12-18）
-- 背景：导入模板不含计划开始/结束日期，旧逻辑按「计划开始 = 测试版本时间、
--       计划结束 = 投产时间」回填，导致测试版本时间未到的任务被判为「待开始」
--       且永远不会进入「开发中」。新口径：缺计划开始日期时，测试版本时间前
--       视为「开发中」，故需把导入回填出来的值清回 NULL。
-- 影响范围：仅命中「plan_start_date = ft_date 且 plan_end_date = prod_date」的行，
--           即旧导入回填的典型特征；人工填写过计划区间的任务不会被改写。
-- 规范：纯数据订正，不改表结构；执行后重启应用会按新口径全量刷新状态。
-- 执行前备份：
--   mysqldump -h127.0.0.1 -uroot -p team_capacity > team_capacity_backup_$(date +%Y%m%d%H%M).sql
-- =====================================================================

UPDATE `team_task`
   SET `plan_start_date` = NULL,
       `plan_end_date`   = NULL
 WHERE `is_deleted` = 0
   AND `plan_start_date` IS NOT NULL
   AND `plan_end_date` IS NOT NULL
   AND `plan_start_date` = `ft_date`
   AND `plan_end_date` = `prod_date`;
