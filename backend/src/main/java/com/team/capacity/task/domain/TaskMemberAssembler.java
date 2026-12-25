package com.team.capacity.task.domain;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.enums.PersonStatusEnum;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.task.dto.TaskMemberDTO;
import com.team.capacity.task.entity.TaskMemberEntity;
import com.team.capacity.task.enums.TaskPriorityEnum;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 参与人装配：校验、差量比对、冗余列计算三件事的唯一实现处。
 *
 * <p>为什么「负责人唯一」只能在这里判：MySQL 不支持部分索引，
 * 把 (task_id, is_owner) 建唯一键会连带约束「每任务只能有一个非负责人」，是错的。
 * 所以靠三层兜底——uk_task_person 防重复参与人、本类校验 is_owner 恰好一个、
 * team_task.owner_person_id 冗余列做对外核对。</p>
 */
public final class TaskMemberAssembler {

    /** 负责人标记 */
    private static final Integer OWNER = 1;

    /** 普通参与人标记 */
    private static final Integer NOT_OWNER = 0;

    /** 开发任务最大长度 */
    private static final int DEV_TASK_MAX_LENGTH = 500;

    private TaskMemberAssembler() {
    }

    /**
     * 规范化入参：personId 去空白，isOwner 缺省按 0（新增参与人默认不是负责人）。
     *
     * @param members 原始入参
     * @return 新列表，不修改入参
     */
    public static List<TaskMemberDTO> normalize(List<TaskMemberDTO> members) {
        List<TaskMemberDTO> normalized = new ArrayList<>();
        if (members == null) {
            return normalized;
        }
        for (TaskMemberDTO member : members) {
            if (member == null) {
                continue;
            }
            TaskMemberDTO item = new TaskMemberDTO();
            item.setPersonId(member.getPersonId() == null ? null : member.getPersonId().trim());
            item.setIsOwner(OWNER.equals(member.getIsOwner()) ? OWNER : NOT_OWNER);
            String devTask = member.getDevTask() == null ? "" : member.getDevTask().trim();
            if (devTask.length() > DEV_TASK_MAX_LENGTH) {
                throw new BizException(ErrorCode.MEMBER_INVALID, "开发任务不能超过" + DEV_TASK_MAX_LENGTH + "字");
            }
            item.setDevTask(devTask);
            normalized.add(item);
        }
        return normalized;
    }

    /**
     * 校验参与人集合。
     *
     * <p>离场 / 请假人员的口径：新增的参与人必须是在岗；已有参与关系允许保留（历史任务不强行改造）。
     * 所以离场校验要拿 existingPersonIds 做区分，不能一刀切。</p>
     *
     * @param normalized        已规范化的参与人
     * @param existingPersonIds 该任务当前已有的人员 ID 集合；新建时传空集
     * @param personMap         personId → 人员精简信息，由 M-01 提供
     * @throws BizException 参与人为空、重复、负责人不是恰好一个、人员不存在或已离场，均抛 2002
     */
    public static void check(List<TaskMemberDTO> normalized, Set<String> existingPersonIds,
                             Map<String, PersonBriefVO> personMap) {
        if (normalized.isEmpty()) {
            throw new BizException(ErrorCode.MEMBER_INVALID, "参与人不能为空");
        }

        Set<String> seen = new HashSet<>();
        int ownerCount = 0;
        for (TaskMemberDTO member : normalized) {
            String personId = member.getPersonId();
            if (personId == null || personId.isEmpty()) {
                throw new BizException(ErrorCode.MEMBER_INVALID, "参与人不能为空");
            }
            if (!seen.add(personId)) {
                throw new BizException(ErrorCode.MEMBER_INVALID, "参与人重复：" + personId);
            }
            if (OWNER.equals(member.getIsOwner())) {
                ownerCount++;
            }

            PersonBriefVO person = personMap.get(personId);
            if (person == null) {
                throw new BizException(ErrorCode.MEMBER_INVALID, "参与人不存在：" + personId);
            }
            boolean isNewMember = !existingPersonIds.contains(personId);
            if (isNewMember && !PersonStatusEnum.ON_DUTY.getCode().equals(person.getStatus())) {
                String label = PersonStatusEnum.LEAVE.getCode().equals(person.getStatus()) ? "请假人员" : "已离场人员";
                throw new BizException(ErrorCode.MEMBER_INVALID, label + "不能新增为参与人：" + person.getPersonName());
            }
        }

        if (ownerCount != 1) {
            throw new BizException(ErrorCode.MEMBER_INVALID, "必须且只能有一个负责人");
        }
    }

