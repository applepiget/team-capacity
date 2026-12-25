-- =====================================================================
-- 2026-12-21 任务与需求项拆分：新增 team_task_item（需求项子表），
-- 同一任务（task_no + task_name）的多行归并为一个任务 + 多个需求项；
-- team_task 的 workload / func_workload / non_func_workload / control_workload
-- 改为任务级汇总列（服务端写入），其余需求项级明细列迁入子表后删除。
--
-- 规范：无外键、无函数/触发器/视图、utf8mb4_bin、InnoDB、逻辑删除；
-- 执行前必须备份；本脚本第 1 步会生成备份表 team_task_bak_20261221。
-- =====================================================================

-- ===== up =====

-- 1) 备份任务主表（保留全部原列与旧数据，回滚依据）
CREATE TABLE IF NOT EXISTS `team_task_bak_20261221` LIKE `team_task`;
INSERT INTO `team_task_bak_20261221` SELECT * FROM `team_task`;

-- 2) 需求项子表
CREATE TABLE IF NOT EXISTS `team_task_item` (
  `id`                      VARCHAR(32)   NOT NULL                COMMENT '需求项ID（雪花/迁移生成）',
  `task_id`                 VARCHAR(32)   NOT NULL                COMMENT '所属任务ID',
  `item_name`               VARCHAR(200)      NULL                COMMENT '需求项名称',
  `sort_no`                 INT           NOT NULL DEFAULT 0      COMMENT '展示顺序',
  `workload`                DECIMAL(8,1)      NULL                COMMENT '需求项总工作量（人天）',
  `func_workload`           DECIMAL(8,1)      NULL                COMMENT '功能工作量（人天）',
  `non_func_workload`       DECIMAL(8,1)      NULL                COMMENT '非功能工作量（人天）',
  `control_workload`        DECIMAL(8,1)      NULL                COMMENT '管控工作量（人天）',
  `vendor_func_workload`    DECIMAL(8,1)      NULL                COMMENT '厂商功能工作量（人天）',
  `vendor_non_func_workload` DECIMAL(8,1)     NULL                COMMENT '厂商非功能工作量（人天）',
  `branch_func_workload`    DECIMAL(8,1)      NULL                COMMENT '分行功能工作量（人天）',
  `branch_non_func_workload` DECIMAL(8,1)     NULL                COMMENT '分行非功能工作量（人天）',
  `function_point`          DECIMAL(10,2)     NULL                COMMENT '功能点数',
  `func_test_workload`      DECIMAL(8,1)      NULL                COMMENT '功能测试工作量（人天）',
  `non_func_test_workload`  DECIMAL(8,1)      NULL                COMMENT '非功能测试工作量（人天）',
  `perf_test_workload`      DECIMAL(8,1)      NULL                COMMENT '性能测试工作量（人天）',
  `created_at`              DATETIME      NOT NULL                COMMENT '创建时间',
  `updated_at`              DATETIME      NOT NULL                COMMENT '更新时间',
  `created_by`              VARCHAR(32)       NULL                COMMENT '创建人',
  `updated_by`              VARCHAR(32)       NULL                COMMENT '更新人',
  `is_deleted`              TINYINT       NOT NULL DEFAULT 0      COMMENT '逻辑删除：0 正常 / 1 已删除',
  PRIMARY KEY (`id`),
  KEY `idx_task_sort` (`task_id`, `is_deleted`, `sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='任务需求项（任务下多个需求项及各自工作量）';

-- 3) 归并迁移：每组 (task_no, task_name) 取 id 最小的行作为任务主记录，
--    组内所有未删除行各生成一条需求项（task_id 统一指向主记录），
--    需求项 id 用窗口序号生成 32 位定长字符串（确定性、无随机函数）。
INSERT INTO `team_task_item` (
  `id`, `task_id`, `item_name`, `sort_no`,
  `workload`, `func_workload`, `non_func_workload`, `control_workload`,
  `vendor_func_workload`, `vendor_non_func_workload`, `branch_func_workload`, `branch_non_func_workload`,
  `function_point`, `func_test_workload`, `non_func_test_workload`, `perf_test_workload`,
  `created_at`, `updated_at`, `created_by`, `updated_by`, `is_deleted`
)
SELECT
  CONCAT('I', LPAD(ROW_NUMBER() OVER (ORDER BY t.task_no, t.task_name, t.id), 31, '0')),
  g.keep_id,
  t.req_item_name,
  ROW_NUMBER() OVER (PARTITION BY t.task_no, t.task_name ORDER BY t.id) - 1,
  t.workload, t.func_workload, t.non_func_workload, t.control_workload,
  t.vendor_func_workload, t.vendor_non_func_workload, t.branch_func_workload, t.branch_non_func_workload,
  t.function_point, t.func_test_workload, t.non_func_test_workload, t.perf_test_workload,
  t.created_at, t.updated_at, t.created_by, t.updated_by, 0
FROM `team_task` t
JOIN (
  SELECT `task_no`, `task_name`, MIN(`id`) AS keep_id
  FROM `team_task` WHERE `is_deleted` = 0
  GROUP BY `task_no`, `task_name`
) g ON g.`task_no` = t.`task_no` AND g.`task_name` = t.`task_name`
WHERE t.`is_deleted` = 0;

-- 4) 组内非主记录置为逻辑删除（保留原行，便于追溯与回滚）
UPDATE `team_task` t
JOIN (
  SELECT `task_no`, `task_name`, MIN(`id`) AS keep_id
  FROM `team_task` WHERE `is_deleted` = 0
  GROUP BY `task_no`, `task_name`
) g ON g.`task_no` = t.`task_no` AND g.`task_name` = t.`task_name`
SET t.`is_deleted` = 1, t.`updated_at` = NOW(), t.`updated_by` = 'migrate_split_item'
WHERE t.`is_deleted` = 0 AND t.`id` <> g.keep_id;

-- 5) 主记录汇总：总工作量、功能/非功能/管控工作量 = 需求项求和（null 按 0）
UPDATE `team_task` m
JOIN (
  SELECT `task_id`,
         SUM(COALESCE(`workload`, 0))          AS w,
         SUM(COALESCE(`func_workload`, 0))     AS f,
         SUM(COALESCE(`non_func_workload`, 0)) AS nf,
         SUM(COALESCE(`control_workload`, 0))  AS c
  FROM `team_task_item` WHERE `is_deleted` = 0
  GROUP BY `task_id`
) s ON s.`task_id` = m.`id`
SET m.`workload` = s.w,
    m.`func_workload` = s.f,
    m.`non_func_workload` = s.nf,
    m.`control_workload` = s.c,
    m.`updated_at` = NOW(),
    m.`updated_by` = 'migrate_split_item'
WHERE m.`is_deleted` = 0;

-- 6) 主表移除已迁入子表的需求项级列（备份表中仍保留）
ALTER TABLE `team_task`
  DROP COLUMN `req_item_name`,
  DROP COLUMN `vendor_func_workload`,
  DROP COLUMN `vendor_non_func_workload`,
  DROP COLUMN `branch_func_workload`,
  DROP COLUMN `branch_non_func_workload`,
  DROP COLUMN `function_point`,
  DROP COLUMN `func_test_workload`,
  DROP COLUMN `non_func_test_workload`,
  DROP COLUMN `perf_test_workload`;

-- ===== down =====
-- 回滚步骤（执行前先停写）：
-- 1) DROP TABLE IF EXISTS `team_task_item`;
-- 2) RENAME TABLE `team_task` TO `team_task_split_bak`, `team_task_bak_20261221` TO `team_task`;
-- 3) 注意：迁移后新产生的任务/变更不会出现在备份表里，存在数据丢失风险，需人工评估。
