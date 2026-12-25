-- 2026-12-18 任务计划起止日期改为选填：导入模板不含计划开始/结束日期，缺计划开始时
-- 测试版本时间前按「开发中」判定（不再回填计划开始 = 测试版本时间）
-- 规范：无外键、无函数/触发器/视图；执行前请先备份
ALTER TABLE `team_task`
  MODIFY COLUMN `plan_start_date` DATE NULL COMMENT '计划开始日期（选填）',
  MODIFY COLUMN `plan_end_date`   DATE NULL COMMENT '计划结束日期（选填）';
