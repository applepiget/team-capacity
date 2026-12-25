-- =====================================================================
-- M-04 配置与日历：全局配置单行表
-- 关联设计：docs/design/M-04-配置与日历-设计方案.md §3.2 / §3.3
-- 约束：无外键、无 TIMESTAMP、无 enum/bit、无函数运算、utf8mb4_bin、InnoDB
-- 单行语义：主键固定为 1，主键本身即「全局只有一行」的约束，
--          不另加「only_one_row TINYINT DEFAULT 1 UNIQUE」之类的技巧列。
-- =====================================================================

-- ===== up =====
CREATE TABLE `team_setting` (
  `id`                TINYINT       NOT NULL                COMMENT '主键，固定为1（单行配置）',
  `saturation_factor` DECIMAL(4,2)  NOT NULL DEFAULT 1.20   COMMENT '饱和度系数，0.50~3.00',
  `online_excluded`   TINYINT       NOT NULL DEFAULT 1      COMMENT '已投产是否移出已排期：1移出 0保留',
  `near_days`         TINYINT       NOT NULL DEFAULT 7      COMMENT '里程碑临近天数，1~30',
  `created_at`        DATETIME      NOT NULL                COMMENT '创建时间',
  `updated_at`        DATETIME      NOT NULL                COMMENT '更新时间',
  `created_by`        VARCHAR(32)       NULL                COMMENT '创建人',
  `updated_by`        VARCHAR(32)       NULL                COMMENT '更新人',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin COMMENT='全局配置（单行）';

-- ===== down =====
-- DROP TABLE IF EXISTS `team_setting`;
