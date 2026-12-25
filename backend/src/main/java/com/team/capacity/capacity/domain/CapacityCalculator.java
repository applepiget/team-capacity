package com.team.capacity.capacity.domain;

import cn.hutool.core.collection.CollUtil;
import com.team.capacity.capacity.enums.AlertLevelEnum;
import com.team.capacity.person.vo.CapacityPersonVO;
import com.team.capacity.task.vo.TaskMemberBriefVO;
import com.team.capacity.task.vo.TaskSliceVO;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 产能算法：<b>纯函数</b>，无 IO、无 Mapper、无 Spring 注入。
 *
 * <p>为什么要把公式抽成纯函数：产能是本系统最容易「两处实现、数值不同」的地方
 * （区间对比、人员负载、月度趋势算的是同一件事）。纯函数能被单测直接锁死
 * 150.3 / 132.0 / 18.3 / 13.9 这组数，任何人想「顺手改一下」都得先过测试。</p>
 *
 * <p>三条精度纪律，缺一条都会让明细与汇总对不上：</p>
 * <ol>
 *   <li><b>先逐任务 HALF_UP 到 1 位，再求和</b>：先求全精度再舍入，明细与汇总会差 0.1；</li>
 *   <li><b>按投产日期整笔归属</b>：命中区间的任务计入完整开发工作量，不摊分；同一任务不会被重复计入多个月份；</li>
 *   <li><b>均分先 FLOOR 再补余数给负责人</b>：四舍五入会超发 0.1（10.3 ÷ 2 → 5.2 + 5.2 = 10.4）。</li>
 * </ol>
 */
@Slf4j
public final class CapacityCalculator {

    /** 人对外的统一小数位 */
    public static final int SCALE = 1;

    /** 百分比换算基数 */
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** 团队预警阈值：缺口率 > 10.0% 标红 */
    private static final BigDecimal TEAM_DANGER_RATIO = BigDecimal.valueOf(10);

    /** 个人预警阈值：占比 > 110.0% 标红（等价于缺口率 > 10%） */
    private static final BigDecimal PERSON_DANGER_RATIO = BigDecimal.valueOf(110);

    /** 个人提醒阈值：占比 > 100.0% 标黄（等价于缺口率 > 0，即超载） */
    private static final BigDecimal PERSON_WARN_RATIO = BigDecimal.valueOf(100);

