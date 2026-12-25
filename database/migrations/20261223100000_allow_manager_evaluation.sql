-- =====================================================================
-- M-08 迭代：系统管理员可提交主观评价
-- 背景：管理员账号通常不绑定人员，而 team_line_evaluation.evaluator_person_id
--       原为 NOT NULL（仅团队负责人可评价）。放开为空后，管理员提交的
--       主观评价记录中评分人人员ID为空，记录列表展示为「系统管理员」。
-- 约束：仅放开 NOT NULL，不改列类型与索引；无外键、无函数。
-- =====================================================================

-- ===== up =====
ALTER TABLE `team_line_evaluation`
  MODIFY COLUMN `evaluator_person_id` VARCHAR(32) NULL
      COMMENT '评分人人员ID（团队负责人；系统管理员未绑定人员时为空）';

-- ===== down =====
-- 注意：回滚前须先清理或补齐 evaluator_person_id 为空的评价记录
-- ALTER TABLE `team_line_evaluation`
--   MODIFY COLUMN `evaluator_person_id` VARCHAR(32) NOT NULL
--       COMMENT '评分人人员ID（团队负责人）';
