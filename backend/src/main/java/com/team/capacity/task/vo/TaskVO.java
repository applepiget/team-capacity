package com.team.capacity.task.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 任务视图：列表与详情共用一个类，只差 members 是否全量。
 */
@Data
public class TaskVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务 ID */
    private String taskId;

    /** 任务编号，业务手工录入，创建后不可修改 */
    private String taskNo;

    /** 任务名称 */
    private String taskName;

    /** 任务分类 */
    private String taskCategory;

    /** 任务类型 */
    private String taskType;

    /** 软件中心需求编号 */
    private String softwareCenterReqNo;

    /** 牵头部门 */
    private String leadDeptName;

    /** 牵头产品 */
    private String leadProductName;

    /** 拟定批次 */
    private String plannedBatch;

    /** 任务单状态（如 归档；与任务流转状态 status/statusDesc 无关） */
    private String taskSheetStatus;

    /** 产品英文名称 */
    private String productEnName;

    /** 版本情况 */
    private String versionDesc;

    /** 实施部门名称 */
    private String implDeptName;

    /** 实施团队名称 */
    private String implTeamName;

    /** 描述 */
    private String description;

    /** 总工作量（人天）= 各需求项总工作量之和 */
    private BigDecimal workload;

    /** 开发工作量（人天）= 功能工作量 + 非功能工作量 + 管控工作量（任务级为各需求项之和）；列表展示与排序使用 */
    private BigDecimal devWorkload;

    /** 计划开始日期 yyyy-MM-dd */
    private String planStartDate;

    /** 计划结束日期 yyyy-MM-dd */
    private String planEndDate;

    /** 功能测试交付日期 */
    private String ftDate;

    /** 正式版本交付日期 */
    private String releaseDate;

    /** 投产日期 */
    private String prodDate;

    /** 功能工作量（人天，任务级汇总） */
    private BigDecimal funcWorkload;

    /** 非功能工作量（人天，任务级汇总） */
    private BigDecimal nonFuncWorkload;

    /** 管控工作量（人天，任务级汇总） */
    private BigDecimal controlWorkload;

    /** 厂商功能工作量（人天，任务级汇总，仅详情填充：各需求项求和） */
    private BigDecimal vendorFuncWorkload;

    /** 厂商非功能工作量（人天，任务级汇总，仅详情填充） */
    private BigDecimal vendorNonFuncWorkload;

    /** 分行功能工作量（人天，任务级汇总，仅详情填充） */
    private BigDecimal branchFuncWorkload;

    /** 分行非功能工作量（人天，任务级汇总，仅详情填充） */
    private BigDecimal branchNonFuncWorkload;

    /** 功能点数（任务级汇总，仅详情填充） */
    private BigDecimal functionPoint;

    /** 功能测试工作量（人天，任务级汇总，仅详情填充） */
    private BigDecimal funcTestWorkload;

    /** 非功能测试工作量（人天，任务级汇总，仅详情填充） */
    private BigDecimal nonFuncTestWorkload;

    /** 性能测试工作量（人天，任务级汇总，仅详情填充） */
    private BigDecimal perfTestWorkload;

    /** 需求项清单（仅详情填充，列表为空数组） */
    private List<TaskItemVO> items = new ArrayList<>();

    /** 状态码 */
    private Integer status;

    /** 状态文案 */
    private String statusDesc;

    /** 当天边界提示：今天开始 / 今天提测 / 今天交付 / 今天投产；非当天或人工状态为 null */
    private String statusHint;

    /** 优先级码 */
    private Integer priority;

    /** 优先级文案 */
    private String priorityDesc;

    /** 负责人 ID */
    private String ownerPersonId;

    /** 负责人姓名，导入任务暂无负责人时为 null */
    private String ownerPersonName;

    /** 参与人数 */
    private Integer memberCount;

    /** 参与人列表 */
    private List<TaskMemberVO> members = new ArrayList<>();

    /** 乐观锁版本号，编辑时回传 */
    private Integer version;

    /** 创建时间 yyyy-MM-dd HH:mm:ss */
    private String createdAt;

    /** 更新时间 yyyy-MM-dd HH:mm:ss */
    private String updatedAt;
}
