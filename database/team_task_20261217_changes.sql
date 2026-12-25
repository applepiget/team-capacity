-- =====================================================================
-- team_task 任务模块变更脚本（2026-12-17）
-- 适用对象：已执行 20261207100000 及之前迁移、尚未应用 20261217 四项迁移的既有库
--           （全新库请按 database/migrations/ 文件名时间序依次执行，不要重复执行本文件）
-- 对应迁移：
--   20261217101500_add_task_detail_fields.sql   新增 22 个扩展字段
--   20261217110000_allow_task_owner_null.sql    owner_person_id 允许 NULL
--   20261217120000_drop_task_no_name_unique.sql 取消任务编号/名称唯一约束
--   20261217130000_add_task_sheet_status.sql    新增任务单状态字段（与任务状态 status 无关）
-- 规范：无外键、无函数/触发器/视图；utf8mb4_bin；InnoDB
-- 执行前请先备份：
--   mysqldump -h127.0.0.1 -uroot -p team_capacity > team_capacity_backup_$(date +%Y%m%d%H%M).sql
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1) 按《任务详情.xls》29 列新增 22 个扩展字段（全部允许 NULL、不设默认值）
--    1 任务名称/2 任务编号/9 任务单状态/15~18 里程碑与总工作量沿用既有列
-- ---------------------------------------------------------------------
ALTER TABLE `team_task`
  ADD COLUMN `task_category`             VARCHAR(32)   NULL COMMENT '任务分类' AFTER `task_name`,
  ADD COLUMN `task_type`                 VARCHAR(32)   NULL COMMENT '任务类型' AFTER `task_category`,
  ADD COLUMN `software_center_req_no`    VARCHAR(64)   NULL COMMENT '软件中心需求编号' AFTER `task_type`,
  ADD COLUMN `lead_dept_name`            VARCHAR(100)  NULL COMMENT '牵头部门' AFTER `software_center_req_no`,
  ADD COLUMN `lead_product_name`         VARCHAR(100)  NULL COMMENT '牵头产品' AFTER `lead_dept_name`,
  ADD COLUMN `planned_batch`             VARCHAR(50)   NULL COMMENT '拟定批次' AFTER `lead_product_name`,
  ADD COLUMN `req_item_name`             VARCHAR(200)  NULL COMMENT '需求项名称' AFTER `planned_batch`,
  ADD COLUMN `product_en_name`           VARCHAR(100)  NULL COMMENT '产品英文名称' AFTER `req_item_name`,
  ADD COLUMN `version_desc`              VARCHAR(100)  NULL COMMENT '版本情况' AFTER `product_en_name`,
  ADD COLUMN `impl_dept_name`            VARCHAR(100)  NULL COMMENT '实施部门名称' AFTER `version_desc`,
  ADD COLUMN `impl_team_name`            VARCHAR(100)  NULL COMMENT '实施团队名称' AFTER `impl_dept_name`,
  ADD COLUMN `func_workload`             DECIMAL(8,1)  NULL COMMENT '功能工作量（人天）' AFTER `workload`,
  ADD COLUMN `non_func_workload`         DECIMAL(8,1)  NULL COMMENT '非功能工作量（人天）' AFTER `func_workload`,
  ADD COLUMN `control_workload`          DECIMAL(8,1)  NULL COMMENT '管控工作量（人天）' AFTER `non_func_workload`,
  ADD COLUMN `vendor_func_workload`      DECIMAL(8,1)  NULL COMMENT '厂商功能工作量（人天）' AFTER `control_workload`,
  ADD COLUMN `vendor_non_func_workload`  DECIMAL(8,1)  NULL COMMENT '厂商非功能工作量（人天）' AFTER `vendor_func_workload`,
  ADD COLUMN `branch_func_workload`      DECIMAL(8,1)  NULL COMMENT '分行功能工作量（人天）' AFTER `vendor_non_func_workload`,
  ADD COLUMN `branch_non_func_workload`  DECIMAL(8,1)  NULL COMMENT '分行非功能工作量（人天）' AFTER `branch_func_workload`,
  ADD COLUMN `function_point`            DECIMAL(10,2) NULL COMMENT '功能点数' AFTER `branch_non_func_workload`,
  ADD COLUMN `func_test_workload`        DECIMAL(8,1)  NULL COMMENT '功能测试工作量（人天）' AFTER `function_point`,
  ADD COLUMN `non_func_test_workload`    DECIMAL(8,1)  NULL COMMENT '非功能测试工作量（人天）' AFTER `func_test_workload`,
  ADD COLUMN `perf_test_workload`        DECIMAL(8,1)  NULL COMMENT '性能测试工作量（人天）' AFTER `non_func_test_workload`;

