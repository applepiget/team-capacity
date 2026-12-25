package com.team.capacity.person.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.util.List;

/**
 * 批量编辑人员入参：只修改传入的字段，未传字段保持不变。
 */
@Data
public class PersonBatchUpdateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 目标人员 ID 集合 */
    @NotEmpty(message = "请选择要编辑的人员")
    @Size(max = 200, message = "单次最多批量编辑200人")
    private List<String> personIds;

    /** 人员类型：1 自有 / 2 外援；不传不修改 */
    private Integer personType;

    /** 状态：1 在岗 / 2 离场 / 3 请假；不传不修改 */
    private Integer status;

    /** 是否计入产能：1 是 / 0 否；不传不修改 */
    private Integer capacityFlag;
}
