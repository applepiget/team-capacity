-- =====================================================================
-- M-02 承接 29 列导入模板：任务允许暂无负责人
-- 背景：新导入模板（backend/任务详情.xls 29 列）不再包含「参与人/负责人」，
--       导入任务先入库、再在编辑弹窗补充参与人，因此 owner_person_id 必须允许为空。
-- 约束：无外键、无函数；仅放开 NOT NULL，不改列类型与索引。
-- =====================================================================

-- ===== up =====
ALTER TABLE `team_task`
  MODIFY COLUMN `owner_person_id` VARCHAR(32) NULL
      COMMENT '负责人ID（冗余，与关系表 is_owner=1 同事务同步；导入任务可暂无负责人）';

-- ===== down =====
-- 注意：回滚前必须先给所有 owner_person_id 为空的任务补齐负责人，否则 MODIFY NOT NULL 会失败
-- ALTER TABLE `team_task`
--   MODIFY COLUMN `owner_person_id` VARCHAR(32) NOT NULL
--       COMMENT '负责人ID（冗余，与关系表 is_owner=1 同事务同步）';
