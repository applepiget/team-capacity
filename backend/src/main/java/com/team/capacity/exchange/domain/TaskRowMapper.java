package com.team.capacity.exchange.domain;

import com.team.capacity.exchange.vo.ImportFailureVO;
import com.team.capacity.person.enums.PersonStatusEnum;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.task.dto.TaskCreateDTO;
import com.team.capacity.task.dto.TaskItemDTO;
import com.team.capacity.task.dto.TaskMemberDTO;
import com.team.capacity.task.enums.TaskPriorityEnum;
import com.team.capacity.task.enums.VersionDescEnum;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 行映射器：一行原始文本 + 人员快照 → {@link TaskCreateDTO} 或行级错误列表。
 *
 * <p>本类是「业务口径与任务写服务对齐」的唯一位置。写法上有两条硬约束：</p>
 * <ul>
 *   <li><b>不 fail-fast</b>：一行可能有几处错（工作量非法 + 负责人不在参与人里），
 *       一次全报出去，用户改一遍就能过；只报第一条意味着他要传 3 次才能改完 3 个错。</li>
 *   <li><b>所有类型转换的报错文案在这里产生</b>：转换失败的信息必须包含列名，
 *       而列名只有这一层知道（解析器只给「第 3 列」这种位置信息）。</li>
 * </ul>
 *
 * <p>模板字段口径（与《任务详情.xls》29 列一致）：任务编号、需求项名称必填（同一任务可有多行需求项，
 * 共用任务编号/名称）；总工作量、测试版本时间、正式版本时间、投产时间必填；模板不含计划起止日期，
 * 导入时保持为空（2026-12-18 口径调整）；参与人/负责人/优先级/描述为兼容列，可整列不存在。</p>
 */
public final class TaskRowMapper {

    /** 总工作量上限，与任务写服务 {@code validateWorkload} 同一口径 */
    private static final BigDecimal MAX_WORKLOAD = new BigDecimal("9999.9");

    /** 总工作量步进 */
    private static final BigDecimal WORKLOAD_STEP = new BigDecimal("0.5");

    /** 浮点噪声容差：只吸附「8.499999999」这类尾数，不掩盖真实错误（8.3 仍报错） */
    private static final BigDecimal WORKLOAD_EPSILON = new BigDecimal("0.000001");

    /** 明细工作量字段上限：team_task 对应列为 DECIMAL(8,1) */
    private static final BigDecimal DETAIL_WORKLOAD_MAX = new BigDecimal("9999999.9");

    /** 功能点数字段上限：team_task.function_point 列 DECIMAL(10,2) */
    private static final BigDecimal FUNCTION_POINT_MAX = new BigDecimal("99999999.99");

    /** 明细工作量小数位上限（DECIMAL(8,1)） */
    private static final int DETAIL_WORKLOAD_SCALE = 1;

    /** 功能点数小数位上限（DECIMAL(10,2)） */
    private static final int FUNCTION_POINT_SCALE = 2;

    /** 参与人分隔符：分号、逗号、顿号的中英文形式 */
    private static final String MEMBER_SEPARATOR_REGEX = "[;；,，、]";

    /** 任务名长度上限，与 team_task.task_name 列宽一致 */
    private static final int TASK_NAME_MAX_LENGTH = 100;

    /** 任务编号长度上限，与 team_task.task_no 列宽一致 */
    private static final int TASK_NO_MAX_LENGTH = 24;

    /** 描述长度上限 */
    private static final int DESCRIPTION_MAX_LENGTH = 1000;

    /** 扩展文本列长度上限，与 TaskCreateDTO 的 @Size 及列宽一致 */
    private static final int CATEGORY_MAX_LENGTH = 32;
    private static final int TYPE_MAX_LENGTH = 32;
    private static final int SOFTWARE_REQ_NO_MAX_LENGTH = 64;
    private static final int LEAD_DEPT_MAX_LENGTH = 100;
    private static final int LEAD_PRODUCT_MAX_LENGTH = 100;
    private static final int PLANNED_BATCH_MAX_LENGTH = 50;
    private static final int REQ_ITEM_MAX_LENGTH = 200;
    private static final int PRODUCT_EN_MAX_LENGTH = 100;
    private static final int IMPL_DEPT_MAX_LENGTH = 100;
    private static final int IMPL_TEAM_MAX_LENGTH = 100;

