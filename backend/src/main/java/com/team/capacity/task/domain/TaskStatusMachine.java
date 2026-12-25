package com.team.capacity.task.domain;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.task.enums.TaskEventEnum;
import com.team.capacity.task.enums.TaskStatusEnum;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * 任务状态机：8 状态 × 9 事件 = 72 组合，仅 17 条合法迁移，其余一律 2001。
 *
 * <p>用静态表而不是 if/switch，原因有三：
 * 一是 17 条迁移写成 switch 会嵌套到不可读；
 * 二是静态表能被单测直接遍历 72 个组合做全覆盖断言，switch 做不到；
 * 三是新增一条迁移只是加一行数据，不碰判定逻辑。</p>
 *
 * <p>本类是状态迁移的唯一实现处，任何调用方都不得自行判断状态是否允许流转。</p>
 */
public final class TaskStatusMachine {

    /** 目标状态取「暂停前状态」的哨兵值，只有 RESUME 会用到 */
    public static final int TARGET_PREV_STATUS = -1;

    private static final Map<String, Transition> TABLE;

    static {
        Map<String, Transition> table = new HashMap<>(32);

        // 主链正向推进：逐级，不可跳级
        put(table, TaskStatusEnum.PENDING, TaskEventEnum.START, TaskStatusEnum.DEVELOPING, true);
        put(table, TaskStatusEnum.DEVELOPING, TaskEventEnum.SUBMIT_TEST, TaskStatusEnum.TESTING, true);
        put(table, TaskStatusEnum.TESTING, TaskEventEnum.DELIVER_RELEASE, TaskStatusEnum.DELIVERED, true);

        // 投产与关闭只对系统管理员开放
        put(table, TaskStatusEnum.DELIVERED, TaskEventEnum.GO_LIVE, TaskStatusEnum.LIVE, false);
        put(table, TaskStatusEnum.LIVE, TaskEventEnum.CLOSE, TaskStatusEnum.CLOSED, false);

        // 暂停：仅前四态可暂停，已投产不允许暂停
        put(table, TaskStatusEnum.PENDING, TaskEventEnum.PAUSE, TaskStatusEnum.PAUSED, true);
        put(table, TaskStatusEnum.DEVELOPING, TaskEventEnum.PAUSE, TaskStatusEnum.PAUSED, true);
        put(table, TaskStatusEnum.TESTING, TaskEventEnum.PAUSE, TaskStatusEnum.PAUSED, true);
        put(table, TaskStatusEnum.DELIVERED, TaskEventEnum.PAUSE, TaskStatusEnum.PAUSED, true);

        // 恢复：回到暂停前状态，目标在运行期由 prev_status 决定
        put(table, TaskStatusEnum.PAUSED, TaskEventEnum.RESUME, null, true);

        // 取消：前四态与暂停态均可取消，终态不可取消
        put(table, TaskStatusEnum.PENDING, TaskEventEnum.CANCEL, TaskStatusEnum.CANCELLED, false);
        put(table, TaskStatusEnum.DEVELOPING, TaskEventEnum.CANCEL, TaskStatusEnum.CANCELLED, false);
        put(table, TaskStatusEnum.TESTING, TaskEventEnum.CANCEL, TaskStatusEnum.CANCELLED, false);
        put(table, TaskStatusEnum.DELIVERED, TaskEventEnum.CANCEL, TaskStatusEnum.CANCELLED, false);
        put(table, TaskStatusEnum.PAUSED, TaskEventEnum.CANCEL, TaskStatusEnum.CANCELLED, false);

        // 回退：只开两条相邻回退，更远的回退会让已投产任务重新计入已排期
        put(table, TaskStatusEnum.TESTING, TaskEventEnum.ROLLBACK, TaskStatusEnum.DEVELOPING, false);
        put(table, TaskStatusEnum.DELIVERED, TaskEventEnum.ROLLBACK, TaskStatusEnum.TESTING, false);

        TABLE = Collections.unmodifiableMap(table);
    }

    private TaskStatusMachine() {
    }

    private static void put(Map<String, Transition> table, TaskStatusEnum from, TaskEventEnum event,
                            TaskStatusEnum to, boolean ownerAllowed) {
        Transition transition = new Transition(from, event, to, ownerAllowed);
        table.put(key(from.getCode(), event), transition);
    }

    private static String key(int currentStatus, TaskEventEnum event) {
        return currentStatus + ":" + event.name();
    }

