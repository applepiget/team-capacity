package com.team.capacity.task.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * 编辑任务入参：可编辑字段语义与新建一致，members 为全量覆盖。
 *
 * <p>不含 status：状态由日期自动判定，编辑保存后按新日期重算，传了也会被忽略。
 * taskNo 必须回传原值：任务编号创建后不可修改，传入不同值会返回 1001。</p>
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class TaskUpdateDTO extends TaskCreateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 任务 ID */
    @NotBlank(message = "任务ID不能为空")
    private String taskId;

    /** 乐观锁版本号，取自详情接口返回的 version */
    @NotNull(message = "版本号不能为空")
    private Integer version;
}
