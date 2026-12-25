-- =====================================================================
-- M-08 迭代：主观评价成员拖拽排名（按年度 + 周期保存，允许并列名次）
-- 背景：管理员/团队负责人在主观评价成员列表中拖拽或编辑名次，保存后按周期回显；
--       名次仅为评价辅助排序（不自动折算分数），同一名次可多人并列。
-- 约束：CREATE TABLE IF NOT EXISTS 幂等，可安全重跑；不新增权限点
--       （查看随 /line/evaluationOverview，保存复用 line:evaluate + manager/team_leader）。
-- =====================================================================

-- ===== up =====
CREATE TABLE IF NOT EXISTS `team_line_eval_rank` (
  `id`          VARCHAR(32) NOT NULL                COMMENT '排名ID（雪花）',
  `stat_year`   INT         NOT NULL                COMMENT '统计年度（自然年）',
  `period_type` VARCHAR(16) NOT NULL                COMMENT '周期粒度：YEAR / QUARTER / MONTH',
  `period_no`   INT         NOT NULL DEFAULT 0      COMMENT '期号：年度固定 0，季度 1~4，月度 1~12',
  `person_id`   VARCHAR(32) NOT NULL                COMMENT '参评成员人员ID',
  `rank_no`     INT         NOT NULL                COMMENT '名次（1~参评人数，允许并列）',
  `created_at`  DATETIME    NOT NULL                COMMENT '创建时间',
  `updated_at`  DATETIME    NOT NULL                COMMENT '更新时间',
  `updated_by`  VARCHAR(32)     NULL                COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_period_person` (`stat_year`, `period_type`, `period_no`, `person_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='主观评价成员排名（按周期，辅助排序用）（M-08）';

-- ===== down =====
-- DROP TABLE IF EXISTS `team_line_eval_rank`;
