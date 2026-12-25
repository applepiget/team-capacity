package com.team.capacity.common.api;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 批量操作中的单条失败明细。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BatchFailureVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 失败对象 ID */
    private String id;

    /** 失败对象名称（便于用户识别，可能为 null） */
    private String name;

    /** 失败业务码 */
    private Integer code;

    /** 失败原因，可直接展示 */
    private String msg;
}
