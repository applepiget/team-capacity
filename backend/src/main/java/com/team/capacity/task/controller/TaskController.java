package com.team.capacity.task.controller;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.common.api.BatchResultVO;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.api.Result;
import com.team.capacity.task.dto.DeliveryStatsQueryDTO;
import com.team.capacity.task.dto.MilestoneQueryDTO;
import com.team.capacity.task.dto.TaskBatchDeleteDTO;
import com.team.capacity.task.dto.TaskBatchUpdateDTO;
import com.team.capacity.task.dto.TaskCreateDTO;
import com.team.capacity.task.dto.TaskDeleteDTO;
import com.team.capacity.task.dto.TaskListQueryDTO;
import com.team.capacity.task.dto.TaskStatusChangeDTO;
import com.team.capacity.task.dto.TaskUpdateDTO;
import com.team.capacity.task.dto.TaskWorkloadUpdateDTO;
import com.team.capacity.task.service.TaskQueryService;
import com.team.capacity.task.service.TaskWriteService;
import com.team.capacity.task.vo.DeliveryStatsVO;
import com.team.capacity.task.vo.MilestoneUpcomingVO;
import com.team.capacity.task.vo.TaskStatusVO;
import com.team.capacity.task.vo.TaskVO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 任务入口：全部 POST，主键以字符串传递。
 *
 * <p>{@code changeStatus} 刻意不加 RequirePermission：成员也能调，
 * 「能不能操作这一条」由服务内的 R-own 判定（状态机 + 参与人校验）处理，
 * 放在拦截器里会因为拿不到任务上下文而只能一刀切拒绝。</p>
 */
@RestController
@RequestMapping("/udp-aplt/team/task")
public class TaskController {

    private final TaskQueryService taskQueryService;

    private final TaskWriteService taskWriteService;

    public TaskController(TaskQueryService taskQueryService, TaskWriteService taskWriteService) {
        this.taskQueryService = taskQueryService;
        this.taskWriteService = taskWriteService;
    }

    /**
     * 任务列表分页查询，支持全团队 / 我的任务两种范围。
     *
     * @param query 查询条件，全部可缺省
     * @return 分页结果
     */
    @RequirePermission(PermissionCodes.TASK_VIEW)
    @PostMapping("/list")
    public Result<PageResult<TaskVO>> list(@Valid @RequestBody(required = false) TaskListQueryDTO query) {
        return Result.ok(taskQueryService.list(query == null ? new TaskListQueryDTO() : query));
    }

    /**
     * 任务详情，参与人全量返回。
     *
     * @param query 仅用 taskId
     * @return 任务视图
     */
    @RequirePermission(PermissionCodes.TASK_VIEW)
    @PostMapping("/detail")
    public Result<TaskVO> detail(@Valid @RequestBody TaskDeleteDTO query) {
        return Result.ok(taskQueryService.detail(query.getTaskId()));
    }

    /**
     * 新建任务。
     *
     * @param dto 任务与参与人
     * @return 创建后的任务
     */
    @RequirePermission(PermissionCodes.TASK_CREATE)
    @PostMapping("/create")
    public Result<TaskVO> create(@Valid @RequestBody TaskCreateDTO dto) {
        return Result.ok(taskWriteService.create(dto));
    }

    /**
     * 编辑任务，参与人为全量覆盖。
     *
     * <p>刻意不加 RequirePermission：系统管理员与「任务负责人」本人可调（成员角色），
     * 「是不是自己负责的任务」由服务内 {@code checkEditable} 判定；其他成员/只读返回 1003。</p>
     *
     * @param dto 任务与参与人
     * @return 保存后的任务
     */
    @RequirePermission(PermissionCodes.TASK_UPDATE)
    @PostMapping("/update")
    public Result<TaskVO> update(@Valid @RequestBody TaskUpdateDTO dto) {
        return Result.ok(taskWriteService.update(dto));
    }

