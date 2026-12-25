package com.team.capacity.person.support;

/**
 * 人员引用校验端口（依赖倒置，ADR-009）。
 *
 * <p>M-01 只声明契约、只在删除前调用一次；**实现由 M-02 提供**，
 * 因为「是否被任务引用」的唯一事实来源是任务成员表，属 M-02 的数据所有权。
 * 这样 M-01 源码中不出现 {@code team_task_member}，避免跨模块直读他人表。</p>
 *
 * <p>约束：</p>
 * <ol>
 *   <li>实现必须是单条 {@code SELECT ... LIMIT 1} 语义，不得全表扫描或 count；</li>
 *   <li>不得抛业务异常，只返回布尔；异常由调用方按 5001 兜底；</li>
 *   <li>不得修改任何数据（只读）。</li>
 * </ol>
 */
public interface PersonReferenceChecker {

    /**
     * 判断该人员是否已被任务引用。
     *
     * @param personId 人员 ID，非空
     * @return true 表示存在至少一条任务成员记录，不可物理删除
     */
    boolean hasTaskReference(String personId);
}