    /** 零值统一保留 1 位，避免 0 与 0.0 在 JSON 里两种写法 */
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);

    private CapacityCalculator() {
    }

    /**
     * 单任务在区间内的归属人天。
     *
     * <p><b>归属口径（Q-M03-新）</b>：任务工作量整笔计入其<b>投产日期</b>所在区间。
     * 例如任务 10 月开始、次年 1 月投产，则 1 月记全部工作量，10~12 月记 0；
     * 不再按计划区间天数比例摊分。</p>
     *
     * <p>计划区间为选填（导入任务模板不含该列），缺失或倒置不再影响归属：只按投产日期判断是否计入，
     * {@code planDays} 仅作展示参考（缺失/倒置时为 0）。仅投产日期缺失视为脏数据不计入。</p>
     *
     * @param task  任务切片
     * @param start 区间开始（含）
     * @param end   区间结束（含）
     * @return 归属结果；未命中时 {@code counted=false, allocated=0.0}
     */
    public static AllocatedTask allocate(TaskSliceVO task, LocalDate start, LocalDate end) {
        BigDecimal workload = task.getWorkload() == null ? BigDecimal.ZERO : task.getWorkload();
        LocalDate planStart = task.getPlanStartDate();
        LocalDate planEnd = task.getPlanEndDate();
        // 计划区间选填：仅用于展示计划天数；缺失或倒置时记 0，不影响按投产日期归属
        int planDays = 0;
        if (planStart != null && planEnd != null) {
            int days = daysBetweenInclusive(planStart, planEnd);
            if (days > 0) {
                planDays = days;
            } else {
                log.warn("任务 {} 计划区间倒置（{} ~ {}），计划天数按 0 展示", task.getTaskId(), planStart, planEnd);
            }
        }
        LocalDate prodDate = task.getProdDate();
        if (prodDate == null) {
            log.warn("任务 {} 缺少投产日期，按不计入处理", task.getTaskId());
            return new AllocatedTask(task, planDays, false, ZERO);
        }
        if (prodDate.isBefore(start) || prodDate.isAfter(end)) {
            return new AllocatedTask(task, planDays, false, ZERO);
        }
        // 整笔计入：保留 1 位小数，保证明细加总 = 汇总
        BigDecimal allocated = workload.setScale(SCALE, RoundingMode.HALF_UP);
        return new AllocatedTask(task, planDays, true, allocated);
    }

    /**
     * 区间核算：逐任务分配 → 求和 → 算产能与缺口 → 定级。
     *
     * @param input 核算入参
     * @return 核算结果（明细与汇总同源）
     */
    public static CapacityResult summarize(CapacityInput input) {
        List<TaskSliceVO> tasks = input.getTasks() == null ? Collections.emptyList() : input.getTasks();
        List<AllocatedTask> rows = new ArrayList<>(tasks.size());
        for (TaskSliceVO task : tasks) {
            AllocatedTask allocated = allocate(task, input.getStartDate(), input.getEndDate());
            // 投产日期不在本区间的任务不进明细：它对这个区间没有贡献，列出来只会让「加总」多一行 0
            if (allocated.isCounted()) {
                rows.add(allocated);
            }
        }

        BigDecimal workload = ZERO;
        for (AllocatedTask row : rows) {
            workload = workload.add(row.getAllocated());
        }
        // 每行已是 1 位，求和不会产生新小数位；setScale 只做规整，不做二次舍入
        workload = workload.setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal capacity = BigDecimal.valueOf(input.getCapacityPersonCount())
                .multiply(BigDecimal.valueOf(input.getWorkdayCount()))
                .multiply(input.getSaturationFactor())
                .setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal gap = workload.subtract(capacity).setScale(SCALE, RoundingMode.HALF_UP);
        // 一次除、一次舍入：先算 gap÷capacity 再乘 100 会多一次舍入，边界值会分叉
        BigDecimal gapRatio = capacity.signum() == 0
                ? null
                : gap.multiply(HUNDRED).divide(capacity, SCALE, RoundingMode.HALF_UP);

        return new CapacityResult(rows, workload, capacity, gap, gapRatio, levelOf(gap, gapRatio, capacity));
    }

    /**
     * 团队预警定级：唯一实现。
     *
     * @param gap      缺口
     * @param gapRatio 缺口率，可为 null（capacity=0）
     * @param capacity 理论产能
     * @return 1 正常 / 2 提醒 / 3 预警
     */
    public static int levelOf(BigDecimal gap, BigDecimal gapRatio, BigDecimal capacity) {
        if (capacity.signum() == 0) {
            // 没有产能却有活 → 必红；既没产能也没活 → 没有可预警的东西
            return gap.signum() > 0 ? AlertLevelEnum.DANGER.getCode() : AlertLevelEnum.NORMAL.getCode();
        }
        if (gapRatio == null) {
            return AlertLevelEnum.NORMAL.getCode();
        }
        // 判定用展示值（已 1 位的 gapRatio），保证「看到的数」与「标的色」一致
        if (gapRatio.compareTo(TEAM_DANGER_RATIO) > 0) {
            return AlertLevelEnum.DANGER.getCode();
        }
        if (gapRatio.compareTo(BigDecimal.ZERO) > 0) {
            return AlertLevelEnum.WARN.getCode();
        }
        return AlertLevelEnum.NORMAL.getCode();
    }

    /**
     * 个人预警定级：占比 &gt; 110.0 → 预警，&gt; 100.0 → 提醒，否则正常。
     *
     * <p>与团队阈值等价（110% 占比 ⇔ 10% 缺口率）。<b>100.0% 判「正常」</b>：
     * 负载恰好等于产能时缺口为 0，不算超载；这与团队侧「缺口率 0 → 正常」同构
     * （方案 R-14 与 C-19b 在这一点上原文冲突，实现按 R-14 与团队侧口径对齐，见方案 v0.4 记账）。</p>
     *
     * <p><b>为什么要传 {@code gap}</b>：{@code loadRatio} 为 null 只发生在 {@code W=0}（整区间无工作日、
     * 个人产能为 0）。此时只看 null 会把「一个人扛着活、产能为 0」判成正常 —— 而团队侧同样场景
     * 判红（{@code capacity=0 且 gap>0 → 3}）。同一个事实在两处给出相反结论，是这套系统最不该有的缺陷，
     * 所以个人侧也按 {@code gap} 兜一层，与 {@link #levelOf} 完全同构。</p>
     *
     * @param loadRatio 占比，可为 null（个人产能为 0）
     * @param gap       个人缺口 = workload − capacity，不可为 null
     * @return 1 正常 / 2 提醒 / 3 预警
     */
    public static int personLevelOf(BigDecimal loadRatio, BigDecimal gap) {
        if (loadRatio == null) {
            return gap.signum() > 0 ? AlertLevelEnum.DANGER.getCode() : AlertLevelEnum.NORMAL.getCode();
        }
        if (loadRatio.compareTo(PERSON_DANGER_RATIO) > 0) {
            return AlertLevelEnum.DANGER.getCode();
        }
        if (loadRatio.compareTo(PERSON_WARN_RATIO) > 0) {
            return AlertLevelEnum.WARN.getCode();
        }
        return AlertLevelEnum.NORMAL.getCode();
    }

    /**
     * 人员负载：把每个任务的归属人天在参与人之间均分，余数全给负责人。
     *
     * <p>必须是「向下取整再补余」：10.3 ÷ 2 = 5.15，四舍五入会变成 5.2 + 5.2 = 10.4，
     * 多出的 0.1 会让负载合计与已排期工作量对不上。余数只发给负责人，
     * 是因为负责人是任务上唯一确定的单点，这样 {@code Σ = A(t)} 才有确定解。</p>
     *
     * <p>返回列表<b>覆盖全部计产能人员</b>：一点活都没排的人也要以 {@code workload=0} 出现，
     * 否则「谁闲着」这个核心诉求看不出来。</p>
     *
     * @param rows          区间明细
     * @param persons       计产能人员
     * @param membersByTask 任务 → 参与人
     * @param workdayCount  区间工作日数
     * @param factor        饱和度系数
     * @return 按人员 ID 顺序（与 persons 一致）的负载结果
     */
    public static List<PersonAllocation> split(List<AllocatedTask> rows,
                                               List<CapacityPersonVO> persons,
                                               Map<String, List<TaskMemberBriefVO>> membersByTask,
                                               int workdayCount,
                                               BigDecimal factor) {
        List<CapacityPersonVO> personList = persons == null ? Collections.emptyList() : persons;
        Map<String, BigDecimal> workloadByPerson = new LinkedHashMap<>(personList.size() * 2);
        Map<String, Integer> taskCountByPerson = new LinkedHashMap<>(personList.size() * 2);
        for (CapacityPersonVO person : personList) {
            workloadByPerson.put(person.getPersonId(), ZERO);
            taskCountByPerson.put(person.getPersonId(), 0);
        }

        for (AllocatedTask row : rows) {
            String taskId = row.getTask().getTaskId();
            List<TaskMemberBriefVO> members = membersByTask == null ? null : membersByTask.get(taskId);
            if (CollUtil.isEmpty(members)) {
                // 关系表缺行：团队汇总照算（属接口/数据问题），但这份人天不分给任何人
                log.warn("任务 {} 无参与人关系行，{} 人天未分摊到个人", taskId, row.getAllocated());
                continue;
            }
            BigDecimal allocated = row.getAllocated();
            int memberCount = members.size();
            BigDecimal base = allocated.divide(BigDecimal.valueOf(memberCount), SCALE, RoundingMode.FLOOR);
            BigDecimal remainder = allocated.subtract(base.multiply(BigDecimal.valueOf(memberCount)));
            String ownerId = findOwnerId(members);
            boolean hasCapacityMember = false;
            for (TaskMemberBriefVO member : members) {
                String personId = member.getPersonId();
                if (!workloadByPerson.containsKey(personId)) {
                    // 参与人不在计产能名单（离场或不计产能）：不占负载表行，但仍占均分份额
                    continue;
                }
                hasCapacityMember = true;
                BigDecimal share = personId.equals(ownerId) ? base.add(remainder) : base;
                workloadByPerson.put(personId, workloadByPerson.get(personId).add(share));
                taskCountByPerson.put(personId, taskCountByPerson.get(personId) + 1);
            }
            if (!hasCapacityMember) {
                log.warn("任务 {} 的参与人均不在计产能名单，{} 人天未分摊到个人", taskId, allocated);
            }
        }

        List<PersonAllocation> result = new ArrayList<>(personList.size());
        for (CapacityPersonVO person : personList) {
            String personId = person.getPersonId();
            BigDecimal workload = workloadByPerson.get(personId).setScale(SCALE, RoundingMode.HALF_UP);
            BigDecimal capacity = BigDecimal.ONE
                    .multiply(BigDecimal.valueOf(workdayCount))
                    .multiply(factor)
                    .setScale(SCALE, RoundingMode.HALF_UP);
            BigDecimal gap = workload.subtract(capacity).setScale(SCALE, RoundingMode.HALF_UP);
            BigDecimal loadRatio = capacity.signum() == 0
                    ? null
                    : workload.multiply(HUNDRED).divide(capacity, SCALE, RoundingMode.HALF_UP);
            result.add(new PersonAllocation(personId, workload, taskCountByPerson.get(personId),
                    capacity, gap, loadRatio, personLevelOf(loadRatio, gap)));
        }
        return result;
    }

    /**
     * 取负责人 ID；脏数据下没有 is_owner=1 时退化为第一个参与人，保证余数有确定归属。
     *
     * @param members 参与人列表，非空
     * @return 负责人 ID
     */
    private static String findOwnerId(List<TaskMemberBriefVO> members) {
        for (TaskMemberBriefVO member : members) {
            if (Integer.valueOf(1).equals(member.getIsOwner())) {
                return member.getPersonId();
            }
        }
        log.warn("任务参与人缺少负责人标记，余数按第一个参与人归属");
        return members.get(0).getPersonId();
    }

    /**
     * 左闭右闭的天数。
     *
     * @param start 开始日期
     * @param end   结束日期
     * @return 天数；end 早于 start 时返回 0 或负值
     */
    private static int daysBetweenInclusive(LocalDate start, LocalDate end) {
        return (int) (ChronoUnit.DAYS.between(start, end) + 1);
    }
}
