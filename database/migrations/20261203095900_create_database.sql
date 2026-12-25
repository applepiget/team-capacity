-- =====================================================================
-- 本地/首次部署前置：创建 team_capacity 库
-- 必须在 20261203100000_create_team_person.sql 之前执行。
-- 说明：本文件不含任何业务对象，仅解决「迁移脚本里没有 CREATE DATABASE」的缺口；
--       生产环境若由 DBA 统一建库，可跳过本文件，但库名与字符集必须保持一致。
-- =====================================================================

-- ===== up =====
CREATE DATABASE IF NOT EXISTS `team_capacity`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_bin;

-- ===== down（回滚，需人工确认后执行；会连同库内所有表一起丢失）=====
-- DROP DATABASE IF EXISTS `team_capacity`;
