-- =====================================================================
-- 2026-12-22 M-05 账号密码登录 + 多角色 + 权限配置
-- 新增四张表：team_user（账号）/ team_role（角色）/ team_role_permission（角色权限点）
--            / team_user_role（账号角色关联）
-- 并写入 4 个内置角色及初始权限（manager 全权由代码判定，不写关联表）。
--
-- 规范：无外键、无 JOIN、utf8mb4_bin、InnoDB；纯增量，不改动任何既有表与既有数据；
--       本脚本只应执行一次（内置角色用 INSERT IGNORE 防误重跑）。
-- 说明：一个账号可绑定多个角色；权限点固定为代码枚举（PermissionEnum），
--       team_role_permission 只存 perm_code；数据范围 data_scope：ALL 全部 / OWN 仅本人相关。
-- =====================================================================

-- ===== up =====

-- 1) 登录账号
CREATE TABLE IF NOT EXISTS `team_user` (
  `id`              VARCHAR(32)  NOT NULL                COMMENT '账号ID（雪花，应用层生成）',
  `username`        VARCHAR(32)  NOT NULL                COMMENT '登录账号，统一小写存储，唯一',
  `password_hash`   VARCHAR(100) NOT NULL                COMMENT '密码哈希（BCrypt，含随机盐）',
  `person_id`       VARCHAR(32)      NULL                COMMENT '绑定人员ID（team_person.id）；系统管理员可为空',
  `status`          TINYINT      NOT NULL DEFAULT 1      COMMENT '账号状态：1 启用 / 0 停用',
  `must_change_pwd` TINYINT      NOT NULL DEFAULT 0      COMMENT '是否需强制改密：1 是 / 0 否',
  `token_version`   INT          NOT NULL DEFAULT 0      COMMENT '令牌版本：改密/重置/停用时 +1，旧令牌作废',
  `failed_count`    INT          NOT NULL DEFAULT 0      COMMENT '连续登录失败次数',
  `locked_until`    DATETIME         NULL                COMMENT '锁定截止时间；NULL 表示未锁定',
  `last_login_at`   DATETIME         NULL                COMMENT '最近成功登录时间',
  `pwd_updated_at`  DATETIME         NULL                COMMENT '最近改密/重置时间',
  `remark`          VARCHAR(200)     NULL                COMMENT '备注',
  `created_at`      DATETIME     NOT NULL                COMMENT '创建时间',
  `updated_at`      DATETIME     NOT NULL                COMMENT '更新时间',
  `created_by`      VARCHAR(32)      NULL                COMMENT '创建人（账号ID）',
  `updated_by`      VARCHAR(32)      NULL                COMMENT '更新人（账号ID）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  UNIQUE KEY `uk_person_id` (`person_id`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='登录账号（M-05）';

-- 2) 角色
CREATE TABLE IF NOT EXISTS `team_role` (
  `id`          VARCHAR(32)  NOT NULL                COMMENT '角色ID（内置角色为固定可读串 role_xxx，自定义角色为雪花）',
  `role_code`   VARCHAR(32)  NOT NULL                COMMENT '角色编码（唯一，创建后不可改）',
  `role_name`   VARCHAR(50)  NOT NULL                COMMENT '角色名称',
  `description` VARCHAR(200)     NULL                COMMENT '角色描述',
  `is_system`   TINYINT      NOT NULL DEFAULT 0      COMMENT '是否内置角色：1 是（不可删/停用/改编码）/ 0 自定义',
  `data_scope`  VARCHAR(16)  NOT NULL DEFAULT 'OWN'  COMMENT '数据范围：ALL 全部数据 / OWN 仅本人相关',
  `status`      TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 启用 / 0 停用',
  `sort_no`     INT          NOT NULL DEFAULT 0      COMMENT '排序号',
  `created_at`  DATETIME     NOT NULL                COMMENT '创建时间',
  `updated_at`  DATETIME     NOT NULL                COMMENT '更新时间',
  `created_by`  VARCHAR(32)      NULL                COMMENT '创建人（账号ID）',
  `updated_by`  VARCHAR(32)      NULL                COMMENT '更新人（账号ID）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_code` (`role_code`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='角色（M-05）';

-- 3) 角色权限点
CREATE TABLE IF NOT EXISTS `team_role_permission` (
  `id`         VARCHAR(32) NOT NULL COMMENT '主键（雪花）',
  `role_id`    VARCHAR(32) NOT NULL COMMENT '角色ID',
  `perm_code`  VARCHAR(64) NOT NULL COMMENT '权限点编码（PermissionEnum.permCode）',
  `created_at` DATETIME    NOT NULL COMMENT '创建时间',
  `created_by` VARCHAR(32)     NULL COMMENT '创建人（账号ID）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_perm` (`role_id`, `perm_code`),
  KEY `idx_perm_code` (`perm_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='角色权限点（M-05）';

-- 4) 账号角色关联（多角色）
CREATE TABLE IF NOT EXISTS `team_user_role` (
  `id`         VARCHAR(32) NOT NULL COMMENT '主键（雪花）',
  `user_id`    VARCHAR(32) NOT NULL COMMENT '账号ID',
  `role_id`    VARCHAR(32) NOT NULL COMMENT '角色ID',
  `created_at` DATETIME    NOT NULL COMMENT '创建时间',
  `created_by` VARCHAR(32)     NULL COMMENT '创建人（账号ID）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_user_role` (`user_id`, `role_id`),
  KEY `idx_role_id` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='账号角色关联（M-05，多角色）';

-- 5) 内置角色（固定 id 便于初始化绑定；INSERT IGNORE 保证可安全重跑）
INSERT IGNORE INTO `team_role`
  (`id`, `role_code`, `role_name`, `description`, `is_system`, `data_scope`, `status`, `sort_no`, `created_at`, `updated_at`, `created_by`, `updated_by`)
VALUES
  ('role_manager',     'manager',     '系统管理员', '内置全权角色，拥有全部权限（不可修改权限）',           1, 'ALL', 1, 10, NOW(), NOW(), 'migrate_auth', 'migrate_auth'),
  ('role_team_leader', 'team_leader', '团队负责人', '内置角色，初始拥有全部权限，可在角色权限页调整',       1, 'ALL', 1, 20, NOW(), NOW(), 'migrate_auth', 'migrate_auth'),
  ('role_member',      'member',      '团队成员',   '内置角色，查看全团队，任务操作限本人负责或参与的任务', 1, 'OWN', 1, 30, NOW(), NOW(), 'migrate_auth', 'migrate_auth'),
  ('role_viewer',      'viewer',      '只读用户',   '内置角色，全站只读',                                   1, 'OWN', 1, 40, NOW(), NOW(), 'migrate_auth', 'migrate_auth');

-- 6) 初始权限（manager 不写：运行时按角色码 manager 视为全部权限）
-- 6.1) team_leader：全部 19 个权限点
INSERT IGNORE INTO `team_role_permission` (`id`, `role_id`, `perm_code`, `created_at`, `created_by`)
VALUES
  ('rp_team_leader_task_view',            'role_team_leader', 'task:view',            NOW(), 'migrate_auth'),
  ('rp_team_leader_task_create',          'role_team_leader', 'task:create',          NOW(), 'migrate_auth'),
  ('rp_team_leader_task_update',          'role_team_leader', 'task:update',          NOW(), 'migrate_auth'),
  ('rp_team_leader_task_delete',          'role_team_leader', 'task:delete',          NOW(), 'migrate_auth'),
  ('rp_team_leader_task_status',          'role_team_leader', 'task:status',          NOW(), 'migrate_auth'),
  ('rp_team_leader_task_workload',        'role_team_leader', 'task:workload',        NOW(), 'migrate_auth'),
  ('rp_team_leader_milestone_view',       'role_team_leader', 'milestone:view',       NOW(), 'migrate_auth'),
  ('rp_team_leader_delivery_view',        'role_team_leader', 'delivery:view',        NOW(), 'migrate_auth'),
  ('rp_team_leader_capacity_view',        'role_team_leader', 'capacity:view',        NOW(), 'migrate_auth'),
  ('rp_team_leader_capacity_load_view',   'role_team_leader', 'capacity:load:view',   NOW(), 'migrate_auth'),
  ('rp_team_leader_capacity_trend_view',  'role_team_leader', 'capacity:trend:view',  NOW(), 'migrate_auth'),
  ('rp_team_leader_person_view',          'role_team_leader', 'person:view',          NOW(), 'migrate_auth'),
  ('rp_team_leader_person_manage',        'role_team_leader', 'person:manage',        NOW(), 'migrate_auth'),
  ('rp_team_leader_exchange_import',      'role_team_leader', 'exchange:import',      NOW(), 'migrate_auth'),
  ('rp_team_leader_exchange_export',      'role_team_leader', 'exchange:export',      NOW(), 'migrate_auth'),
  ('rp_team_leader_exchange_backup',      'role_team_leader', 'exchange:backup',      NOW(), 'migrate_auth'),
  ('rp_team_leader_config_manage',        'role_team_leader', 'config:manage',        NOW(), 'migrate_auth'),
  ('rp_team_leader_account_manage',       'role_team_leader', 'account:manage',       NOW(), 'migrate_auth'),
  ('rp_team_leader_role_manage',          'role_team_leader', 'role:manage',          NOW(), 'migrate_auth');

