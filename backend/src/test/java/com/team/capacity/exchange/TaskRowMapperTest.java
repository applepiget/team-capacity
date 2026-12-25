package com.team.capacity.exchange;

import com.team.capacity.exchange.domain.ExchangeColumn;
import com.team.capacity.exchange.domain.TaskImportRow;
import com.team.capacity.exchange.domain.TaskRowMapper;
import com.team.capacity.exchange.vo.ImportFailureVO;
import com.team.capacity.person.enums.PersonStatusEnum;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.task.dto.TaskCreateDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 行映射单测：覆盖任务编号人工化、29 列模板字段、计划日期推导与兼容列校验。
 *
 * <p>重点锁死四条容易回退的规则：任务编号必填（编号与名称允许重复，大任务下多个需求项共用）、
 * 总工作量必走 {@code BigDecimal}（不能用 double 中转）、日期要兼容「带时间的文本」与「Excel 日期型」两种形态、
 * 行级错误<b>不 fail-fast</b>。</p>
 */
@DisplayName("M-06 行映射")
class TaskRowMapperTest {

    private final Map<String, PersonBriefVO> personMap = new HashMap<>();

    TaskRowMapperTest() {
        personMap.put("张三", new PersonBriefVO("p1", "张三", PersonStatusEnum.ON_DUTY.getCode()));
        personMap.put("李四", new PersonBriefVO("p2", "李四", PersonStatusEnum.ON_DUTY.getCode()));
        personMap.put("王五", new PersonBriefVO("p3", "王五", PersonStatusEnum.DEPARTED.getCode()));
    }

    /** 一份只填模板必填列的合法数据（不含任何兼容列）。 */
    private Map<ExchangeColumn, String> validValues() {
        Map<ExchangeColumn, String> values = new EnumMap<>(ExchangeColumn.class);
        values.put(ExchangeColumn.TASK_NAME, "登录页改版");
        values.put(ExchangeColumn.TASK_NO, "RW-20260301-001");
        values.put(ExchangeColumn.REQ_ITEM_NAME, "需求项一");
        values.put(ExchangeColumn.WORKLOAD, "8.5");
        values.put(ExchangeColumn.FT_DATE, "2026-03-11");
        values.put(ExchangeColumn.RELEASE_DATE, "2026-03-12");
        values.put(ExchangeColumn.PROD_DATE, "2026-03-13");
        values.put(ExchangeColumn.TASK_CATEGORY, "版本任务");
        values.put(ExchangeColumn.TASK_TYPE, "需求类");
        values.put(ExchangeColumn.VERSION_DESC, "有版本");
        values.put(ExchangeColumn.TASK_SHEET_STATUS, "归档");
        values.put(ExchangeColumn.LEAD_DEPT_NAME, "科技部");
        values.put(ExchangeColumn.FUNC_WORKLOAD, "5.0");
        values.put(ExchangeColumn.NON_FUNC_WORKLOAD, "1.5");
        values.put(ExchangeColumn.FUNCTION_POINT, "12.5");
        return values;
    }

    private TaskRowMapper.RowOutcome map(Map<ExchangeColumn, String> values) {
        return TaskRowMapper.map(new TaskImportRow(2, values), personMap);
    }

    private TaskRowMapper.RowOutcome mapWith(ExchangeColumn column, String value) {
        Map<ExchangeColumn, String> values = validValues();
        values.put(column, value);
        return map(values);
    }

    @Test
    @DisplayName("U-10 模板必填列齐备 → 生成 DTO，扩展字段对齐，兼容列留空时无参与人")
    void shouldMapValidRow() {
        TaskRowMapper.RowOutcome outcome = map(validValues());

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        TaskCreateDTO dto = outcome.getDto();
        assertEquals("登录页改版", dto.getTaskName());
        assertEquals("RW-20260301-001", dto.getTaskNo());
        assertEquals(1, dto.getItems().size(), "一行 = 一个需求项");
        assertEquals("需求项一", dto.getItems().get(0).getItemName());
        assertEquals(new BigDecimal("8.5"), dto.getItems().get(0).getWorkload());
        assertEquals("版本任务", dto.getTaskCategory());
        assertEquals("需求类", dto.getTaskType());
        assertEquals("有版本", dto.getVersionDesc(), "版本情况原样映射");
        assertEquals("科技部", dto.getLeadDeptName());
        assertEquals("归档", dto.getTaskSheetStatus(), "「任务单状态」应写入独立字段");
        assertEquals(0, new BigDecimal("5.0").compareTo(dto.getItems().get(0).getFuncWorkload()));
        assertEquals(0, new BigDecimal("1.5").compareTo(dto.getItems().get(0).getNonFuncWorkload()));
        assertEquals(0, new BigDecimal("12.5").compareTo(dto.getItems().get(0).getFunctionPoint()));
        assertNull(dto.getDescription(), "兼容列未填 → null");
        assertNull(dto.getPriority(), "兼容列未填 → null，由写服务兜成「中」");
        assertTrue(dto.getMembers().isEmpty(), "模板不含参与人，允许为空");
    }