    /**
     * 判定并返回一次迁移。
     *
     * @param currentStatus 当前状态码
     * @param event         流转事件
     * @param fullScope     操作人数据范围是否为全部（ALL）
     * @param isOwner       操作人是否为该任务参与人
     * @return 命中的迁移，非 null
     * @throws BizException 迁移非法抛 2001，无权操作抛 1003
     */
    public static Transition decide(int currentStatus, TaskEventEnum event, boolean fullScope, boolean isOwner) {
        Transition transition = TABLE.get(key(currentStatus, event));
        if (transition == null || transition.isTerminalFrom()) {
            throw new BizException(ErrorCode.STATUS_INVALID,
                    "当前状态不支持该操作：" + TaskStatusEnum.fromValue(currentStatus).getDesc()
                            + " 不能执行 " + event.getDesc());
        }
        if (!transition.allows(fullScope, isOwner)) {
            throw new BizException(ErrorCode.NO_PERMISSION, transition.ownerAllowed()
                    ? "只能操作自己名下的任务"
                    : "当前角色无权执行该操作");
        }
        return transition;
    }

    /**
     * 该「状态 × 事件」组合是否合法（不看角色）。
     *
     * @param currentStatus 当前状态码
     * @param event         流转事件
     * @return true 合法
     */
    public static boolean isLegal(int currentStatus, TaskEventEnum event) {
        return TABLE.containsKey(key(currentStatus, event));
    }

    /**
     * 全部合法迁移，供单测与文档核对。
     *
     * @return 不可变集合
     */
    public static Collection<Transition> allTransitions() {
        return TABLE.values();
    }

    /**
     * 一次迁移的定义。
     */
    public static final class Transition {

        private final TaskStatusEnum from;

        private final TaskEventEnum event;

        /** 目标状态，null 表示取 prev_status（仅 RESUME） */
        private final TaskStatusEnum to;

        /** 是否对参与人本人开放；false 表示仅系统管理员 */
        private final boolean ownerAllowed;

        Transition(TaskStatusEnum from, TaskEventEnum event, TaskStatusEnum to, boolean ownerAllowed) {
            this.from = from;
            this.event = event;
            this.to = to;
            this.ownerAllowed = ownerAllowed;
        }

        public TaskStatusEnum getFrom() {
            return from;
        }

        public TaskEventEnum getEvent() {
            return event;
        }

        public boolean ownerAllowed() {
            return ownerAllowed;
        }

        /**
         * 迁移目标是「回到暂停前状态」。
         *
         * @return true 表示目标需运行期取 prev_status
         */
        public boolean isBackToPrevStatus() {
            return to == null;
        }

        /**
         * 是否需要写入 prev_status。只有 PAUSE 写，且写的是暂停前的状态。
         *
         * @return true 表示要写 prev_status
         */
        public boolean isWritePrevStatus() {
            return event == TaskEventEnum.PAUSE;
        }

        /**
         * 是否需要清空 prev_status。只有 RESUME 清。
         *
         * @return true 表示要清空 prev_status
         */
        public boolean isClearPrevStatus() {
            return event == TaskEventEnum.RESUME;
        }

        /**
         * 计算目标状态。
         *
         * @param prevStatus 当前 prev_status 值，非 RESUME 时可传 null
         * @return 目标状态
         * @throws BizException RESUME 但 prev_status 缺失时抛 2001
         */
        public TaskStatusEnum targetStatus(Integer prevStatus) {
            if (!isBackToPrevStatus()) {
                return to;
            }
            if (prevStatus == null) {
                throw new BizException(ErrorCode.STATUS_INVALID, "暂停前状态缺失，无法恢复");
            }
            return TaskStatusEnum.fromValue(prevStatus);
        }

        /**
         * 是否可执行该迁移。数据范围 ALL 恒可；OWN 需为该任务参与人本人且该迁移对本人开放。
         *
         * @param fullScope 数据范围是否为全部（ALL）
         * @param isOwner   是否参与人本人
         * @return true 允许
         */
        public boolean allows(boolean fullScope, boolean isOwner) {
            if (fullScope) {
                return true;
            }
            return ownerAllowed && isOwner;
        }

        /**
         * 起点是否为终态。终态在静态表里本就没有出边，此判断用于防御性校验。
         *
         * @return true 表示起点已封闭
         */
        public boolean isTerminalFrom() {
            return from.isTerminal();
        }
    }
}
