package com.team.capacity.task.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 任务主数据实体，对应 team_task。
 *
 * <p>冗余列 {@code ownerPersonId} 与 {@code memberCount} 必须与关系表同事务刷新，
 * 任何只改冗余列不改关系表的写法都是错的（校验见 TaskMemberAssembler）。</p>
 */
@Data
@TableName("team_task")
public class TaskEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 主键，应用层雪花生成 */
    @TableId(type = IdType.INPUT)
    private String id;

    /**
     * 任务编号，业务唯一，新建时手工录入或由导入模板提供，创建后不可修改。
     *
     * <p>与主键分工：{@code id} 是内部标识（32 位雪花，不给人看），
     * {@code task_no} 是业务侧给定的对外编号，出现在列表首列与详情页。
     * 编号不再由系统自动生成，唯一约束 uk_task_no 兜底并发。</p>
     */
    private String taskNo;

    /** 任务名称，全局唯一（含终态） */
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

    /** 任务单状态（新建/导入填写，如 归档；与任务流转状态 status 无关），可清空 */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String taskSheetStatus;

    /** 产品英文名称 */
    private String productEnName;

    /** 版本情况 */
    private String versionDesc;

    /** 实施部门名称 */
    private String implDeptName;

    /** 实施团队名称 */
    private String implTeamName;

    /** 描述，可清空：updateStrategy=IGNORED 才会把 null 真正写进库 */
    @TableField(updateStrategy = FieldStrategy.IGNORED)
    private String description;

    /** 总工作量（人天），任务级汇总 = 各需求项总工作量之和，由写服务刷新 */
    private BigDecimal workload;

    /** 计划开始日期 */
    private LocalDate planStartDate;

    /** 计划结束日期 */
    private LocalDate planEndDate;

    /** 功能测试版本交付日期 */
    private LocalDate ftDate;

    /** 正式版本交付日期 */
    private LocalDate releaseDate;

    /** 投产日期 */
    private LocalDate prodDate;

    /** 功能工作量（人天），任务级汇总 = 各需求项功能工作量之和（null 按 0） */
    private BigDecimal funcWorkload;

    /** 非功能工作量（人天），任务级汇总 = 各需求项非功能工作量之和（null 按 0） */
    private BigDecimal nonFuncWorkload;

    /** 管控工作量（人天），任务级汇总 = 各需求项管控工作量之和（null 按 0） */
    private BigDecimal controlWorkload;

    /** 状态，取值见 TaskStatusEnum，只经状态机变更 */
    private Integer status;

    /** 暂停前状态，仅 status=70 时有值；由 changeStatus 显式 set，编辑路径不碰它 */
    private Integer prevStatus;

    /** 优先级：1 高 / 2 中 / 3 低 */
    private Integer priority;

    /** 负责人 ID（冗余，与关系表 is_owner=1 同事务同步） */
    private String ownerPersonId;

    /** 参与人数（冗余，供均分与列表展示） */
    private Integer memberCount;

    /** 乐观锁版本号，仅编辑使用；状态流转用 status 本身作为条件 */
    @Version
    private Integer version;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 更新时间 */
    private LocalDateTime updatedAt;

    /** 创建人 */
    private String createdBy;

    /** 更新人 */
    private String updatedBy;

    /**
     * 逻辑删除标记：0 正常 / 1 已删除（Q-M02-02 结论：任务不许物理删除）。
     *
     * <p>用 {@code @TableLogic} 而不是在每个查询里手写 {@code is_deleted = 0}：
     * 本模块有 6 处查询入口（列表、详情、里程碑月份、编辑前查、流转前查、重名校验），
     * 漏改任何一处都会让已删任务在某个页面复活，而这种漏改单测很难覆盖到。
     * 注解让 select 系列统一追加过滤条件，从机制上避免遗漏。</p>
     *
     * <p>注意：删除本身不做逻辑删除，见 TaskWriteServiceImpl#delete —— 那里要同时改写
     * task_name 释放唯一键，只能手写 update。</p>
     */
    @TableLogic(value = "0", delval = "1")
    private Integer isDeleted;
}
