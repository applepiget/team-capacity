package com.team.capacity.auth.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 账号列表查询入参：条件均可选。
 */
@Data
public class UserListQueryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 账号关键字，后模糊匹配 */
    @Size(max = 32, message = "搜索关键字不能超过32个字符")
    private String keyword;

    /** 角色 ID 筛选（拥有该角色的账号） */
    private String roleId;

    /** 状态筛选：1 启用 / 0 停用，不传为全部 */
    private Integer status;

    /** 页码，从 1 开始 */
    @Min(value = 1, message = "页码必须大于0")
    private Integer pageNo;

    /** 每页行数，上限 100 */
    @Min(value = 1, message = "每页行数必须大于0")
    @Max(value = 100, message = "每页行数不能超过100")
    private Integer pageSize;
}
