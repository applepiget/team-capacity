package com.team.capacity.task.service;

import com.team.capacity.common.api.BatchResultVO;
import com.team.capacity.task.dto.TaskBatchUpdateDTO;
import com.team.capacity.task.dto.TaskCreateDTO;
import com.team.capacity.task.dto.TaskItemDTO;
import com.team.capacity.task.dto.TaskStatusChangeDTO;
import com.team.capacity.task.dto.TaskUpdateDTO;
import com.team.capacity.task.dto.TaskWorkloadUpdateDTO;
import com.team.capacity.task.vo.TaskStatusVO;
import com.team.capacity.task.vo.TaskVO;

import java.util.List;

/**
 * 任务写服务：任务与参与人双表同事务，状态只能经状态机变更。
 */
public interface TaskWriteService {

    /**
     * 新建任务，初始状态固定为待开始。
     *
     * @param dto 任务与参与人
     * @return 创建后的任务视图
     */
    TaskVO create(TaskCreateDTO dto);

    /**
     * 批量新建任务，单事务：任一行失败整批不写（M-06 导入专用入口）。
     *
     * <p>与逐条调 {@link #create} 的差别有三处，都是为了 500 行量级：</p>
     * <ul>
     *   <li>人员信息一次性批量取（否则 500 行就是 500 次 IN 查询）；</li>
     *   <li>不返回视图：导入只需要条数，逐行 {@code detail()} 会多出约 1500 次查询；</li>
     *   <li>事务边界从「一条任务」放大成「一批任务」，中途失败整批回滚。</li>
     * </ul>
     *
     * <p>名字重复<b>不在这里</b>静默跳过：去重是导入侧的语义（{@code skipped}），
     * 任务编号与任务名称允许重复（同一大任务下多个需求项），不做唯一性校验。</p>
     *
     * @param dtos 任务入参列表，调用方需先排除库中已存在的任务名与任务编号
     * @return 实际创建条数
     * @throws com.team.capacity.common.exception.BizException 任一行业务字段非法 {@code 2001}、
     *                                                        参与人非法 {@code 2002}、名字或编号冲突 {@code 1004}
     */
    int createBatch(List<TaskCreateDTO> dtos);

    /**
     * 编辑任务，参与人为全量覆盖语义，不改状态与任务编号。
     *
     * @param dto 任务与参与人
     * @return 保存后的任务视图，含新版本号
     */
    TaskVO update(TaskUpdateDTO dto);

    /**
     * 删除任务，幂等：任务不存在时直接返回成功。
     *
     * @param taskId 任务 ID
     */
    void delete(String taskId);

    /**
     * 批量删除任务：逻辑删除主体并释放任务名，关系行物理删除；幂等。
     *
     * @param taskIds 任务 ID 列表
     * @return 批量结果（成功条数；任务不存在也计入成功）
     */
    BatchResultVO batchDelete(List<String> taskIds);

    /**
     * 批量编辑任务：只修改传入的字段，不改状态与任务编号。
     *
     * @param dto 任务 ID 集合与待修改字段
     * @return 批量结果（成功条数与不存在任务的失败明细）
     */
    BatchResultVO batchUpdate(TaskBatchUpdateDTO dto);

    /**
     * 状态流转，唯一入口是 TaskStatusMachine。
     *
     * @param dto 流转事件
     * @return 流转后的状态
     */
    TaskStatusVO changeStatus(TaskStatusChangeDTO dto);

    /**
     * 成员按需求项调整本人任务的工作量（Q-M02-04 结论）。
     *
     * <p>只改需求项的 workload（总工作量），其余字段一律不碰：系统管理员走 {@link #update}，
     * 成员走这里，两条路径的写集合刻意不重叠。任务级总工作量由服务端按需求项求和刷新。</p>
     *
     * @param dto 任务 ID、需求项工作量列表、版本号
     * @return 保存后的任务视图，含新版本号
     */
    TaskVO updateWorkload(TaskWorkloadUpdateDTO dto);

    /**
     * 向已有任务追加需求项并重算任务级工作量汇总（导入按任务编号合并时使用）。
     *
     * <p>任务名称、编号、日期与参与人不变；同名需求项冲突时拒绝并返回 1001。</p>
     *
     * @param taskId 任务 ID
     * @param items  待追加的需求项（名称必填、至多 200 字，工作量校验同新建）
     * @return 追加后的任务视图（含需求项清单与最新汇总）
     */
    TaskVO appendItems(String taskId, List<TaskItemDTO> items);
}
