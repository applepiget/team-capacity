-- 20261223180000_add_task_member_dev_task.sql
-- 任务-参与人关系增加「开发任务」字段：描述该成员在本任务中负责的具体工作。
-- 允许为空（历史数据与导入数据没有该字段），最长 500 字，由应用层校验。

-- ===== up =====
ALTER TABLE `team_task_member`
  ADD COLUMN `dev_task` VARCHAR(500) NULL COMMENT '开发任务（该成员在任务中的具体工作）' AFTER `is_owner`;

-- ===== down =====
-- ALTER TABLE `team_task_member` DROP COLUMN `dev_task`;
