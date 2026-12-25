-- =====================================================================
-- M-08 迭代：团队负责人可就任意条线对成员加减分
-- 背景：新口径下系统管理员与团队负责人均可就任意有效条线加分/减分，
--       而 /scoreRecordCreate、/scoreRecordRevoke 受 line:score 权限点保护，
--       原权限种子只给 team_leader 分配了 line:record:view 与 line:evaluate。
-- 约束：INSERT IGNORE 幂等，可安全重跑；manager 隐式全权不写关联表。
-- =====================================================================

-- ===== up =====
INSERT IGNORE INTO `team_role_permission` (`id`, `role_id`, `perm_code`, `created_at`, `created_by`)
VALUES ('rp_team_leader_line_score', 'role_team_leader', 'line:score', NOW(), 'migrate_line_score');

-- ===== down =====
-- DELETE FROM `team_role_permission` WHERE `id` = 'rp_team_leader_line_score';
