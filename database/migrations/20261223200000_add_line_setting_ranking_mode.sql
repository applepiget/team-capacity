-- 20261223200000_add_line_setting_ranking_mode.sql
-- 条线年度规则增加综合排名计算方式：
--   RANK  = 加权名次（现状，综合指数越小越靠前）
--   POINT = 加权分数（名次折算为 n、n-1、…、1 分后加权，综合得分越大越靠前）
-- 历史数据默认 RANK，保持现有排序口径不变。

-- ===== up =====
ALTER TABLE `team_line_setting`
  ADD COLUMN `ranking_mode` VARCHAR(16) NOT NULL DEFAULT 'RANK' COMMENT '综合排名计算方式：RANK加权名次 / POINT加权分数' AFTER `tie_breakers`;

-- ===== down =====
-- ALTER TABLE `team_line_setting` DROP COLUMN `ranking_mode`;