-- 6.2) member：查看任务 + 编辑/状态/工作量（限本人负责或参与）+ 里程碑/交付/产能总览/查看人员
INSERT IGNORE INTO `team_role_permission` (`id`, `role_id`, `perm_code`, `created_at`, `created_by`)
VALUES
  ('rp_member_task_view',     'role_member', 'task:view',      NOW(), 'migrate_auth'),
  ('rp_member_task_update',   'role_member', 'task:update',    NOW(), 'migrate_auth'),
  ('rp_member_task_status',   'role_member', 'task:status',    NOW(), 'migrate_auth'),
  ('rp_member_task_workload', 'role_member', 'task:workload',  NOW(), 'migrate_auth'),
  ('rp_member_milestone_view','role_member', 'milestone:view', NOW(), 'migrate_auth'),
  ('rp_member_delivery_view', 'role_member', 'delivery:view',  NOW(), 'migrate_auth'),
  ('rp_member_capacity_view', 'role_member', 'capacity:view',  NOW(), 'migrate_auth'),
  ('rp_member_person_view',   'role_member', 'person:view',    NOW(), 'migrate_auth');

-- 6.3) viewer：5 个查看类权限点
INSERT IGNORE INTO `team_role_permission` (`id`, `role_id`, `perm_code`, `created_at`, `created_by`)
VALUES
  ('rp_viewer_task_view',      'role_viewer', 'task:view',      NOW(), 'migrate_auth'),
  ('rp_viewer_milestone_view', 'role_viewer', 'milestone:view', NOW(), 'migrate_auth'),
  ('rp_viewer_delivery_view',  'role_viewer', 'delivery:view',  NOW(), 'migrate_auth'),
  ('rp_viewer_capacity_view',  'role_viewer', 'capacity:view',  NOW(), 'migrate_auth'),
  ('rp_viewer_person_view',    'role_viewer', 'person:view',    NOW(), 'migrate_auth');

-- ===== down =====
-- 回滚（会丢失全部账号、角色权限配置，需人工确认后执行）：
-- DROP TABLE IF EXISTS `team_user_role`;
-- DROP TABLE IF EXISTS `team_role_permission`;
-- DROP TABLE IF EXISTS `team_role`;
-- DROP TABLE IF EXISTS `team_user`;
--
-- 说明：本脚本不涉及任何既有表，回滚无需恢复 team_task / team_person 等数据。
