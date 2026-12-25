-- 清理外援绑定账号（Q-M05-04：外援不建账号）
-- 依据 .ai/specs/database.md「禁止 JOIN / 连表查询」，全部为单表语句；按明确 ID 清理，重复执行幂等。
-- 执行前请备份 team_user 与 team_user_role；内网库须先执行 Step 1/2 查出本库实际 ID 再替换 Step 3/4 的列表。

-- Step 1 查询外援人员 ID（单表）
SELECT `id`, `person_name` FROM `team_person` WHERE `person_type` = 2 ORDER BY `id`;

-- Step 2 查询外援绑定的账号 ID（单表，填入 Step 1 得到的外援人员 ID）
SELECT `id`, `username`, `person_id` FROM `team_user`
 WHERE `person_id` IN ('1900000000000000005', '1900000000000000006',
                       '1900000000000000009', '1900000000000000010')
 ORDER BY `username`;

-- Step 3 清理账号角色关联（单表，填入 Step 2 得到的账号 ID）
DELETE FROM `team_user_role`
 WHERE `user_id` IN ('2136352964720332800', '2136352965701799937',
                     '2136352966154784769', '2136352967060754433');

-- Step 4 清理账号（单表）
DELETE FROM `team_user`
 WHERE `id` IN ('2136352964720332800', '2136352965701799937',
                '2136352966154784769', '2136352967060754433');
