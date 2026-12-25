-- =====================================================================
-- M-04 配置与日历：工作日历例外日表
-- 关联设计：docs/design/M-04-配置与日历-设计方案.md §3.2 / §3.3
-- 约束：无外键、无 TIMESTAMP、无 enum/bit、utf8mb4_bin、InnoDB
--
-- 只存「例外日」，不存每天一行的工作日台账：
--   默认规则（周一至周五上班）由 WorkdayResolver 提供，例外表只覆盖与之
--   不同的日期。存全量台账会引入「日历改了台账没刷」的第二真相。
-- day_type 只落 1/2，不存 0：「回到默认」等价于删行，存 0 会让例外表
--   堆满无意义行，且判日要多一次分支。
-- =====================================================================

-- ===== up =====
CREATE TABLE `team_calendar_day` (
  `id`            VARCHAR(32)  NOT NULL                COMMENT '例外日ID（雪花，应用层生成）',
  `calendar_date` DATE         NOT NULL                COMMENT '日期',
  `day_type`      TINYINT      NOT NULL                COMMENT '例外类型：1工作日(调休上班) 2休息日(节假日)',
  `remark`        VARCHAR(100)     NULL                COMMENT '备注，如清明调休',
  `created_at`    DATETIME     NOT NULL                COMMENT '创建时间',
  `updated_at`    DATETIME     NOT NULL                COMMENT '更新时间',
  `created_by`    VARCHAR(32)      NULL                COMMENT '创建人',
  `updated_by`    VARCHAR(32)      NULL                COMMENT '更新人',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_cal_date` (`calendar_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='工作日历例外日';

-- ===== down =====
-- DROP TABLE IF EXISTS `team_calendar_day`;
