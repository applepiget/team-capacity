package com.team.capacity.task.converter;

import com.team.capacity.person.enums.PersonStatusEnum;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.task.domain.TaskStatusResolver;
import com.team.capacity.task.entity.TaskEntity;
import com.team.capacity.task.entity.TaskItemEntity;
import com.team.capacity.task.entity.TaskMemberEntity;
import com.team.capacity.task.enums.TaskPriorityEnum;
import com.team.capacity.task.enums.TaskStatusEnum;
import com.team.capacity.task.vo.TaskItemVO;
import com.team.capacity.task.vo.TaskMemberVO;
import com.team.capacity.task.vo.TaskSliceVO;
import com.team.capacity.task.vo.TaskStatusVO;
import com.team.capacity.task.vo.TaskVO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 任务实体与视图的转换：枚举文案、日期格式都在此单点生成，前端不重算。
 */
public final class TaskConverter {

    /** 接口日期格式，全项目统一 */
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** 接口时间格式，全项目统一 */
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 人员已被物理删除时的兜底姓名，避免前端出现空白单元格 */
    private static final String UNKNOWN_PERSON = "未知人员";

    /** 开发工作量精度：三个明细字段均为 DECIMAL(8,1)，求和后保持 1 位小数 */
    private static final int DEV_WORKLOAD_SCALE = 1;

    private TaskConverter() {
    }

