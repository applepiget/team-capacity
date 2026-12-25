-- 新增「任务单状态」独立字段：
--   原 29 列模板中的「任务单状态」曾被映射到任务流转状态 status（10 待开始/20 开发中/...），
--   业务上二者不是同一概念：
--     · task_sheet_status = 任务单状态，新建/导入时填写，如「归档」（文本，≤32 字，与 status 无关）
--     · status            = 任务状态，列表/详情展示的流程状态（待开始/开发中/功能测试中/...）
-- 位置放在 planned_batch 之后，与《任务详情.xls》第 9 列顺序对应。

ALTER TABLE `team_task`
  ADD COLUMN `task_sheet_status` VARCHAR(32) COLLATE utf8mb4_bin NULL
      COMMENT '任务单状态（新建/导入时填写，如 归档；与任务状态 status 无关）' AFTER `planned_batch`;

-- ===== down =====
-- ALTER TABLE `team_task` DROP COLUMN `task_sheet_status`;
