package com.team.capacity.person.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 删除人员入参。
 */
@Data
public class PersonDeleteDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 目标人员 ID */
    @NotBlank(message = "人员ID不能为空")
    private String personId;
}
