package com.team.capacity.common.api;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 批量删除 / 批量编辑结果：成功条数 + 失败明细。
 *
 * <p>人员批量删除允许部分成功（被任务引用的人员返回 1006，其余继续删除），
 * 前端据此分别提示「成功多少、失败哪些及原因」，因此不能用单个 200/业务码表达。</p>
 */
@Data
public class BatchResultVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 成功条数 */
    private Integer successCount = 0;

    /** 失败条数 */
    private Integer failedCount = 0;

    /** 失败明细 */
    private List<BatchFailureVO> failed = new ArrayList<>();

    /**
     * 记录一条成功。
     */
    public void addSuccess() {
        successCount = successCount + 1;
    }

    /**
     * 记录若干条成功。
     *
     * @param count 成功条数
     */
    public void addSuccess(int count) {
        successCount = successCount + count;
    }

    /**
     * 记录一条失败。
     *
     * @param id   对象 ID
     * @param name 对象名称
     * @param code 业务错误码
     * @param msg  失败原因
     */
    public void addFailure(String id, String name, int code, String msg) {
        failed.add(new BatchFailureVO(id, name, code, msg));
        failedCount = failedCount + 1;
    }
}
