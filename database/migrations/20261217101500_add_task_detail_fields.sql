-- =====================================================================
-- M-02 任务主表按《任务详情.xls》表头扩展字段
-- 需求来源：backend/任务详情.xls（单行表头，共 29 列）
-- 关联规范：.ai/specs/database.md（无外键/无函数/无 TIMESTAMP、enum、bit，utf8mb4_bin，InnoDB）
--
-- 表头与列映射（29 列 = 已有 7 列 + 新增 22 列）：
--   #1  任务名称            → task_name              （已有）
--   #2  任务编号            → task_no                （已有）
--   #3  任务分类            → task_category          （新增）
--   #4  任务类型            → task_type              （新增）
--   #5  软件中心需求编号    → software_center_req_no （新增）
--   #6  牵头部门            → lead_dept_name         （新增）
--   #7  牵头产品            → lead_product_name      （新增）
--   #8  拟定批次            → planned_batch          （新增）
--   #9  任务单状态          → status                 （已有：10 待开始…80 已取消，沿用状态机枚举）
--   #10 需求项名称          → req_item_name          （新增）
--   #11 产品英文名称        → product_en_name        （新增）
--   #12 版本情况            → version_desc           （新增；不能叫 version，已有乐观锁 version 列）
--   #13 实施部门名称        → impl_dept_name         （新增）
--   #14 实施团队名称        → impl_team_name         （新增）
--   #15 测试版本时间        → ft_date                （已有）
--   #16 正式版本时间        → release_date           （已有）
--   #17 投产时间            → prod_date              （已有）
--   #18 总工作量            → workload               （已有；计划工作量口径即总工作量）
--   #19 功能工作量          → func_workload          （新增）
--   #20 非功能工作量        → non_func_workload      （新增）
--   #21 管控工作量          → control_workload       （新增）
--   #22 厂商功能工作量      → vendor_func_workload   （新增）
--   #23 厂商非功能工作量    → vendor_non_func_workload （新增）
--   #24 分行功能工作量      → branch_func_workload   （新增）
--   #25 分行非功能工作量    → branch_non_func_workload （新增）
--   #26 功能点数            → function_point         （新增）
--   #27 功能测试工作量      → func_test_workload     （新增）
--   #28 非功能测试工作量    → non_func_test_workload （新增）
--   #29 性能测试工作量      → perf_test_workload     （新增）
--
-- 设计说明：
--   1) 新增列一律允许 NULL、不设 DEFAULT：模板导入时并非所有列都有值，存量行也没有这些数据，
--      且「未填写」与数值 0 不能混为一谈。
--   2) 不改动、不删除任何既有列：description / plan_start_date / plan_end_date / prev_status /
--      priority / owner_person_id / member_count 等仍被现有代码与产能核算使用。
--   3) 本次不新增索引：筛选与排序条件尚未确定，不凭猜测建索引；后续按真实 SQL 补 idx_。
--   4) 单条 ALTER 完成全部加列，避免多次重建表；新增列均无默认值，对存量数据影响最小。
-- =====================================================================

-- ===== up =====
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

-- ===== down =====
-- 注意：回滚会丢弃这 22 列中已录入的数据，执行前先确认无需保留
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
