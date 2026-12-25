-- =====================================================================
-- M-01 人员档案：建立 team_person
-- 关联设计：docs/design/M-01-人员档案-设计方案.md §3.3
-- 规范：无外键 / 无视图 / 无触发器 / 无库端函数 / 主键应用层雪花 / DATETIME
-- =====================================================================

-- ===== up =====
CREATE TABLE `team_person` (
  `id`            VARCHAR(32)  NOT NULL                COMMENT '人员ID（雪花算法，应用层生成）',
  `person_name`   VARCHAR(50)  NOT NULL                COMMENT '姓名，全局唯一（含离场）',
  `person_type`   TINYINT      NOT NULL                COMMENT '类型：1自有 2外援',
  `status`        TINYINT      NOT NULL DEFAULT 1      COMMENT '状态：1在岗 2离场',
  `capacity_flag` TINYINT      NOT NULL DEFAULT 1      COMMENT '是否计入产能：1是 0否',
  `remark`        VARCHAR(200)     NULL                COMMENT '备注',
  `created_at`    DATETIME     NOT NULL                COMMENT '创建时间',
  `updated_at`    DATETIME     NOT NULL                COMMENT '更新时间',
  `created_by`    VARCHAR(32)      NULL                COMMENT '创建人',
  `updated_by`    VARCHAR(32)      NULL                COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_person_name` (`person_name`),
  KEY `idx_status_type` (`status`, `person_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='人员档案';

-- ===== down（回滚，需人工确认后执行）=====
-- DROP TABLE IF EXISTS `team_person`;
-- 回滚影响：本表被 M-02/M-03/M-06 读取，drop 后这些模块不可用；有任务数据时禁止回滚（先备份）。
