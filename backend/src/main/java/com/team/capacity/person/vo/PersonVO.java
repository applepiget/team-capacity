package com.team.capacity.person.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 人员视图：列表与写接口共用。
 */
@Data
public class PersonVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 人员 ID */
    private String personId;

    /** 姓名 */
    private String personName;

    /** 类型码 */
    private Integer personType;

    /** 类型文案 */
    private String personTypeDesc;

    /** 状态码 */
    private Integer status;

    /** 状态文案 */
    private String statusDesc;

    /** 是否计入产能：1 是 / 0 否 */
    private Integer capacityFlag;

    /** 备注 */
    private String remark;

    /** 更新时间，yyyy-MM-dd HH:mm:ss */
    private String updatedAt;
}