    /**
     * 删除任务，幂等。
     *
     * @param dto 仅用 taskId
     * @return 空数据信封
     */
    @RequirePermission(PermissionCodes.TASK_DELETE)
    @PostMapping("/delete")
    public Result<Void> delete(@Valid @RequestBody TaskDeleteDTO dto) {
        taskWriteService.delete(dto.getTaskId());
        return Result.ok();
    }

    /**
     * 批量删除任务（仅系统管理员），幂等。
     *
     * @param dto 任务 ID 集合
     * @return 批量结果
     */
    @RequirePermission(PermissionCodes.TASK_DELETE)
    @PostMapping("/batchDelete")
    public Result<BatchResultVO> batchDelete(@Valid @RequestBody TaskBatchDeleteDTO dto) {
        return Result.ok(taskWriteService.batchDelete(dto.getTaskIds()));
    }

    /**
     * 批量编辑任务（仅系统管理员），只修改传入字段，不改状态与任务编号。
     *
     * @param dto 任务 ID 集合与待修改字段
     * @return 批量结果
     */
    @RequirePermission(PermissionCodes.TASK_UPDATE)
    @PostMapping("/batchUpdate")
    public Result<BatchResultVO> batchUpdate(@Valid @RequestBody TaskBatchUpdateDTO dto) {
        return Result.ok(taskWriteService.batchUpdate(dto));
    }

    /**
     * 状态流转，系统管理员与任务参与人本人可调。
     *
     * @param dto 流转事件
     * @return 流转后的状态
     */
    @RequirePermission(PermissionCodes.TASK_STATUS)
    @PostMapping("/changeStatus")
    public Result<TaskStatusVO> changeStatus(@Valid @RequestBody TaskStatusChangeDTO dto) {
        return Result.ok(taskWriteService.changeStatus(dto));
    }

    /**
     * 成员调整本人任务的工作量（Q-M02-04 结论：成员可以修改工作量）。
     *
     * <p>与 {@link #update} 一样刻意不加 RequirePermission：成员必须能调，
     * 「是不是本人任务」由服务内的 R-own 判定。若挂上 MANAGER 拦截器，
     * 成员会在进入服务前就被 1003 拒掉，这条需求就等于没做。</p>
     *
     * @param dto 任务 ID、新工作量、版本号
     * @return 保存后的任务
     */
    @RequirePermission(PermissionCodes.TASK_WORKLOAD)
    @PostMapping("/updateWorkload")
    public Result<TaskVO> updateWorkload(@Valid @RequestBody TaskWorkloadUpdateDTO dto) {
        return Result.ok(taskWriteService.updateWorkload(dto));
    }

    /**
     * 里程碑临近（P1，TM-07）：窗口内到期的节点，一任务一条。
     *
     * <p>入参可完全不传（`{}`）：此时 {@code days} 取 M-04 配置，响应里回显实际生效的天数。
     * 三角色均可调 —— 提醒是「谁都要看」的信息，与人员负载不同（那是管理视角）。</p>
     *
     * @param query 仅用 days
     * @return 里程碑列表
     */
    @RequirePermission(PermissionCodes.MILESTONE_VIEW)
    @PostMapping("/milestoneUpcoming")
    public Result<MilestoneUpcomingVO> milestoneUpcoming(
            @Valid @RequestBody(required = false) MilestoneQueryDTO query) {
        return Result.ok(taskQueryService.upcomingMilestones(query == null ? null : query.getDays()));
    }

    /**
     * 版本交付统计（P1，API-22）：按里程碑日期所在月分桶，固定 12 桶。
     *
     * @param query 仅用 year，缺省取当前年
     * @return 12 个月桶 + 全年汇总
     */
    @RequirePermission(PermissionCodes.DELIVERY_VIEW)
    @PostMapping("/deliveryStats")
    public Result<DeliveryStatsVO> deliveryStats(
            @Valid @RequestBody(required = false) DeliveryStatsQueryDTO query) {
        return Result.ok(taskQueryService.deliveryStats(query == null ? null : query.getYear()));
    }
}
