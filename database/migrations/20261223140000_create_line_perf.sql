-- =====================================================================
-- M-08 迭代：每条线配置绩效指标与积分规则（按年度；仅作展示与人工加减分参考）
-- 背景：条线排名页需向全体成员展示所选条线对应的绩效指标与积分规则；
--       配置按自然年独立保存，历史年度只读，当前年度由系统管理员维护。
-- 约束：CREATE TABLE IF NOT EXISTS 幂等，可安全重跑；不自动计分，不新增权限点
--       （查看随 /line/overview 登录可见，维护复用 line:manage）。
-- =====================================================================

-- ===== up =====
CREATE TABLE IF NOT EXISTS `team_line_indicator` (
  `id`             VARCHAR(32)  NOT NULL                COMMENT '绩效指标ID（雪花）',
  `line_id`        VARCHAR(32)  NOT NULL                COMMENT '条线（评价维度）ID',
  `stat_year`      INT          NOT NULL                COMMENT '统计年度（自然年）',
  `indicator_name` VARCHAR(50)  NOT NULL                COMMENT '绩效指标名称',
  `target_text`    VARCHAR(100)     NULL                COMMENT '目标值 / 衡量标准（展示文本）',
  `description`    VARCHAR(200)     NULL                COMMENT '考核口径说明',
  `sort_no`        INT          NOT NULL DEFAULT 0      COMMENT '排序号（按录入顺序 10、20…）',
  `created_at`     DATETIME     NOT NULL                COMMENT '创建时间',
  `updated_at`     DATETIME     NOT NULL                COMMENT '更新时间',
  `created_by`     VARCHAR(32)      NULL                COMMENT '创建人',
  `updated_by`     VARCHAR(32)      NULL                COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_line_year` (`line_id`, `stat_year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='条线绩效指标（按年度，展示用）（M-08）';

CREATE TABLE IF NOT EXISTS `team_line_score_rule` (
  `id`          VARCHAR(32)  NOT NULL                COMMENT '积分规则ID（雪花）',
  `line_id`     VARCHAR(32)  NOT NULL                COMMENT '条线（评价维度）ID',
  `stat_year`   INT          NOT NULL                COMMENT '统计年度（自然年）',
  `rule_name`   VARCHAR(50)  NOT NULL                COMMENT '积分规则名称',
  `rule_desc`   VARCHAR(200) NOT NULL                COMMENT '积分规则说明（分值 / 触发条件）',
  `sort_no`     INT          NOT NULL DEFAULT 0      COMMENT '排序号（按录入顺序 10、20…）',
  `created_at`  DATETIME     NOT NULL                COMMENT '创建时间',
  `updated_at`  DATETIME     NOT NULL                COMMENT '更新时间',
  `created_by`  VARCHAR(32)      NULL                COMMENT '创建人',
  `updated_by`  VARCHAR(32)      NULL                COMMENT '更新人',
  PRIMARY KEY (`id`),
  KEY `idx_line_year` (`line_id`, `stat_year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='条线积分规则（按年度，展示用）（M-08）';

-- ===== down =====
-- DROP TABLE IF EXISTS `team_line_score_rule`;
-- DROP TABLE IF EXISTS `team_line_indicator`;
