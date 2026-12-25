package com.team.capacity.task.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 任务列表查询入参，全部字段可缺省。
 */
@Data
public class TaskListQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 范围：all 全团队（默认）/ mine 我的任务 */
    private String scope;

    /** 按参与人筛选（成员关系，负责人也算参与人）；与 scope=mine 同时传时取交集 */
    private String personId;

    /** 按负责人筛选（查 team_task.owner_person_id，可直接命中索引） */
    private String ownerPersonId;

    /** 版本情况筛选：有版本 / 仅配合测试 */
    private String versionDesc;

    /** 状态集合，10–80 子集 */
    private List<Integer> status;

    /** 里程碑月份 yyyy-MM，三类日期任一命中即返回 */
    private String milestoneMonth;

    /** 任务名后模糊关键字 */
    private String keyword;

    /** 页码，从 1 开始 */
    private Integer pageNo;

    /** 每页行数，1–100 */
    private Integer pageSize;

    /** 排序字段：updatedAt / taskName / planStartDate / status / priority / workload / prodDate */
    private String sortBy;

    /** 排序方向：asc / desc */
    private String sortOrder;

    /**
     * 第二排序字段（可选）：与 sortBy 一起构成多列排序，相同值时再按此列排；
     * 白名单同 sortBy，且不能与 sortBy 相同。
     */
    private String secondSortBy;

    /** 第二排序方向：asc / desc，secondSortBy 非空而本字段为空时按 asc 处理 */
    private String secondSortOrder;
}
