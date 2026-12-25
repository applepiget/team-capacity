-- =====================================================================
-- 2026-12-22 M-08 条线管理（评价维度 / 主观评价 / 加减分记录 / 年度规则 / 证明图片）
-- 1) 新增 5 张表：team_line（维度）/ team_line_setting（年度规则）
--    / team_line_evaluation（主观评价）/ team_line_score_record（加减分记录）
--    / team_line_proof_file（证明图片）
-- 2) 预置 7 条评价维度（负责人留空待分配）：技术 / 项目 / 质量 / 安全生产 / 安全 / 综合 / 创新研发
-- 3) 角色权限种子：team_leader + line:record:view、line:evaluate；
--    member + line:record:view、line:score（manager 隐式全权不写关联表；viewer 不授予）
-- 4) 人员状态 team_person.status 注释扩展：1 在岗 / 2 离场 / 3 请假（不改列类型）
--
-- 规范：无外键、无 JOIN、无库端函数、utf8mb4_bin、InnoDB、主键应用层雪花 VARCHAR(32)；
--       分数一律 DECIMAL 定点；CREATE/INSERT IGNORE 可安全重跑。
-- =====================================================================

-- ===== up =====

-- 1) 评价维度（条线）
CREATE TABLE IF NOT EXISTS `team_line` (
  `id`               VARCHAR(32)  NOT NULL                COMMENT '维度ID（雪花/预置固定串）',
  `line_name`        VARCHAR(30)  NOT NULL                COMMENT '维度名称（1~30 字符）',
  `active_name`      VARCHAR(30)      NULL                COMMENT '未删除时的名称（唯一约束防重名）；删除后置 NULL 释放名称',
  `leader_person_id` VARCHAR(32)      NULL                COMMENT '负责人人员ID（可空=待分配）',
  `description`      VARCHAR(200)     NULL                COMMENT '维度说明',
  `is_deleted`       TINYINT      NOT NULL DEFAULT 0      COMMENT '是否逻辑删除：1 是 / 0 否',
  `deleted_at`       DATETIME         NULL                COMMENT '删除时间（决定删除年度：删除当年及以后年度不参与统计）',
  `sort_no`          INT          NOT NULL DEFAULT 0      COMMENT '排序号（初始化顺序 10~70，新建追加末尾）',
  `created_at`       DATETIME     NOT NULL                COMMENT '创建时间',
  `updated_at`       DATETIME     NOT NULL                COMMENT '更新时间',
  `created_by`       VARCHAR(32)      NULL                COMMENT '创建人',
  `updated_by`       VARCHAR(32)      NULL                COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_active_name` (`active_name`),
  KEY `idx_deleted_created` (`is_deleted`, `created_at`),
  KEY `idx_leader` (`leader_person_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='条线（评价维度）（M-08）';

-- 2) 年度评分配置（每年度 1 行；首次当前年度读取/保存时按上一年度或默认值初始化）
CREATE TABLE IF NOT EXISTS `team_line_setting` (
  `id`                   VARCHAR(32)  NOT NULL                COMMENT '主键（雪花）',
  `stat_year`            INT          NOT NULL                COMMENT '统计年度（自然年）',
  `subjective_weight`    INT          NOT NULL DEFAULT 50     COMMENT '主观评价权重（0~100 整数）',
  `objective_weight`     INT          NOT NULL DEFAULT 50     COMMENT '客观加减分权重（0~100 整数）',
  `objective_base_score` DECIMAL(5,2) NOT NULL DEFAULT 0.00   COMMENT '客观基础分（0.00~100.00）',
  `tie_mode`             VARCHAR(16)  NOT NULL DEFAULT 'COMPETITION' COMMENT '并列名次方式：COMPETITION 占位 / DENSE 不占位',
  `tie_breakers`         VARCHAR(100) NOT NULL DEFAULT 'RECENT_RECORD_TIME' COMMENT '同分辅助排序项（逗号分隔、有序、0~2 项）',
  `created_at`           DATETIME     NOT NULL                COMMENT '创建时间',
  `updated_at`           DATETIME     NOT NULL                COMMENT '更新时间',
  `updated_by`           VARCHAR(32)      NULL                COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_stat_year` (`stat_year`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='条线年度评分配置（M-08）';

-- 3) 主观评价记录（团队负责人提交；只增不改不删）
CREATE TABLE IF NOT EXISTS `team_line_evaluation` (
  `id`                  VARCHAR(32)  NOT NULL                COMMENT '评价ID（雪花）',
  `stat_year`           INT          NOT NULL                COMMENT '统计年度（服务端生成）',
  `evaluator_person_id` VARCHAR(32)  NOT NULL                COMMENT '评分人人员ID（团队负责人）',
  `evaluatee_person_id` VARCHAR(32)  NOT NULL                COMMENT '被评人人员ID（参评成员）',
  `score`               DECIMAL(5,2) NOT NULL                COMMENT '主观评分（0.00~100.00）',
  `remark`              VARCHAR(200)     NULL                COMMENT '备注',
  `evaluated_at`        DATETIME     NOT NULL                COMMENT '评价时间（服务端）',
  `request_id`          VARCHAR(64)      NULL                COMMENT '幂等请求号（唯一）',
  `created_at`          DATETIME     NOT NULL                COMMENT '写入时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_request_id` (`request_id`),
  KEY `idx_year_evaluatee` (`stat_year`, `evaluatee_person_id`, `evaluated_at`),
  KEY `idx_year_evaluator` (`stat_year`, `evaluator_person_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='条线主观评价记录（M-08）';

-- 4) 加减分记录（只增；仅当前年度有效记录可逻辑撤销）
CREATE TABLE IF NOT EXISTS `team_line_score_record` (
  `id`                VARCHAR(32)  NOT NULL                COMMENT '记录ID（雪花）',
  `stat_year`         INT          NOT NULL                COMMENT '统计年度（服务端生成）',
  `line_id`           VARCHAR(32)  NOT NULL                COMMENT '维度ID',
  `member_person_id`  VARCHAR(32)  NOT NULL                COMMENT '被加减分成员人员ID',
  `direction`         TINYINT      NOT NULL                COMMENT '方向：1 加分 / 2 减分',
  `amount`            DECIMAL(5,2) NOT NULL                COMMENT '分值幅度（0.01~20.00）',
  `signed_score`      DECIMAL(5,2) NOT NULL                COMMENT '带符号分值（加分正、减分负）',
  `reason`            VARCHAR(200) NOT NULL                COMMENT '原因（2~200 字）',
  `proof_text`        VARCHAR(500)     NULL                COMMENT '文字证明（选填，≤500 字）',
  `self_add`          TINYINT      NOT NULL DEFAULT 0      COMMENT '是否本人加分：1 是 / 0 否',
  `operator_person_id` VARCHAR(32) NOT NULL                COMMENT '操作人人员ID（条线负责人）',
  `occurred_at`       DATETIME     NOT NULL                COMMENT '发生时间（服务端）',
  `status`            TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1 有效 / 2 已撤销',
  `revoked_by`        VARCHAR(32)      NULL                COMMENT '撤销人人员ID（管理员撤销时可为 NULL）',
  `revoked_at`        DATETIME         NULL                COMMENT '撤销时间',
  `revoked_reason`    VARCHAR(200)     NULL                COMMENT '撤销原因',
  `request_id`        VARCHAR(64)      NULL                COMMENT '幂等请求号（唯一）',
  `created_at`        DATETIME     NOT NULL                COMMENT '写入时间',
  `updated_at`        DATETIME     NOT NULL                COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_request_id` (`request_id`),
  KEY `idx_year_line_member` (`stat_year`, `line_id`, `member_person_id`),
  KEY `idx_year_member` (`stat_year`, `member_person_id`),
  KEY `idx_year_occurred` (`stat_year`, `occurred_at`),
  KEY `idx_year_status` (`stat_year`, `status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='条线加减分记录（M-08）';

-- 5) 证明图片（本人加分等选填图片；上传后提交记录时绑定 record_id）
CREATE TABLE IF NOT EXISTS `team_line_proof_file` (
  `id`                  VARCHAR(32)  NOT NULL                COMMENT '文件ID（雪花）',
  `record_id`           VARCHAR(32)      NULL                COMMENT '绑定的加减分记录ID（提交后回填；未绑定为 NULL）',
  `uploader_person_id`  VARCHAR(32)  NOT NULL                COMMENT '上传人人员ID',
  `file_name`           VARCHAR(200) NOT NULL                COMMENT '原始文件名',
  `content_type`        VARCHAR(64)  NOT NULL                COMMENT 'MIME 类型',
  `file_size`           INT          NOT NULL                COMMENT '文件大小（字节）',
  `storage_path`        VARCHAR(300) NOT NULL                COMMENT '存储相对路径（相对证明根目录）',
  `created_at`          DATETIME     NOT NULL                COMMENT '上传时间',
  PRIMARY KEY (`id`),
  KEY `idx_record` (`record_id`),
  KEY `idx_uploader` (`uploader_person_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='条线证明图片（M-08）';

-- 6) 预置 7 条评价维度（负责人空，待管理员分配；安全生产条线与安全条线为两条独立维度）
INSERT IGNORE INTO `team_line`
  (`id`, `line_name`, `active_name`, `leader_person_id`, `description`, `is_deleted`, `deleted_at`, `sort_no`,
   `created_at`, `updated_at`, `created_by`, `updated_by`)
VALUES
  ('line_tech',        '技术条线',     '技术条线',     NULL, NULL, 0, NULL, 10, '2026-01-01 00:00:00', '2026-01-01 00:00:00', 'migrate_line', 'migrate_line'),
  ('line_project',     '项目条线',     '项目条线',     NULL, NULL, 0, NULL, 20, '2026-01-01 00:00:00', '2026-01-01 00:00:00', 'migrate_line', 'migrate_line'),
  ('line_quality',     '质量条线',     '质量条线',     NULL, NULL, 0, NULL, 30, '2026-01-01 00:00:00', '2026-01-01 00:00:00', 'migrate_line', 'migrate_line'),
  ('line_safety_prod', '安全生产条线', '安全生产条线', NULL, NULL, 0, NULL, 40, '2026-01-01 00:00:00', '2026-01-01 00:00:00', 'migrate_line', 'migrate_line'),
  ('line_safety',      '安全条线',     '安全条线',     NULL, NULL, 0, NULL, 50, '2026-01-01 00:00:00', '2026-01-01 00:00:00', 'migrate_line', 'migrate_line'),
  ('line_general',     '综合条线',     '综合条线',     NULL, NULL, 0, NULL, 60, '2026-01-01 00:00:00', '2026-01-01 00:00:00', 'migrate_line', 'migrate_line'),
  ('line_innovation',  '创新研发条线', '创新研发条线', NULL, NULL, 0, NULL, 70, '2026-01-01 00:00:00', '2026-01-01 00:00:00', 'migrate_line', 'migrate_line');

-- 7) 新增权限点种子（23 个可配置权限点中的条线 4 项；manager 隐式全权不写关系表）
INSERT IGNORE INTO `team_role_permission` (`id`, `role_id`, `perm_code`, `created_at`, `created_by`)
VALUES
  ('rp_team_leader_line_record_view', 'role_team_leader', 'line:record:view', NOW(), 'migrate_line'),
  ('rp_team_leader_line_evaluate',    'role_team_leader', 'line:evaluate',    NOW(), 'migrate_line'),
  ('rp_member_line_record_view',      'role_member',      'line:record:view', NOW(), 'migrate_line'),
  ('rp_member_line_score',            'role_member',      'line:score',       NOW(), 'migrate_line');

-- 8) 人员状态注释扩展：1 在岗 / 2 离场 / 3 请假（不改列类型与既有数据）
ALTER TABLE `team_person`
  MODIFY COLUMN `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1在岗 2离场 3请假';

-- ===== down（回滚，需人工确认后执行）=====
-- 注意：回滚到旧版应用前，必须先把人员表 status=3 的记录改为 1 或 2，否则旧代码无法识别请假状态：
--   UPDATE `team_person` SET `status` = 1 WHERE `status` = 3;
-- 并备份各新表数据（评价与加减分记录是审计数据，rollback 默认保留表，不执行 DROP）。
-- DROP TABLE IF EXISTS `team_line_proof_file`;
-- DROP TABLE IF EXISTS `team_line_score_record`;
-- DROP TABLE IF EXISTS `team_line_evaluation`;
-- DROP TABLE IF EXISTS `team_line_setting`;
-- DROP TABLE IF EXISTS `team_line`;
-- DELETE FROM `team_role_permission` WHERE `perm_code` IN ('line:record:view','line:evaluate','line:score','line:manage');
-- ALTER TABLE `team_person` MODIFY COLUMN `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1在岗 2离场';