    /** Excel 日期序列号的合理区间：约 1954 年 ~ 2119 年 */
    private static final long SERIAL_MIN = 20000L;

    /** 序列号区间上界 */
    private static final long SERIAL_MAX = 80000L;

    /** Excel 序列号基准日：1900 日期系统的闰年缺陷由该基准吸收 */
    private static final LocalDate SERIAL_EPOCH = LocalDate.of(1899, 12, 30);

    /** 可接受的日期文本格式，按出现频率排序 */
    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ofPattern("yyyy-M-d"),
            DateTimeFormatter.ofPattern("yyyy/M/d"),
            DateTimeFormatter.ofPattern("yyyy.M.d"),
            DateTimeFormatter.ofPattern("yyyyMMdd"),
    };

    /** 任务单状态最大长度（team_task.task_sheet_status VARCHAR(32)） */
    private static final int TASK_SHEET_STATUS_MAX_LENGTH = 32;

    private TaskRowMapper() {
    }

    /**
     * 映射一行。
     *
     * <p>计划起止日期的推导规则：模板不含这两列（它们是既有产能口径的依赖列，表结构未删），
     * 若兼容列没有填写，则取 <b>计划开始 = 测试版本时间、计划结束 = 投产时间</b>——
     * 即「从最早的里程碑到最晚的里程碑」，与任务写服务「开始 ≤ 结束」的校验天然相容。</p>
     *
     * @param row       原始文本行
     * @param personMap 姓名 → 人员（含离场，由 M-01 批量提供；无参与人列时为空 map）
     * @return 映射结果：{@code dto} 非空表示这行可建，否则 {@code failures} 非空
     */
    public static RowOutcome map(TaskImportRow row, Map<String, PersonBriefVO> personMap) {
        int rowNum = row.getRowNum();
        List<ImportFailureVO> failures = new ArrayList<>();

        String taskName = row.getTaskName();
        validateTaskName(taskName, rowNum, failures);
        String taskNo = row.getTaskNo();
        validateTaskNo(taskNo, rowNum, failures);

        validateTextLength(row.getTaskCategory(), ExchangeColumn.TASK_CATEGORY, CATEGORY_MAX_LENGTH, rowNum, failures);
        validateTextLength(row.getTaskType(), ExchangeColumn.TASK_TYPE, TYPE_MAX_LENGTH, rowNum, failures);
        validateTextLength(row.getSoftwareCenterReqNo(), ExchangeColumn.SOFTWARE_CENTER_REQ_NO,
                SOFTWARE_REQ_NO_MAX_LENGTH, rowNum, failures);
        validateTextLength(row.getLeadDeptName(), ExchangeColumn.LEAD_DEPT_NAME, LEAD_DEPT_MAX_LENGTH, rowNum, failures);
        validateTextLength(row.getLeadProductName(), ExchangeColumn.LEAD_PRODUCT_NAME,
                LEAD_PRODUCT_MAX_LENGTH, rowNum, failures);
        validateTextLength(row.getPlannedBatch(), ExchangeColumn.PLANNED_BATCH, PLANNED_BATCH_MAX_LENGTH, rowNum, failures);
        validateTextLength(row.getTaskSheetStatus(), ExchangeColumn.TASK_SHEET_STATUS, TASK_SHEET_STATUS_MAX_LENGTH,
                rowNum, failures);
        validateReqItemName(row.getReqItemName(), rowNum, failures);
        validateTextLength(row.getProductEnName(), ExchangeColumn.PRODUCT_EN_NAME, PRODUCT_EN_MAX_LENGTH, rowNum, failures);
        validateVersionDesc(row.getVersionDesc(), rowNum, failures);
        validateTextLength(row.getImplDeptName(), ExchangeColumn.IMPL_DEPT_NAME, IMPL_DEPT_MAX_LENGTH, rowNum, failures);
        validateTextLength(row.getImplTeamName(), ExchangeColumn.IMPL_TEAM_NAME, IMPL_TEAM_MAX_LENGTH, rowNum, failures);
        validateTextLength(row.getDescription(), ExchangeColumn.DESCRIPTION, DESCRIPTION_MAX_LENGTH, rowNum, failures);

        BigDecimal workload = parseWorkload(row.getWorkload(), rowNum, failures);
        BigDecimal funcWorkload = parseOptionalDecimal(row.getFuncWorkload(), ExchangeColumn.FUNC_WORKLOAD,
                DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE, rowNum, failures);
        BigDecimal nonFuncWorkload = parseOptionalDecimal(row.getNonFuncWorkload(), ExchangeColumn.NON_FUNC_WORKLOAD,
                DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE, rowNum, failures);
        BigDecimal controlWorkload = parseOptionalDecimal(row.getControlWorkload(), ExchangeColumn.CONTROL_WORKLOAD,
                DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE, rowNum, failures);
        BigDecimal vendorFuncWorkload = parseOptionalDecimal(row.getVendorFuncWorkload(),
                ExchangeColumn.VENDOR_FUNC_WORKLOAD, DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE, rowNum, failures);
        BigDecimal vendorNonFuncWorkload = parseOptionalDecimal(row.getVendorNonFuncWorkload(),
                ExchangeColumn.VENDOR_NON_FUNC_WORKLOAD, DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE, rowNum, failures);
        BigDecimal branchFuncWorkload = parseOptionalDecimal(row.getBranchFuncWorkload(),
                ExchangeColumn.BRANCH_FUNC_WORKLOAD, DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE, rowNum, failures);
        BigDecimal branchNonFuncWorkload = parseOptionalDecimal(row.getBranchNonFuncWorkload(),
                ExchangeColumn.BRANCH_NON_FUNC_WORKLOAD, DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE, rowNum, failures);
        BigDecimal functionPoint = parseOptionalDecimal(row.getFunctionPoint(), ExchangeColumn.FUNCTION_POINT,
                FUNCTION_POINT_MAX, FUNCTION_POINT_SCALE, rowNum, failures);
        BigDecimal funcTestWorkload = parseOptionalDecimal(row.getFuncTestWorkload(),
                ExchangeColumn.FUNC_TEST_WORKLOAD, DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE, rowNum, failures);
        BigDecimal nonFuncTestWorkload = parseOptionalDecimal(row.getNonFuncTestWorkload(),
                ExchangeColumn.NON_FUNC_TEST_WORKLOAD, DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE, rowNum, failures);
        BigDecimal perfTestWorkload = parseOptionalDecimal(row.getPerfTestWorkload(),
                ExchangeColumn.PERF_TEST_WORKLOAD, DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE, rowNum, failures);

        LocalDate ftDate = parseDate(row.getFtDate(), ExchangeColumn.FT_DATE, true, rowNum, failures);
        LocalDate releaseDate = parseDate(row.getReleaseDate(), ExchangeColumn.RELEASE_DATE, true, rowNum, failures);
        LocalDate prodDate = parseDate(row.getProdDate(), ExchangeColumn.PROD_DATE, true, rowNum, failures);
        LocalDate planStart = parseDate(row.getPlanStartDate(), ExchangeColumn.PLAN_START, false, rowNum, failures);
        LocalDate planEnd = parseDate(row.getPlanEndDate(), ExchangeColumn.PLAN_END, false, rowNum, failures);
        // 模板不含计划开始/结束日期：未填就保持为空，不再用「测试版本时间 ~ 投产时间」回填，
        // 否则任务在测试版本时间之前会被判成「待开始」且跳过「开发中」（2026-12-18 口径调整）
        validateDateOrder(planStart, planEnd, ftDate, releaseDate, prodDate, rowNum, failures);

        Integer priority = parsePriority(row.getPriority(), rowNum, failures);
        List<TaskMemberDTO> members = parseMembers(row, personMap, failures);

        if (!failures.isEmpty()) {
            return RowOutcome.failed(failures);
        }

        TaskCreateDTO dto = new TaskCreateDTO();
        dto.setTaskNo(taskNo);
        dto.setTaskName(taskName);
        dto.setTaskCategory(emptyToNull(row.getTaskCategory()));
        dto.setTaskType(emptyToNull(row.getTaskType()));
        dto.setSoftwareCenterReqNo(emptyToNull(row.getSoftwareCenterReqNo()));
        dto.setLeadDeptName(emptyToNull(row.getLeadDeptName()));
        dto.setLeadProductName(emptyToNull(row.getLeadProductName()));
        dto.setPlannedBatch(emptyToNull(row.getPlannedBatch()));
        dto.setTaskSheetStatus(emptyToNull(row.getTaskSheetStatus()));
        dto.setProductEnName(emptyToNull(row.getProductEnName()));
        dto.setVersionDesc(emptyToNull(row.getVersionDesc()));
        dto.setImplDeptName(emptyToNull(row.getImplDeptName()));
        dto.setImplTeamName(emptyToNull(row.getImplTeamName()));
        dto.setDescription(emptyToNull(row.getDescription()));
        dto.setPlanStartDate(planStart);
        dto.setPlanEndDate(planEnd);
        dto.setFtDate(ftDate);
        dto.setReleaseDate(releaseDate);
        dto.setProdDate(prodDate);
        // 一行 = 一个需求项：工作量与明细字段全部落到需求项，任务级工作量由写服务按需求项汇总
        TaskItemDTO item = new TaskItemDTO();
        item.setItemName(row.getReqItemName());
        item.setWorkload(workload);
        item.setFuncWorkload(funcWorkload);
        item.setNonFuncWorkload(nonFuncWorkload);
        item.setControlWorkload(controlWorkload);
        item.setVendorFuncWorkload(vendorFuncWorkload);
        item.setVendorNonFuncWorkload(vendorNonFuncWorkload);
        item.setBranchFuncWorkload(branchFuncWorkload);
        item.setBranchNonFuncWorkload(branchNonFuncWorkload);
        item.setFunctionPoint(functionPoint);
        item.setFuncTestWorkload(funcTestWorkload);
        item.setNonFuncTestWorkload(nonFuncTestWorkload);
        item.setPerfTestWorkload(perfTestWorkload);
        dto.setItems(new ArrayList<>(Collections.singletonList(item)));
        dto.setPriority(priority);
        dto.setMembers(members);
        return RowOutcome.succeeded(dto);
    }

    /**
     * 需求项名称校验：必填、长度。
     *
     * <p>导入时一行即一个需求项，需求项名称缺失会让同一任务下的需求项无法区分，因此必填。</p>
     */
    private static void validateReqItemName(String reqItemName, int rowNum, List<ImportFailureVO> failures) {
        if (reqItemName.isEmpty()) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.REQ_ITEM_NAME.getHeader(), "不能为空"));
            return;
        }
        if (reqItemName.length() > REQ_ITEM_MAX_LENGTH) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.REQ_ITEM_NAME.getHeader(),
                    "不能超过 " + REQ_ITEM_MAX_LENGTH + " 个字符"));
        }
    }

    /**
     * 任务名校验：非空、长度。
     *
     * <p>任务名称允许重复：一个「任务」是大任务，其下按「需求项名称」拆小任务，
     * 多条记录可以共用同一个任务名称，因此这里不再做文件内重复判定。</p>
     */
    private static void validateTaskName(String taskName, int rowNum, List<ImportFailureVO> failures) {
        if (taskName.isEmpty()) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.TASK_NAME.getHeader(), "不能为空"));
            return;
        }
        if (taskName.length() > TASK_NAME_MAX_LENGTH) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.TASK_NAME.getHeader(),
                    "不能超过 " + TASK_NAME_MAX_LENGTH + " 个字符"));
        }
    }

    /**
     * 任务编号校验：非空、长度。
     *
     * <p>编号由模板提供，缺失时必须明确报「不能为空」而不是由系统补一个；
     * 编号允许重复（大任务下多个需求项共用同一个编号），因此不做重复判定。</p>
     */
    private static void validateTaskNo(String taskNo, int rowNum, List<ImportFailureVO> failures) {
        if (taskNo.isEmpty()) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.TASK_NO.getHeader(), "不能为空"));
            return;
        }
        if (taskNo.length() > TASK_NO_MAX_LENGTH) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.TASK_NO.getHeader(),
                    "不能超过 " + TASK_NO_MAX_LENGTH + " 个字符"));
        }
    }

    private static void validateTextLength(String text, ExchangeColumn column, int maxLength, int rowNum,
                                           List<ImportFailureVO> failures) {
        if (text.length() > maxLength) {
            failures.add(new ImportFailureVO(rowNum, column.getHeader(), "不能超过 " + maxLength + " 个字符"));
        }
    }

    /**
     * 版本情况校验：必填，且只能填写枚举中的两个选项之一。
     *
     * @param versionDesc 单元格文本（已 trim）
     * @param rowNum      Excel 行号
     * @param failures    失败收集器
     */
    private static void validateVersionDesc(String versionDesc, int rowNum, List<ImportFailureVO> failures) {
        ExchangeColumn column = ExchangeColumn.VERSION_DESC;
        if (versionDesc.isEmpty()) {
            failures.add(new ImportFailureVO(rowNum, column.getHeader(), "不能为空"));
            return;
        }
        if (!VersionDescEnum.isValid(versionDesc)) {
            failures.add(new ImportFailureVO(rowNum, column.getHeader(),
                    "只能填写：" + VersionDescEnum.allowedText()));
        }
    }

    /**
     * 总工作量解析。
     *
     * <p>用 {@code new BigDecimal(text)} 而不是 {@code new BigDecimal(double)}：
     * 后者对 8.5 会得到 8.499999999999998，随后被判定「不是 0.5 的整数倍」——
     * 用户看着单元格里写着 8.5 却被拒，这种错误无法解释。</p>
     */
    private static BigDecimal parseWorkload(String text, int rowNum, List<ImportFailureVO> failures) {
        String column = ExchangeColumn.WORKLOAD.getHeader();
        if (text.isEmpty()) {
            failures.add(new ImportFailureVO(rowNum, column, "不能为空"));
            return null;
        }
        BigDecimal value;
        try {
            value = new BigDecimal(text.replace(",", "").trim());
        } catch (NumberFormatException e) {
            failures.add(new ImportFailureVO(rowNum, column, "必须是数字，如 8.5"));
            return null;
        }

        value = snapToStep(value);

        if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(MAX_WORKLOAD) > 0) {
            failures.add(new ImportFailureVO(rowNum, column, "必须在 0 ~ 9999.9 之间"));
            return null;
        }
        if (value.remainder(WORKLOAD_STEP).compareTo(BigDecimal.ZERO) != 0) {
            failures.add(new ImportFailureVO(rowNum, column, "必须是 0.5 的整数倍"));
            return null;
        }
        return value;
    }

    /**
     * 选填数值列解析：空值返回 null（表示「未填写」，不写 0）。
     *
     * @param text     单元格文本
     * @param column   列定义，用于报错
     * @param max      列可存最大值，与 DDL 精度一致
     * @param maxScale 小数位上限，与 DDL 精度一致
     * @param rowNum   Excel 行号
     * @param failures 失败收集器
     * @return 解析结果；空或非法时返回 null
     */
    private static BigDecimal parseOptionalDecimal(String text, ExchangeColumn column, BigDecimal max, int maxScale,
                                                   int rowNum, List<ImportFailureVO> failures) {
        if (text.isEmpty()) {
            return null;
        }
        BigDecimal value;
        try {
            value = new BigDecimal(text.replace(",", "").trim());
        } catch (NumberFormatException e) {
            failures.add(new ImportFailureVO(rowNum, column.getHeader(), "必须是数字，如 8.5"));
            return null;
        }
        if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(max) > 0) {
            failures.add(new ImportFailureVO(rowNum, column.getHeader(),
                    "必须在 0 ~ " + max.toPlainString() + " 之间"));
            return null;
        }
        if (value.stripTrailingZeros().scale() > maxScale) {
            failures.add(new ImportFailureVO(rowNum, column.getHeader(), "最多保留 " + maxScale + " 位小数"));
            return null;
        }
        return value;
    }

    /**
     * 把浮点噪声吸附到最近的 0.5 倍数上。
     *
     * <p>只在「与最近倍数相差小于 1e-6」时才吸附：这个容差足够吸收 IEEE754 尾数，
     * 又远小于 0.5 的步进，所以 8.3 依旧报错，不会被宽容成 8.5。</p>
     */
    private static BigDecimal snapToStep(BigDecimal value) {
        BigDecimal doubled = value.multiply(new BigDecimal("2"));
        BigDecimal rounded = doubled.setScale(0, RoundingMode.HALF_UP);
        if (doubled.subtract(rounded).abs().compareTo(WORKLOAD_EPSILON) < 0) {
            return rounded.divide(new BigDecimal("2"));
        }
        return value;
    }

    /**
     * 日期解析：先按文本格式，再按 Excel 序列号兜底。
     *
     * <p>序列号兜底是必要的：easyexcel 3.0.5 会把日期型单元格按<b>单元格格式</b>转成文本，
     * 格式由用户决定，`m月d日` 这类格式转出来的文本无法按标准格式解析；
     * 但用户如果把日期列设成「常规」，拿到的就是 `45000` 这样的纯数字。
     * 两条路都兜住，才不至于「用了日期格式的用户整批失败」。</p>
     *
     * <p>纯数字但不在合理区间时<b>报错而不是猜</b>：把 2026 猜成某一天，错了没人会发现。</p>
     *
     * @param text     单元格文本
     * @param column   列定义
     * @param required 是否必填；选填列为空直接返回 null
     * @param rowNum   Excel 行号
     * @param failures 失败收集器
     * @return 日期；为空或非法时返回 null
     */
    private static LocalDate parseDate(String text, ExchangeColumn column, boolean required, int rowNum,
                                       List<ImportFailureVO> failures) {
        if (text.isEmpty()) {
            if (required) {
                failures.add(new ImportFailureVO(rowNum, column.getHeader(), "不能为空"));
            }
            return null;
        }
        String datePart = stripTimePart(text);
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return LocalDate.parse(datePart, formatter);
            } catch (DateTimeParseException ignored) {
                // 继续试下一种格式
            }
        }
        LocalDate fromSerial = fromExcelSerial(datePart);
        if (fromSerial != null) {
            return fromSerial;
        }
        failures.add(new ImportFailureVO(rowNum, column.getHeader(),
                "日期格式不正确，支持 2026-03-01 / 2026/3/1 / 2026.3.1 或 Excel 日期格式"));
        return null;
    }

    /**
     * 去掉时间部分：日期型单元格常被格式化成 {@code 2026-12-08 16:42:08}。
     *
     * @param text 原始文本
     * @return 仅日期部分
     */
    private static String stripTimePart(String text) {
        String result = text;
        int space = result.indexOf(' ');
        if (space > 0) {
            result = result.substring(0, space);
        }
        int iso = result.indexOf('T');
        if (iso > 0) {
            result = result.substring(0, iso);
        }
        return result;
    }

    /**
     * 按 Excel 序列号换算日期。
     *
     * @param text 纯数字文本
     * @return 日期；不在合理区间或不是数字时返回 null
     */
    private static LocalDate fromExcelSerial(String text) {
        if (!text.matches("\\d+(\\.\\d+)?")) {
            return null;
        }
        BigDecimal serial = new BigDecimal(text);
        if (serial.compareTo(new BigDecimal(SERIAL_MIN)) < 0 || serial.compareTo(new BigDecimal(SERIAL_MAX)) > 0) {
            return null;
        }
        return SERIAL_EPOCH.plusDays(serial.longValue());
    }

    /**
     * 日期先后顺序校验，与任务写服务 {@code validateFields} 同口径。
     */
    private static void validateDateOrder(LocalDate planStart, LocalDate planEnd, LocalDate ftDate,
                                          LocalDate releaseDate, LocalDate prodDate, int rowNum,
                                          List<ImportFailureVO> failures) {
        if (planStart != null && planEnd != null && planStart.isAfter(planEnd)) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.PLAN_START.getHeader(),
                    "计划开始日期不能晚于计划结束日期"));
        }
        if (ftDate != null && releaseDate != null && ftDate.isAfter(releaseDate)) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.RELEASE_DATE.getHeader(),
                    "正式版本时间不能早于测试版本时间"));
        }
        if (releaseDate != null && prodDate != null && releaseDate.isAfter(prodDate)) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.PROD_DATE.getHeader(),
                    "投产时间不能早于正式版本时间"));
        }
    }

    /**
     * 优先级解析：高/中/低 或 1/2/3，空值按「中」。
     *
     * @return 优先级码；空值返回 null，由任务写服务的 {@code normalizePriority} 兜成「中」
     */
    private static Integer parsePriority(String text, int rowNum, List<ImportFailureVO> failures) {
        if (text.isEmpty()) {
            return null;
        }
        for (TaskPriorityEnum priority : TaskPriorityEnum.values()) {
            if (priority.getDesc().equals(text)
                    || String.valueOf(priority.getCode()).equals(text)) {
                return priority.getCode();
            }
        }
        failures.add(new ImportFailureVO(rowNum, ExchangeColumn.PRIORITY.getHeader(),
                "优先级只能填 高/中/低 或 1/2/3"));
        return null;
    }

    /**
     * 参与人与负责人解析（兼容列，可整列为空）。
     *
     * <p>离场人员按<b>新建语义</b>一律拒绝：导入是建新任务，不是维护历史任务，
     * 历史任务里保留离场参与人是合理的，新建却把离场的人拉进来则是错的。</p>
     *
     * <p>模板不含这两列：两列都空 → 返回空列表（任务暂无参与人/负责人，写库时 owner 置空）；
     * 填了参与人则负责人必填且必须出现在参与人里，与任务写服务的「必须且只能有一个负责人」一致。</p>
     */
    private static List<TaskMemberDTO> parseMembers(TaskImportRow row, Map<String, PersonBriefVO> personMap,
                                                    List<ImportFailureVO> failures) {
        String memberText = row.getMembers();
        String ownerText = row.getOwner();
        String column = ExchangeColumn.MEMBERS.getHeader();
        int rowNum = row.getRowNum();

        if (memberText.isEmpty()) {
            if (!ownerText.isEmpty()) {
                failures.add(new ImportFailureVO(rowNum, ExchangeColumn.OWNER.getHeader(),
                        "填写负责人时必须同时填写参与人"));
            }
            return new ArrayList<>();
        }

        Set<String> names = new LinkedHashSet<>();
        Set<String> duplicated = new HashSet<>();
        for (String part : memberText.split(MEMBER_SEPARATOR_REGEX)) {
            String name = part.trim();
            if (name.isEmpty()) {
                continue;
            }
            if (!names.add(name)) {
                duplicated.add(name);
            }
        }
        for (String name : duplicated) {
            failures.add(new ImportFailureVO(rowNum, column, "参与人重复：" + name));
        }
        if (names.isEmpty()) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.OWNER.getHeader(),
                    "填写负责人时必须同时填写参与人"));
            return new ArrayList<>();
        }

        if (ownerText.isEmpty()) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.OWNER.getHeader(),
                    "填写参与人时必须同时填写负责人"));
        } else if (!names.contains(ownerText)) {
            failures.add(new ImportFailureVO(rowNum, ExchangeColumn.OWNER.getHeader(),
                    "负责人「" + ownerText + "」不在参与人列表中"));
        }

        List<TaskMemberDTO> members = new ArrayList<>(names.size());
        for (String name : names) {
            PersonBriefVO person = personMap.get(name);
            if (person == null) {
                failures.add(new ImportFailureVO(rowNum, column, "人员不存在：" + name));
                continue;
            }
            if (!PersonStatusEnum.ON_DUTY.getCode().equals(person.getStatus())) {
                String label = PersonStatusEnum.LEAVE.getCode().equals(person.getStatus()) ? "请假人员" : "已离场人员";
                failures.add(new ImportFailureVO(rowNum, column, label + "不能作为参与人：" + name));
                continue;
            }
            TaskMemberDTO member = new TaskMemberDTO();
            member.setPersonId(person.getPersonId());
            member.setIsOwner(name.equals(ownerText) ? 1 : 0);
            members.add(member);
        }
        return members;
    }

    private static String emptyToNull(String text) {
        return text == null || text.isEmpty() ? null : text;
    }

    /**
     * 一行的映射结果。
     */
    public static final class RowOutcome {

        private final TaskCreateDTO dto;

        private final List<ImportFailureVO> failures;

        private RowOutcome(TaskCreateDTO dto, List<ImportFailureVO> failures) {
            this.dto = dto;
            this.failures = failures;
        }

        static RowOutcome succeeded(TaskCreateDTO dto) {
            return new RowOutcome(dto, new ArrayList<>());
        }

        static RowOutcome failed(List<ImportFailureVO> failures) {
            return new RowOutcome(null, failures);
        }

        public TaskCreateDTO getDto() {
            return dto;
        }

        public List<ImportFailureVO> getFailures() {
            return failures;
        }

        public boolean isFailed() {
            return dto == null;
        }
    }
}