    @Test
    @DisplayName("U-11 模板不含计划起止日期 → 不回填，保持为空（缺计划开始按测试版本时间前即开发中）")
    void shouldLeavePlanDatesEmptyWhenTemplateHasNone() {
        TaskRowMapper.RowOutcome outcome = map(validValues());

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        assertNull(outcome.getDto().getPlanStartDate(), "未填计划开始日期应保持 null，不再用测试版本时间回填");
        assertNull(outcome.getDto().getPlanEndDate(), "未填计划结束日期应保持 null，不再用投产时间回填");
    }

    @Test
    @DisplayName("U-12 兼容列填写计划起止日期 → 覆盖推导值")
    void shouldUseCompatPlanDatesWhenPresent() {
        Map<ExchangeColumn, String> values = validValues();
        values.put(ExchangeColumn.PLAN_START, "2026-03-01");
        values.put(ExchangeColumn.PLAN_END, "2026-03-10");
        TaskRowMapper.RowOutcome outcome = map(values);

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        assertEquals(LocalDate.of(2026, 3, 1), outcome.getDto().getPlanStartDate());
        assertEquals(LocalDate.of(2026, 3, 10), outcome.getDto().getPlanEndDate());
    }

    @Test
    @DisplayName("U-13 计划开始晚于计划结束 → 报顺序错误")
    void shouldRejectPlanOrderViolation() {
        Map<ExchangeColumn, String> values = validValues();
        values.put(ExchangeColumn.PLAN_START, "2026-03-20");
        values.put(ExchangeColumn.PLAN_END, "2026-03-10");
        TaskRowMapper.RowOutcome outcome = map(values);

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("计划开始日期不能晚于计划结束日期"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-14 任务编号缺失 → 报「不能为空」，不由系统补号")
    void shouldRejectMissingTaskNo() {
        Map<ExchangeColumn, String> values = validValues();
        values.remove(ExchangeColumn.TASK_NO);
        TaskRowMapper.RowOutcome outcome = map(values);

        assertTrue(outcome.isFailed());
        ImportFailureVO failure = outcome.getFailures().get(0);
        assertEquals("任务编号", failure.getColumn());
        assertEquals("不能为空", failure.getMessage());
    }

    @Test
    @DisplayName("U-15 任务编号超过 24 字符 → 报长度上限")
    void shouldRejectTooLongTaskNo() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.TASK_NO, "RW-20260301-0000000000000001");

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("不能超过 24 个字符"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-16 同一文件内可复用任务编号与任务名称（大任务下多个需求项）→ 两行均合法")
    void shouldAllowDuplicateTaskNoAndNameInFile() {
        assertFalse(map(validValues()).isFailed());

        Map<ExchangeColumn, String> second = validValues();
        second.put(ExchangeColumn.REQ_ITEM_NAME, "需求项二");
        TaskRowMapper.RowOutcome outcome = map(second);

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        assertEquals("RW-20260301-001", outcome.getDto().getTaskNo());
        assertEquals("登录页改版", outcome.getDto().getTaskName());
        assertEquals("需求项二", outcome.getDto().getItems().get(0).getItemName());
    }

    @Test
    @DisplayName("U-17 需求项名称缺失 → 报「不能为空」（需求项名称必填）")
    void shouldRejectMissingReqItemName() {
        Map<ExchangeColumn, String> values = validValues();
        values.put(ExchangeColumn.REQ_ITEM_NAME, "");
        TaskRowMapper.RowOutcome outcome = map(values);

        assertTrue(outcome.isFailed());
        ImportFailureVO failure = outcome.getFailures().get(0);
        assertEquals("需求项名称", failure.getColumn());
        assertEquals("不能为空", failure.getMessage());
    }

    @Test
    @DisplayName("U-18 总工作量 0.3 → 报「0.5 的整数倍」")
    void shouldRejectHalfStepViolation() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.WORKLOAD, "0.3");

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("0.5 的整数倍"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-18b 总工作量 0 → 合法（允许 0）")
    void shouldAllowZeroWorkload() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.WORKLOAD, "0");

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        assertEquals(0, BigDecimal.ZERO.compareTo(outcome.getDto().getItems().get(0).getWorkload()));
    }