-- ---------------------------------------------------------------------
-- 2) 导入模板不含参与人/负责人：允许任务暂无负责人
-- ---------------------------------------------------------------------
ALTER TABLE `team_task`
  MODIFY COLUMN `owner_person_id` VARCHAR(32) NULL
      COMMENT '负责人ID（冗余，与关系表 is_owner=1 同事务同步；导入任务可暂无负责人）';

-- ---------------------------------------------------------------------
-- 3) 任务编号与任务名称取消唯一约束（同一大任务下多个需求项可共用编号/名称）
--    保留普通索引，保证按编号/名称检索与排序性能
-- ---------------------------------------------------------------------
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

-- ---------------------------------------------------------------------
-- 4) 新增独立「任务单状态」字段（如 归档；与任务流转状态 status 无关）
-- ---------------------------------------------------------------------
ALTER TABLE `team_task`
  ADD COLUMN `task_sheet_status` VARCHAR(32) COLLATE utf8mb4_bin NULL
      COMMENT '任务单状态（新建/导入时填写，如 归档；与任务状态 status 无关）' AFTER `planned_batch`;

-- =====================================================================
-- 回滚脚本（谨慎执行；会丢失新增列数据，且需先清理重复编号/名称、补齐为空负责人）
-- =====================================================================
-- -- 4) 删除任务单状态列
-- ALTER TABLE `team_task` DROP COLUMN `task_sheet_status`;
--
-- -- 3) 恢复唯一索引
-- ALTER TABLE `team_task`
--   DROP INDEX `idx_task_no`,
--   DROP INDEX `idx_task_name`,
--   ADD UNIQUE INDEX `uk_task_no` (`task_no`),
--   ADD UNIQUE INDEX `uk_task_name` (`task_name`);
--
-- -- 2) 恢复负责人 NOT NULL（执行前须确保无 owner_person_id 为空的行）
-- ALTER TABLE `team_task`
--   MODIFY COLUMN `owner_person_id` VARCHAR(32) NOT NULL
--       COMMENT '负责人ID（冗余，与关系表 is_owner=1 同事务同步）';
--
-- -- 1) 删除 22 个扩展字段
-- ALTER TABLE `team_task`
--   DROP COLUMN `perf_test_workload`,
--   DROP COLUMN `non_func_test_workload`,
--   DROP COLUMN `func_test_workload`,
--   DROP COLUMN `function_point`,
--   DROP COLUMN `branch_non_func_workload`,
--   DROP COLUMN `branch_func_workload`,
--   DROP COLUMN `vendor_non_func_workload`,
--   DROP COLUMN `vendor_func_workload`,
--   DROP COLUMN `control_workload`,
--   DROP COLUMN `non_func_workload`,
--   DROP COLUMN `func_workload`,
--   DROP COLUMN `impl_team_name`,
--   DROP COLUMN `impl_dept_name`,
--   DROP COLUMN `version_desc`,
--   DROP COLUMN `product_en_name`,
--   DROP COLUMN `req_item_name`,
--   DROP COLUMN `planned_batch`,
--   DROP COLUMN `lead_product_name`,
--   DROP COLUMN `lead_dept_name`,
--   DROP COLUMN `software_center_req_no`,
--   DROP COLUMN `task_type`,
--   DROP COLUMN `task_category`;
