package com.team.capacity.person.dto;

import lombok.Data;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.util.List;

/**
 * 批量删除人员入参。
 */
@Data
public class PersonBatchDeleteDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 目标人员 ID 集合 */
    @NotEmpty(message = "请选择要删除的人员")
    @Size(max = 200, message = "单次最多批量删除200人")
    private List<String> personIds;
}
