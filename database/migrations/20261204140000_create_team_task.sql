-- =====================================================================
-- M-02 任务与参与人：建表
-- 关联设计：docs/design/M-02-任务与参与人-设计方案.md §3.2
-- 约束：无外键、无 TIMESTAMP、无 enum/bit、主键雪花串、utf8mb4_bin、InnoDB
-- =====================================================================

-- ===== up =====
CREATE TABLE `team_task` (
  `id`              VARCHAR(32)   NOT NULL                COMMENT '任务ID（雪花，应用层生成）',
  `task_name`       VARCHAR(100)  NOT NULL                COMMENT '任务名称，全局唯一（含终态）',
  `description`     VARCHAR(1000)     NULL                COMMENT '任务描述',
  `workload`        DECIMAL(8,1)  NOT NULL                COMMENT '计划工作量（人天），0.5 步进',
  `plan_start_date` DATE          NOT NULL                COMMENT '计划开始日期',
  `plan_end_date`   DATE          NOT NULL                COMMENT '计划结束日期',
  `ft_date`         DATE          NOT NULL                COMMENT '功能测试版本交付日期',
  `release_date`    DATE          NOT NULL                COMMENT '正式版本交付日期',
  `prod_date`       DATE          NOT NULL                COMMENT '投产日期',
  `status`          TINYINT       NOT NULL DEFAULT 10     COMMENT '状态：10待开始 20开发中 30功能测试中 40已交付正式版 50已投产 60已关闭 70已暂停 80已取消',
  `prev_status`     TINYINT          NULL                 COMMENT '暂停前状态，仅 status=70 时有值',
  `priority`        TINYINT       NOT NULL DEFAULT 2      COMMENT '优先级：1高 2中 3低',
  `owner_person_id` VARCHAR(32)   NOT NULL                COMMENT '负责人ID（冗余，与关系表 is_owner=1 同事务同步）',
  `member_count`    SMALLINT      NOT NULL DEFAULT 0      COMMENT '参与人数（冗余，供均分与列表展示）',
  `version`         INT           NOT NULL DEFAULT 1      COMMENT '乐观锁版本号',
  `created_at`      DATETIME      NOT NULL                COMMENT '创建时间',
  `updated_at`      DATETIME      NOT NULL                COMMENT '更新时间',
  `created_by`      VARCHAR(32)      NULL                 COMMENT '创建人',
  `updated_by`      VARCHAR(32)      NULL                 COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_name` (`task_name`),
  KEY `idx_status_plan` (`status`, `plan_start_date`),
  KEY `idx_owner` (`owner_person_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='任务主数据';

CREATE TABLE `team_task_member` (
  `id`         VARCHAR(32) NOT NULL                COMMENT '关系ID（雪花，应用层生成）',
  `task_id`    VARCHAR(32) NOT NULL                COMMENT '任务ID',
  `person_id`  VARCHAR(32) NOT NULL                COMMENT '人员ID',
  `is_owner`   TINYINT     NOT NULL DEFAULT 0      COMMENT '是否负责人：1是 0否（同一任务唯一，由应用层保证）',
  `created_at` DATETIME    NOT NULL                COMMENT '创建时间',
  `created_by` VARCHAR(32)     NULL                COMMENT '创建人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_person` (`task_id`, `person_id`),
  KEY `idx_person_task` (`person_id`, `task_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='任务-参与人关系';

-- ===== down =====
-- 先子后主，避免中途失败留下孤儿关系行
-- DROP TABLE IF EXISTS `team_task_member`;
-- DROP TABLE IF EXISTS `team_task`;
