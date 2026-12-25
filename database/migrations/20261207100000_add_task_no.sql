-- =====================================================================
-- M-02 任务与参与人：新增任务编号 task_no
-- 关联设计：docs/design/M-02-任务与参与人-设计方案.md §2.3 / §3.2
-- 约束：无外键、无 TIMESTAMP、无函数；回填一律显式 UPDATE，不依赖 DATE_FORMAT/CONCAT
-- =====================================================================

-- ===== up =====
-- 先加可空列：表里已有数据，直接加 NOT NULL 无默认值会被 MySQL 拒绝（严格模式下）
ALTER TABLE `team_task`
  ADD COLUMN `task_no` VARCHAR(24) NULL COMMENT '任务编号，格式 RW-yyyyMMdd-NNN，应用层生成，创建后不变' AFTER `id`;

-- ---------------------------------------------------------------------
-- 回填历史行：按 created_at 升序、同日按 id 升序分配当日流水
--
-- 为什么不用一条 CONCAT(DATE_FORMAT(...)) 批量回填：项目数据库红线禁函数，
-- 且一次性脚本用函数会把「编号规则」写进 DDL 而非代码，后续改规则时两处不一致。
-- 这里把 12 行逐条写死，代价是脚本长 12 行，收益是可审计、可重放、与
-- TaskNoGenerator 的规则一眼能对上。
--
-- 已逻辑删除的 4 行（2026-12-04）同样回填：它们的编号在业务上仍然占用，
-- 留空会让后续取号把已用过的号重新发出去，撞 uk_task_no。
-- ---------------------------------------------------------------------
UPDATE `team_task` SET `task_no` = 'RW-20251103-001' WHERE `id` = '2000000000000000005';
UPDATE `team_task` SET `task_no` = 'RW-20260105-001' WHERE `id` = '2000000000000000001';
UPDATE `team_task` SET `task_no` = 'RW-20260112-001' WHERE `id` = '2000000000000000008';
UPDATE `team_task` SET `task_no` = 'RW-20260202-001' WHERE `id` = '2000000000000000002';
UPDATE `team_task` SET `task_no` = 'RW-20260223-001' WHERE `id` = '2000000000000000006';
UPDATE `team_task` SET `task_no` = 'RW-20260302-001' WHERE `id` = '2000000000000000003';
UPDATE `team_task` SET `task_no` = 'RW-20260309-001' WHERE `id` = '2000000000000000004';
UPDATE `team_task` SET `task_no` = 'RW-20260406-001' WHERE `id` = '2000000000000000007';
UPDATE `team_task` SET `task_no` = 'RW-20261204-001' WHERE `id` = '2128748987367428096';
UPDATE `team_task` SET `task_no` = 'RW-20261204-002' WHERE `id` = '2128748988034322432';
UPDATE `team_task` SET `task_no` = 'RW-20261204-003' WHERE `id` = '2128749188765323264';
UPDATE `team_task` SET `task_no` = 'RW-20261204-004' WHERE `id` = '2128749191072190464';

-- 收紧为非空 + 唯一键。唯一键是并发取号的最后一道防线：
-- 应用层「当日最大号 + 1」存在并发窗口，靠它把重复插入变成可捕获的异常。
ALTER TABLE `team_task`
  MODIFY COLUMN `task_no` VARCHAR(24) NOT NULL COMMENT '任务编号，格式 RW-yyyyMMdd-NNN，应用层生成，创建后不变',
  ADD UNIQUE KEY `uk_task_no` (`task_no`);

-- ===== down =====
-- ALTER TABLE `team_task`
--   DROP INDEX `uk_task_no`,
--   DROP COLUMN `task_no`;
