package com.team.capacity.person.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 人员列表查询入参：条件均可选。
 */
@Data
public class PersonListQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 类型筛选：1 自有 / 2 外援，不传为全部 */
    private Integer personType;

    /** 状态筛选：1 在岗 / 2 离场 / 3 请假，不传为全部 */
    private Integer status;

    /** 姓名关键字，后模糊匹配 */
    @Size(max = 50, message = "搜索关键字不能超过50个字符")
    private String keyword;

    /** 页码，从 1 开始 */
    @Min(value = 1, message = "页码必须大于0")
    private Integer pageNo;

    /** 每页行数，上限 100 */
    @Min(value = 1, message = "每页行数必须大于0")
    @Max(value = 100, message = "每页行数不能超过100")
    private Integer pageSize;

    /** 排序字段，白名单：createdAt / personName / personType / status */
    private String sortBy;

    /** 排序方向：asc / desc */
    private String sortOrder;
}
