package com.team.capacity.task.service;

import com.team.capacity.common.api.PageResult;
import com.team.capacity.task.dto.TaskListQueryDTO;
import com.team.capacity.task.vo.DeliveryStatsVO;
import com.team.capacity.task.vo.MilestoneUpcomingVO;
import com.team.capacity.task.vo.TaskItemVO;
import com.team.capacity.task.vo.TaskMemberBriefVO;
import com.team.capacity.task.vo.TaskSliceVO;
import com.team.capacity.task.vo.TaskVO;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 任务查询服务：对本模块与 M-03/M-06 发布，其他模块不得直读 team_task。
 */
public interface TaskQueryService {

    /**
     * 任务列表分页查询。
     *
     * @param query 查询条件，全部可缺省
     * @return 分页结果，空页返回空列表
     */
    PageResult<TaskVO> list(TaskListQueryDTO query);

    /**
     * 任务详情，参与人全量返回。
     *
     * @param taskId 任务 ID
     * @return 任务视图
     */
    TaskVO detail(String taskId);

    /**
     * 区间任务切片：<b>投产日期</b>落在给定区间内且状态在给定集合内的任务。
     *
     * <p>产能归属口径：任务工作量整笔计入投产日期所在区间，因此取数条件为
     * {@code prod_date BETWEEN start AND end}（不再按计划区间重叠取数）。
     * 状态集合由调用方（M-03）决定 —— 因为「已投产算不算」取决于配置开关，
     * 属于产能口径，不属于任务模块。</p>
     *
     * @param start         区间开始（含）
     * @param end           区间结束（含）
     * @param includeStatus 计入的状态码集合；为空返回空列表
     * @return 任务切片列表，按主键升序
     */
    List<TaskSliceVO> listByProdDateRange(LocalDate start, LocalDate end, Collection<Integer> includeStatus);

    /**
     * 批量取任务参与人（只含 personId 与 isOwner）。
     *
     * @param taskIds 任务 ID 集合，内部按 20 个一批查询
     * @return key=taskId；无参与人的任务不出现在 map 中（调用方按空处理）
     */
    Map<String, List<TaskMemberBriefVO>> mapMembersByTaskIds(Collection<String> taskIds);

    /**
     * 批量取任务的需求项清单（按任务 ID 分组，组内按 sort_no、id 升序）。
     *
     * @param taskIds 任务 ID 集合
     * @return key=taskId；无需求项的任务不出现在 map 中
     */
    Map<String, List<TaskItemVO>> mapItemsByTaskIds(Collection<String> taskIds);

    /**
     * 按任务编号批量取任务（含需求项清单），供导入时识别已有任务并做需求项冲突校验。
     *
     * @param taskNos 任务编号集合
     * @return 命中的任务列表（含 items；无命中返回空列表）
     */
    List<TaskVO> listByTaskNos(Collection<String> taskNos);

    /**
     * 里程碑临近（P1，TM-07）：窗口 {@code [今天, 今天+days]} 内到期的节点。
     *
     * <p>同一任务多个节点同时命中时<b>只出一条</b>，取日期最近的那个；同日按
     * {@code 功能测试版 → 正式版 → 投产} 取前者。已关闭 / 已取消的任务不参与（R-T14）。</p>
     *
     * @param days 临近天数，{@code 0~30}；为 null 时取 M-04 配置的「里程碑临近天数」
     * @return 视图，含实际生效的天数与列表
     * @throws com.team.capacity.common.exception.BizException {@code days} 越界 {@code 1001}
     */
    MilestoneUpcomingVO upcomingMilestones(Integer days);

    /**
     * 版本交付统计（P1）：按里程碑日期所在自然月分桶。
     *
     * <p>固定返回 12 个桶（无数据补 0），同一任务的三类日期分别落到各自月份（R-T15）。</p>
     *
     * @param year 年份，{@code 1970~2999}；为 null 时取业务时区当前年
     * @return 视图，含 12 个月桶与全年三个汇总数
     * @throws com.team.capacity.common.exception.BizException 年份越界 {@code 1001}
     */
    DeliveryStatsVO deliveryStats(Integer year);
}
