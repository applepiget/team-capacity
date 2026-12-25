package com.team.capacity.line.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 加减分记录查询入参（按数据范围裁剪）。
 */
@Data
public class ScoreListQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 统计年度（缺省当前自然年） */
    private Integer year;

    /** 维度 ID（可空=全部范围内维度） */
    private String lineId;

    /** 成员姓名（模糊） */
    private String memberName;

    /** 状态：1 有效 / 2 已撤销；可空=全部 */
    private Integer status;

    /** 仅看本人加分记录 */
    private Boolean selfAddOnly;

    /** 是否含已删除维度（仅系统管理员 / 团队负责人可传 true） */
    private Boolean includeDeletedLine;

    /** 时间范围起（yyyy-MM-dd HH:mm:ss，含） */
    private String startTime;

    /** 时间范围止（yyyy-MM-dd HH:mm:ss，含） */
    private String endTime;

    /** 页码（≥1，默认 1） */
    private Integer pageNo;

    /** 每页行数（1~100，默认 20） */
    private Integer pageSize;
}
