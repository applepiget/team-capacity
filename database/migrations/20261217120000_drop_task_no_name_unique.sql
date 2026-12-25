-- =====================================================================
-- M-02 任务编号与任务名称取消唯一约束
-- 背景：一个「任务」是大的版本/项目任务，其下按「需求项名称」拆成多个小任务；
--       因此多条 team_task 记录需要允许共用同一个任务编号与任务名称。
-- 约束：无外键、无函数；仅删除两个唯一索引并补普通索引（保留按编号/名称检索性能）。
-- =====================================================================

-- ===== up =====
ALTER TABLE `team_task`
  DROP INDEX `uk_task_no`,
  DROP INDEX `uk_task_name`,
  ADD INDEX `idx_task_no` (`task_no`),
  ADD INDEX `idx_task_name` (`task_name`);

ALTER TABLE `team_task`
  MODIFY COLUMN `task_no` VARCHAR(24) COLLATE utf8mb4_bin NOT NULL
      COMMENT '任务编号，手工录入或导入模板提供，可重复（同一大任务下多个需求项共用），创建后不变',
  MODIFY COLUMN `task_name` VARCHAR(100) COLLATE utf8mb4_bin NOT NULL
      COMMENT '任务名称（大任务名称，可重复；由需求项名称区分具体小任务）';

-- ===== down =====
-- 注意：回滚前必须先清理重复的任务编号与任务名称，否则重建唯一索引会失败
-- ALTER TABLE `team_task`
--   DROP INDEX `idx_task_no`,
--   DROP INDEX `idx_task_name`,
--   ADD UNIQUE INDEX `uk_task_no` (`task_no`),
--   ADD UNIQUE INDEX `uk_task_name` (`task_name`);
