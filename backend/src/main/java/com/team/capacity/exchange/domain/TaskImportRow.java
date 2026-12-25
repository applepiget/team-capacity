package com.team.capacity.exchange.domain;

import lombok.Getter;

import java.util.Map;

/**
 * 导入的一行原始文本：所有列都保持 {@code String}，不做任何类型转换。
 *
 * <p>为什么不在这里就转成 {@code BigDecimal} / {@code LocalDate}：
 * 这一层的职责是「把 Excel 单元格变成字符串」，转换失败要产出<b>能让人直接改</b>的提示
 * （「总工作量必须是 0.5 的整数倍」），而那种提示需要知道列名与行号，
 * 属于 {@link TaskRowMapper} 的职责。保持纯字符串也让这一层可以脱离业务规则单测。</p>
 *
 * <p>字段分为两组：前 29 个对应模板列（{@link ExchangeColumn.Kind#TEMPLATE}），
 * 后 6 个对应兼容列（老模板/自加列，缺失时为空串）。</p>
 */
@Getter
public final class TaskImportRow {

    /** Excel 行号（表头为 1，第一条数据为 2），报错时直接给用户看 */
    private final int rowNum;

    // -------------------- 模板列 --------------------

    private final String taskName;

    private final String taskNo;

    private final String taskCategory;

    private final String taskType;

    private final String softwareCenterReqNo;

    private final String leadDeptName;

    private final String leadProductName;

    private final String plannedBatch;

    private final String taskSheetStatus;

    private final String reqItemName;

    private final String productEnName;

    private final String versionDesc;

    private final String implDeptName;

    private final String implTeamName;

    private final String ftDate;

    private final String releaseDate;

    private final String prodDate;

    private final String workload;

    private final String funcWorkload;

    private final String nonFuncWorkload;

    private final String controlWorkload;

    private final String vendorFuncWorkload;

    private final String vendorNonFuncWorkload;

    private final String branchFuncWorkload;

    private final String branchNonFuncWorkload;

    private final String functionPoint;

    private final String funcTestWorkload;

    private final String nonFuncTestWorkload;

    private final String perfTestWorkload;

    // -------------------- 兼容列 --------------------

    private final String description;

    private final String planStartDate;

    private final String planEndDate;

    private final String priority;

    private final String members;

    private final String owner;

    /**
     * 由「列 → 文本」映射构造一行，缺失的列按空串处理。
     *
     * @param rowNum Excel 行号
     * @param values 列 → 单元格文本
     */
    public TaskImportRow(int rowNum, Map<ExchangeColumn, String> values) {
        this.rowNum = rowNum;
        this.taskName = text(values, ExchangeColumn.TASK_NAME);
        this.taskNo = text(values, ExchangeColumn.TASK_NO);
        this.taskCategory = text(values, ExchangeColumn.TASK_CATEGORY);
        this.taskType = text(values, ExchangeColumn.TASK_TYPE);
        this.softwareCenterReqNo = text(values, ExchangeColumn.SOFTWARE_CENTER_REQ_NO);
        this.leadDeptName = text(values, ExchangeColumn.LEAD_DEPT_NAME);
        this.leadProductName = text(values, ExchangeColumn.LEAD_PRODUCT_NAME);
        this.plannedBatch = text(values, ExchangeColumn.PLANNED_BATCH);
        this.taskSheetStatus = text(values, ExchangeColumn.TASK_SHEET_STATUS);
        this.reqItemName = text(values, ExchangeColumn.REQ_ITEM_NAME);
        this.productEnName = text(values, ExchangeColumn.PRODUCT_EN_NAME);
        this.versionDesc = text(values, ExchangeColumn.VERSION_DESC);
        this.implDeptName = text(values, ExchangeColumn.IMPL_DEPT_NAME);
        this.implTeamName = text(values, ExchangeColumn.IMPL_TEAM_NAME);
        this.ftDate = text(values, ExchangeColumn.FT_DATE);
        this.releaseDate = text(values, ExchangeColumn.RELEASE_DATE);
        this.prodDate = text(values, ExchangeColumn.PROD_DATE);
        this.workload = text(values, ExchangeColumn.WORKLOAD);
        this.funcWorkload = text(values, ExchangeColumn.FUNC_WORKLOAD);
        this.nonFuncWorkload = text(values, ExchangeColumn.NON_FUNC_WORKLOAD);
        this.controlWorkload = text(values, ExchangeColumn.CONTROL_WORKLOAD);
        this.vendorFuncWorkload = text(values, ExchangeColumn.VENDOR_FUNC_WORKLOAD);
        this.vendorNonFuncWorkload = text(values, ExchangeColumn.VENDOR_NON_FUNC_WORKLOAD);
        this.branchFuncWorkload = text(values, ExchangeColumn.BRANCH_FUNC_WORKLOAD);
        this.branchNonFuncWorkload = text(values, ExchangeColumn.BRANCH_NON_FUNC_WORKLOAD);
        this.functionPoint = text(values, ExchangeColumn.FUNCTION_POINT);
        this.funcTestWorkload = text(values, ExchangeColumn.FUNC_TEST_WORKLOAD);
        this.nonFuncTestWorkload = text(values, ExchangeColumn.NON_FUNC_TEST_WORKLOAD);
        this.perfTestWorkload = text(values, ExchangeColumn.PERF_TEST_WORKLOAD);
        this.description = text(values, ExchangeColumn.DESCRIPTION);
        this.planStartDate = text(values, ExchangeColumn.PLAN_START);
        this.planEndDate = text(values, ExchangeColumn.PLAN_END);
        this.priority = text(values, ExchangeColumn.PRIORITY);
        this.members = text(values, ExchangeColumn.MEMBERS);
        this.owner = text(values, ExchangeColumn.OWNER);
    }

    /**
     * 整行是否没有任何内容：所有导入可识别的列（模板列 + 兼容列）都为空。
     *
     * <p>判据取<b>全部导入列</b>而不是只看必填列：用户常在选填列留一句备注却忘删整行，
     * 若只看必填列，这行会被当成有效数据并以「任务名称不能为空」失败；
     * 但若反过来漏掉某个选填列，又会让「只填了一列」的行被静默跳过、错误看不见。
     * 以「全空」为准，两端都兜住。</p>
     *
     * @return true 表示所有导入列都为空，应跳过且不计数
     */
    public boolean isBlankAll() {
        for (String value : allValues()) {
            if (value != null && !value.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private String[] allValues() {
        return new String[]{
                taskName, taskNo, taskCategory, taskType, softwareCenterReqNo, leadDeptName,
                leadProductName, plannedBatch, taskSheetStatus, reqItemName, productEnName, versionDesc,
                implDeptName, implTeamName, ftDate, releaseDate, prodDate, workload,
                funcWorkload, nonFuncWorkload, controlWorkload, vendorFuncWorkload, vendorNonFuncWorkload,
                branchFuncWorkload, branchNonFuncWorkload, functionPoint, funcTestWorkload,
                nonFuncTestWorkload, perfTestWorkload, description, planStartDate, planEndDate,
                priority, members, owner
        };
    }

    private static String text(Map<ExchangeColumn, String> values, ExchangeColumn column) {
        String value = values.get(column);
        return value == null ? "" : value.trim();
    }
}