    /**
     * 取负责人人员 ID。
     *
     * @param normalized 已校验的参与人
     * @return 负责人 ID
     */
    public static String ownerPersonId(List<TaskMemberDTO> normalized) {
        for (TaskMemberDTO member : normalized) {
            if (OWNER.equals(member.getIsOwner())) {
                return member.getPersonId();
            }
        }
        throw new BizException(ErrorCode.MEMBER_INVALID, "必须且只能有一个负责人");
    }

    /**
     * 差量比对：只动真正变化的行，不动交集里没变化的行。
     *
     * <p>不做「先全删再全插」：关系行 ID 每次都变会让审计与排查失去连续性，
     * 也放大了并发删除窗口。</p>
     *
     * @param existing 数据库现有关系行
     * @param incoming 已校验的全量参与人
     * @return 差量结果
     */
    public static MemberDiff diff(List<TaskMemberEntity> existing, List<TaskMemberDTO> incoming) {
        Map<String, TaskMemberEntity> existingByPerson = new HashMap<>(existing.size());
        for (TaskMemberEntity row : existing) {
            existingByPerson.put(row.getPersonId(), row);
        }
        Set<String> incomingIds = new HashSet<>(incoming.size());
        for (TaskMemberDTO member : incoming) {
            incomingIds.add(member.getPersonId());
        }

        List<String> deleteIds = new ArrayList<>();
        for (TaskMemberEntity row : existing) {
            if (!incomingIds.contains(row.getPersonId())) {
                deleteIds.add(row.getId());
            }
        }

        List<TaskMemberDTO> insertMembers = new ArrayList<>();
        List<TaskMemberEntity> updates = new ArrayList<>();
        for (TaskMemberDTO member : incoming) {
            TaskMemberEntity old = existingByPerson.get(member.getPersonId());
            if (old == null) {
                insertMembers.add(member);
                continue;
            }
            // 交集里 is_owner 与 dev_task 可能变化，更新而不是删了重插，保持关系行 ID 稳定
            boolean ownerChanged = !old.getIsOwner().equals(member.getIsOwner());
            String oldDevTask = old.getDevTask() == null ? "" : old.getDevTask();
            boolean devTaskChanged = !oldDevTask.equals(member.getDevTask());
            if (ownerChanged || devTaskChanged) {
                TaskMemberEntity update = new TaskMemberEntity();
                update.setId(old.getId());
                update.setIsOwner(member.getIsOwner());
                update.setDevTask(member.getDevTask());
                updates.add(update);
            }
        }
        return new MemberDiff(insertMembers, deleteIds, updates);
    }

    /**
     * 参与人差量结果。
     */
    public static final class MemberDiff {

        private final List<TaskMemberDTO> insertMembers;

        private final List<String> deleteRowIds;

        private final List<TaskMemberEntity> updates;

        MemberDiff(List<TaskMemberDTO> insertMembers, List<String> deleteRowIds,
                   List<TaskMemberEntity> updates) {
            this.insertMembers = insertMembers;
            this.deleteRowIds = deleteRowIds;
            this.updates = updates;
        }

        public List<TaskMemberDTO> getInsertMembers() {
            return insertMembers;
        }

        public List<String> getDeleteRowIds() {
            return deleteRowIds;
        }

        public List<TaskMemberEntity> getUpdates() {
            return updates;
        }

        /**
         * 是否没有任何变化，用于跳过无意义的写库。
         *
         * @return true 表示参与人未变
         */
        public boolean isEmpty() {
            return insertMembers.isEmpty() && deleteRowIds.isEmpty() && updates.isEmpty();
        }
    }

    /**
     * 优先级规范化：缺省按「中」处理。
     *
     * @param priority 入参优先级
     * @return 合法优先级码
     */
    public static Integer normalizePriority(Integer priority) {
        if (priority == null) {
            return TaskPriorityEnum.MEDIUM.getCode();
        }
        return TaskPriorityEnum.fromValue(priority).getCode();
    }
}