    /**
     * 开发工作量 = 功能工作量 + 非功能工作量 + 管控工作量。
     *
     * <p>任务列表「工作量」列与 M-03 产能核算统一使用该口径，不再直接取 {@code workload}（总工作量）；
     * 任一明细为 null 时按 0 计，三者全空返回 0.0。</p>
     *
     * @param funcWorkload    功能工作量
     * @param nonFuncWorkload 非功能工作量
     * @param controlWorkload 管控工作量
     * @return 开发工作量（1 位小数）
     */
    public static BigDecimal sumDevWorkload(BigDecimal funcWorkload, BigDecimal nonFuncWorkload,
                                            BigDecimal controlWorkload) {
        BigDecimal sum = zeroIfNull(funcWorkload)
                .add(zeroIfNull(nonFuncWorkload))
                .add(zeroIfNull(controlWorkload));
        return sum.setScale(DEV_WORKLOAD_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    /**
     * 实体转视图，不含参与人。
     *
     * @param entity 任务实体，不能为 null
     * @return 视图对象
     */
    public static TaskVO toVO(TaskEntity entity) {
        TaskVO vo = new TaskVO();
        vo.setTaskId(entity.getId());
        vo.setTaskNo(entity.getTaskNo());
        vo.setTaskName(entity.getTaskName());
        vo.setTaskCategory(entity.getTaskCategory());
        vo.setTaskType(entity.getTaskType());
        vo.setSoftwareCenterReqNo(entity.getSoftwareCenterReqNo());
        vo.setLeadDeptName(entity.getLeadDeptName());
        vo.setLeadProductName(entity.getLeadProductName());
        vo.setPlannedBatch(entity.getPlannedBatch());
        vo.setTaskSheetStatus(entity.getTaskSheetStatus());
        vo.setProductEnName(entity.getProductEnName());
        vo.setVersionDesc(entity.getVersionDesc());
        vo.setImplDeptName(entity.getImplDeptName());
        vo.setImplTeamName(entity.getImplTeamName());
        vo.setDescription(entity.getDescription());
        vo.setWorkload(entity.getWorkload());
        vo.setDevWorkload(sumDevWorkload(entity.getFuncWorkload(), entity.getNonFuncWorkload(),
                entity.getControlWorkload()));
        vo.setPlanStartDate(formatDate(entity.getPlanStartDate()));
        vo.setPlanEndDate(formatDate(entity.getPlanEndDate()));
        vo.setFtDate(formatDate(entity.getFtDate()));
        vo.setReleaseDate(formatDate(entity.getReleaseDate()));
        vo.setProdDate(formatDate(entity.getProdDate()));
        vo.setFuncWorkload(entity.getFuncWorkload());
        vo.setNonFuncWorkload(entity.getNonFuncWorkload());
        vo.setControlWorkload(entity.getControlWorkload());
        // 厂商/分行/功能点/测试工作量为需求项级字段，任务级汇总值仅在详情由各需求项求和后填充
        vo.setStatus(entity.getStatus());
        vo.setStatusDesc(TaskStatusEnum.fromValue(entity.getStatus()).getDesc());
        vo.setStatusHint(TaskStatusResolver.hintOf(TaskStatusResolver.today(), entity.getPlanStartDate(),
                entity.getFtDate(), entity.getReleaseDate(), entity.getProdDate(), entity.getStatus()));
        vo.setPriority(entity.getPriority());
        vo.setPriorityDesc(TaskPriorityEnum.fromValue(entity.getPriority()).getDesc());
        vo.setOwnerPersonId(entity.getOwnerPersonId());
        vo.setMemberCount(entity.getMemberCount());
        vo.setVersion(entity.getVersion());
        vo.setCreatedAt(formatTime(entity.getCreatedAt()));
        vo.setUpdatedAt(formatTime(entity.getUpdatedAt()));
        return vo;
    }

    /**
     * 需求项实体转视图：开发工作量按「功能 + 非功能 + 管控」计算（null 按 0）。
     *
     * @param entity 需求项实体
     * @return 需求项视图
     */
    public static TaskItemVO toItemVO(TaskItemEntity entity) {
        TaskItemVO vo = new TaskItemVO();
        vo.setItemId(entity.getId());
        vo.setItemName(entity.getItemName());
        vo.setSortNo(entity.getSortNo());
        vo.setWorkload(entity.getWorkload());
        vo.setFuncWorkload(entity.getFuncWorkload());
        vo.setNonFuncWorkload(entity.getNonFuncWorkload());
        vo.setControlWorkload(entity.getControlWorkload());
        vo.setDevWorkload(sumDevWorkload(entity.getFuncWorkload(), entity.getNonFuncWorkload(),
                entity.getControlWorkload()));
        vo.setVendorFuncWorkload(entity.getVendorFuncWorkload());
        vo.setVendorNonFuncWorkload(entity.getVendorNonFuncWorkload());
        vo.setBranchFuncWorkload(entity.getBranchFuncWorkload());
        vo.setBranchNonFuncWorkload(entity.getBranchNonFuncWorkload());
        vo.setFunctionPoint(entity.getFunctionPoint());
        vo.setFuncTestWorkload(entity.getFuncTestWorkload());
        vo.setNonFuncTestWorkload(entity.getNonFuncTestWorkload());
        vo.setPerfTestWorkload(entity.getPerfTestWorkload());
        return vo;
    }

    /**
     * 填充参与人：姓名取人员映射，负责人姓名同时回填到主字段。
     *
     * @param vo       任务视图
     * @param rows     关系行
     * @param personMap personId → 人员精简信息
     */
    public static void fillMembers(TaskVO vo, List<TaskMemberEntity> rows, Map<String, PersonBriefVO> personMap) {
        List<TaskMemberVO> members = new ArrayList<>(rows.size());
        for (TaskMemberEntity row : rows) {
            PersonBriefVO person = personMap.get(row.getPersonId());
            String name = person == null ? UNKNOWN_PERSON : person.getPersonName();
            String statusDesc = person == null ? null : PersonStatusEnum.descOf(person.getStatus());
            members.add(new TaskMemberVO(row.getPersonId(), name, row.getIsOwner(), row.getDevTask(), statusDesc));
            if (Integer.valueOf(1).equals(row.getIsOwner())) {
                vo.setOwnerPersonId(row.getPersonId());
                vo.setOwnerPersonName(name);
            }
        }
        vo.setMembers(members);
        // 负责人行缺失（理论上不会发生）时兜底；导入任务允许暂无负责人（ownerPersonId 为空）
        if (vo.getOwnerPersonName() == null && vo.getOwnerPersonId() != null
                && !vo.getOwnerPersonId().trim().isEmpty()) {
            PersonBriefVO owner = personMap.get(vo.getOwnerPersonId());
            vo.setOwnerPersonName(owner == null ? UNKNOWN_PERSON : owner.getPersonName());
        }
    }

    /**
     * 状态流转结果视图。
     *
     * @param entity 流转后的任务实体
     * @return 状态视图
     */
    public static TaskStatusVO toStatusVO(TaskEntity entity) {
        return new TaskStatusVO(entity.getId(), entity.getStatus(),
                TaskStatusEnum.fromValue(entity.getStatus()).getDesc(), entity.getPrevStatus());
    }

    /**
     * 日期格式化，null 原样返回 null。
     *
     * @param date 日期
     * @return yyyy-MM-dd
     */
    public static String formatDate(LocalDate date) {
        return date == null ? null : DATE_FORMATTER.format(date);
    }

    /**
     * 实体转区间切片，供 M-03 产能核算取数。
     *
     * <p>日期保留 {@code LocalDate} 不转字符串：分区间的交集运算要在服务端做，
     * 转成字符串再解析一次只会多一处格式依赖。</p>
     *
     * @param entity 任务实体
     * @return 区间切片
     */
    public static TaskSliceVO toSlice(TaskEntity entity) {
        return new TaskSliceVO(
                entity.getId(),
                entity.getTaskNo(),
                entity.getTaskName(),
                // 产能口径：仅统计开发工作量（功能 + 非功能 + 管控），不直接取总工作量
                sumDevWorkload(entity.getFuncWorkload(), entity.getNonFuncWorkload(), entity.getControlWorkload()),
                entity.getPlanStartDate(),
                entity.getPlanEndDate(),
                entity.getProdDate(),
                entity.getStatus(),
                TaskStatusEnum.descOf(entity.getStatus()));
    }

    /**
     * 时间格式化，null 原样返回 null。
     *
     * @param time 时间
     * @return yyyy-MM-dd HH:mm:ss
     */
    public static String formatTime(LocalDateTime time) {
        return time == null ? null : DATE_TIME_FORMATTER.format(time);
    }
}