    @Test
    @DisplayName("U-18c 总工作量 -1 → 报「必须在 0 ~ 9999.9 之间」")
    void shouldRejectNegativeWorkload() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.WORKLOAD, "-1");

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("0 ~ 9999.9"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-18d 明细工作量 0 → 合法（允许 0）")
    void shouldAllowZeroDetailWorkload() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.FUNC_WORKLOAD, "0");

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        assertEquals(0, BigDecimal.ZERO.compareTo(outcome.getDto().getItems().get(0).getFuncWorkload()));
    }

    @Test
    @DisplayName("U-19 总工作量 8.499999999 → 吸附成 8.5（浮点噪声不误杀）")
    void shouldSnapFloatNoise() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.WORKLOAD, "8.499999999");

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        assertEquals(0, new BigDecimal("8.5").compareTo(outcome.getDto().getItems().get(0).getWorkload()));
    }

    @Test
    @DisplayName("U-20 总工作量写「八天」→ 报「必须是数字」")
    void shouldRejectNonNumericWorkload() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.WORKLOAD, "八天");

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("必须是数字"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-21 总工作量留空 → 报「不能为空」")
    void shouldRejectEmptyWorkload() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.WORKLOAD, "");

        assertTrue(outcome.isFailed());
        assertEquals("总工作量", outcome.getFailures().get(0).getColumn());
        assertTrue(firstMessage(outcome).contains("不能为空"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-22 日期带时间（日期型单元格转出的文本）→ 只取日期部分")
    void shouldAcceptDateWithTime() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.FT_DATE, "2026-03-11 00:00:00");

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        assertEquals(LocalDate.of(2026, 3, 11), outcome.getDto().getFtDate());
    }

    @Test
    @DisplayName("U-23 日期写 2026/3/1 → 可解析")
    void shouldAcceptSlashDate() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.FT_DATE, "2026/3/1");

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        assertEquals(LocalDate.of(2026, 3, 1), outcome.getDto().getFtDate());
    }

    @Test
    @DisplayName("U-24 日期是 Excel 序列号 46000 → 换算成 1899-12-30 + 46000 天")
    void shouldConvertExcelSerial() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.FT_DATE, "46000");

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        assertEquals(LocalDate.of(1899, 12, 30).plusDays(46000), outcome.getDto().getFtDate());
    }

    @Test
    @DisplayName("U-25 日期写「2026年3月1日」→ 报格式不正确，不猜")
    void shouldRejectUnknownDateFormat() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.FT_DATE, "2026年3月1日");

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("日期格式不正确"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-26 必填日期留空 → 报「不能为空」而不是空指针")
    void shouldRejectEmptyRequiredDate() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.PROD_DATE, "");

        assertTrue(outcome.isFailed());
        ImportFailureVO failure = outcome.getFailures().get(0);
        assertEquals("投产时间", failure.getColumn());
        assertEquals("不能为空", failure.getMessage());
    }

    @Test
    @DisplayName("U-27 投产早于正式版本时间 → 报顺序错误")
    void shouldRejectMilestoneOrder() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.PROD_DATE, "2026-03-11");

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("不能早于"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-28 任务单状态：独立文本字段原样落 DTO，空值→null，超过 32 字报长度错误")
    void shouldMapTaskSheetStatus() {
        TaskRowMapper.RowOutcome blank = mapWith(ExchangeColumn.TASK_SHEET_STATUS, "");
        assertFalse(blank.isFailed(), blank.getFailures().toString());
        assertNull(blank.getDto().getTaskSheetStatus(), "任务单状态留空 → null");

        TaskRowMapper.RowOutcome byText = mapWith(ExchangeColumn.TASK_SHEET_STATUS, "归档");
        assertFalse(byText.isFailed(), byText.getFailures().toString());
        assertEquals("归档", byText.getDto().getTaskSheetStatus());

        StringBuilder tooLong = new StringBuilder();
        for (int i = 0; i < 33; i++) {
            tooLong.append('归');
        }
        TaskRowMapper.RowOutcome illegal = mapWith(ExchangeColumn.TASK_SHEET_STATUS, tooLong.toString());
        assertTrue(illegal.isFailed());
        assertTrue(firstMessage(illegal).contains("不能超过 32 个字符"), firstMessage(illegal));
    }

    @Test
    @DisplayName("U-29 明细工作量：负数/超小数位/非数字各报对应提示，合法值原样落 DTO")
    void shouldValidateDetailWorkloads() {
        TaskRowMapper.RowOutcome negative = mapWith(ExchangeColumn.FUNC_WORKLOAD, "-1");
        assertTrue(negative.isFailed());
        assertTrue(firstMessage(negative).contains("必须在 0 ~ 9999999.9 之间"), firstMessage(negative));

        TaskRowMapper.RowOutcome tooPrecise = mapWith(ExchangeColumn.NON_FUNC_WORKLOAD, "1.25");
        assertTrue(tooPrecise.isFailed());
        assertTrue(firstMessage(tooPrecise).contains("最多保留 1 位小数"), firstMessage(tooPrecise));

        TaskRowMapper.RowOutcome nonNumeric = mapWith(ExchangeColumn.CONTROL_WORKLOAD, "两天");
        assertTrue(nonNumeric.isFailed());
        assertTrue(firstMessage(nonNumeric).contains("必须是数字"), firstMessage(nonNumeric));

        TaskRowMapper.RowOutcome fpTooPrecise = mapWith(ExchangeColumn.FUNCTION_POINT, "1.234");
        assertTrue(fpTooPrecise.isFailed());
        assertTrue(firstMessage(fpTooPrecise).contains("最多保留 2 位小数"), firstMessage(fpTooPrecise));

        TaskRowMapper.RowOutcome ok = mapWith(ExchangeColumn.PERF_TEST_WORKLOAD, "2.5");
        assertFalse(ok.isFailed(), ok.getFailures().toString());
        assertEquals(0, new BigDecimal("2.5").compareTo(ok.getDto().getItems().get(0).getPerfTestWorkload()));
    }

    @Test
    @DisplayName("U-30 扩展文本列超长 → 报列名与字数上限")
    void shouldRejectTooLongText() {
        StringBuilder category = new StringBuilder();
        for (int i = 0; i < 33; i++) {
            category.append("类");
        }
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.TASK_CATEGORY, category.toString());

        assertTrue(outcome.isFailed());
        ImportFailureVO failure = outcome.getFailures().get(0);
        assertEquals("任务分类", failure.getColumn());
        assertTrue(failure.getMessage().contains("不能超过 32 个字符"), failure.getMessage());
    }

    @Test
    @DisplayName("U-31 兼容列参与人+负责人合法 → 生成参与人集合，负责人恰好一个")
    void shouldMapCompatMembers() {
        Map<ExchangeColumn, String> values = validValues();
        values.put(ExchangeColumn.MEMBERS, "张三;李四");
        values.put(ExchangeColumn.OWNER, "张三");
        TaskRowMapper.RowOutcome outcome = map(values);

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        TaskCreateDTO dto = outcome.getDto();
        assertEquals(2, dto.getMembers().size());
        assertEquals(1, dto.getMembers().stream().filter(m -> m.getIsOwner() == 1).count());
        assertEquals("p1", dto.getMembers().stream()
                .filter(m -> m.getIsOwner() == 1).findFirst().get().getPersonId());
    }

    @Test
    @DisplayName("U-32 兼容列只填参与人不填负责人 / 只填负责人不填参与人 → 各自明确报错")
    void shouldRejectIncompleteCompatMembers() {
        Map<ExchangeColumn, String> noOwner = validValues();
        noOwner.put(ExchangeColumn.MEMBERS, "张三;李四");
        TaskRowMapper.RowOutcome ownerMissing = map(noOwner);
        assertTrue(ownerMissing.isFailed());
        assertTrue(firstMessage(ownerMissing).contains("填写参与人时必须同时填写负责人"),
                firstMessage(ownerMissing));

        Map<ExchangeColumn, String> noMembers = validValues();
        noMembers.put(ExchangeColumn.OWNER, "张三");
        TaskRowMapper.RowOutcome membersMissing = map(noMembers);
        assertTrue(membersMissing.isFailed());
        assertTrue(firstMessage(membersMissing).contains("填写负责人时必须同时填写参与人"),
                firstMessage(membersMissing));
    }

    @Test
    @DisplayName("U-33 负责人不在参与人里 → 点名该负责人")
    void shouldRejectOwnerNotInMembers() {
        Map<ExchangeColumn, String> values = validValues();
        values.put(ExchangeColumn.MEMBERS, "张三;李四");
        values.put(ExchangeColumn.OWNER, "李四改");
        TaskRowMapper.RowOutcome outcome = map(values);

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("不在参与人列表"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-34 参与人含不存在的人 → 指出姓名")
    void shouldRejectUnknownPerson() {
        Map<ExchangeColumn, String> values = validValues();
        values.put(ExchangeColumn.MEMBERS, "张三;赵六");
        values.put(ExchangeColumn.OWNER, "张三");
        TaskRowMapper.RowOutcome outcome = map(values);

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("人员不存在：赵六"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-35 参与人是离场人员 → 拒绝（新建语义）")
    void shouldRejectDepartedPerson() {
        Map<ExchangeColumn, String> values = validValues();
        values.put(ExchangeColumn.MEMBERS, "张三;王五");
        values.put(ExchangeColumn.OWNER, "张三");
        TaskRowMapper.RowOutcome outcome = map(values);

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("已离场"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-36 优先级留空 → 交给写服务按「中」兜底（DTO 里为 null）")
    void shouldLeavePriorityNull() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.PRIORITY, "");

        assertFalse(outcome.isFailed(), outcome.getFailures().toString());
        assertNull(outcome.getDto().getPriority());
    }

    @Test
    @DisplayName("U-37 优先级写 5 → 报可填值")
    void shouldRejectInvalidPriority() {
        TaskRowMapper.RowOutcome outcome = mapWith(ExchangeColumn.PRIORITY, "5");

        assertTrue(outcome.isFailed());
        assertTrue(firstMessage(outcome).contains("高/中/低"), firstMessage(outcome));
    }

    @Test
    @DisplayName("U-38 一行多处错 → 一次全报（不 fail-fast）")
    void shouldCollectAllFailuresOfOneRow() {
        Map<ExchangeColumn, String> values = validValues();
        values.put(ExchangeColumn.WORKLOAD, "0.3");
        values.put(ExchangeColumn.MEMBERS, "张三;李四");
        values.put(ExchangeColumn.OWNER, "赵六");
        TaskRowMapper.RowOutcome outcome = map(values);

        assertTrue(outcome.isFailed());
        List<ImportFailureVO> failures = outcome.getFailures();
        assertEquals(2, failures.size(), failures.toString());
        assertTrue(failures.stream().anyMatch(f -> "总工作量".equals(f.getColumn())));
        assertTrue(failures.stream().anyMatch(f -> "负责人".equals(f.getColumn())));
    }

    @Test
    @DisplayName("U-39 版本情况必填且仅两个选项：空 → 不能为空；其他 → 报可填值；仅配合测试 → 合法")
    void shouldValidateVersionDescOptions() {
        TaskRowMapper.RowOutcome blank = mapWith(ExchangeColumn.VERSION_DESC, "");
        assertTrue(blank.isFailed());
        assertEquals("不能为空", firstMessage(blank));

        TaskRowMapper.RowOutcome illegal = mapWith(ExchangeColumn.VERSION_DESC, "无版本");
        assertTrue(illegal.isFailed());
        assertTrue(firstMessage(illegal).contains("有版本 / 仅配合测试"), firstMessage(illegal));

        TaskRowMapper.RowOutcome joint = mapWith(ExchangeColumn.VERSION_DESC, "仅配合测试");
        assertFalse(joint.isFailed(), joint.getFailures().toString());
        assertEquals("仅配合测试", joint.getDto().getVersionDesc());
    }

    private String firstMessage(TaskRowMapper.RowOutcome outcome) {
        return outcome.getFailures().get(0).getMessage();
    }
}
