package com.team.capacity.task.converter;

import com.team.capacity.task.entity.TaskEntity;
import com.team.capacity.task.vo.TaskSliceVO;
import com.team.capacity.task.vo.TaskVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 任务转换：开发工作量（功能 + 非功能 + 管控）口径单测。
 */
@DisplayName("任务转换 - 开发工作量口径")
class TaskConverterTest {

    @Test
    @DisplayName("开发工作量 = 功能 + 非功能 + 管控，null 按 0 计并保留 1 位小数")
    void shouldSumDevWorkload() {
        assertEquals(new BigDecimal("279.0"),
                TaskConverter.sumDevWorkload(new BigDecimal("279.0"), new BigDecimal("0.0"), new BigDecimal("0.0")));
        assertEquals(new BigDecimal("9.5"),
                TaskConverter.sumDevWorkload(new BigDecimal("1.5"), new BigDecimal("0.0"), new BigDecimal("8.0")));
        assertEquals(new BigDecimal("3.0"),
                TaskConverter.sumDevWorkload(new BigDecimal("3.0"), null, null));
        assertEquals(new BigDecimal("0.0"), TaskConverter.sumDevWorkload(null, null, null));
    }

    @Test
    @DisplayName("TaskVO.devWorkload 为开发和，workload 仍保留总工作量原值")
    void shouldFillDevWorkloadInVO() {
        TaskEntity entity = baseEntity();

        TaskVO vo = TaskConverter.toVO(entity);

        assertEquals(new BigDecimal("308.0"), vo.getWorkload());
        assertEquals(new BigDecimal("279.0"), vo.getDevWorkload());
    }

    @Test
    @DisplayName("产能切片 TaskSliceVO.workload 取开发工作量而非总工作量")
    void shouldUseDevWorkloadInSlice() {
        TaskEntity entity = baseEntity();

        TaskSliceVO slice = TaskConverter.toSlice(entity);

        assertEquals(new BigDecimal("279.0"), slice.getWorkload());
    }

    private TaskEntity baseEntity() {
        TaskEntity entity = new TaskEntity();
        entity.setId("T1");
        entity.setTaskNo("RW-001");
        entity.setTaskName("测试任务");
        entity.setWorkload(new BigDecimal("308.0"));
        entity.setFuncWorkload(new BigDecimal("279.0"));
        entity.setNonFuncWorkload(new BigDecimal("0.0"));
        entity.setControlWorkload(new BigDecimal("0.0"));
        entity.setStatus(30);
        entity.setPriority(2);
        return entity;
    }
}
