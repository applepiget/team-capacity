package com.team.capacity.exchange.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 数据交换列定义：<b>模板下载、导入解析、导出表头三处的唯一来源</b>。
 *
 * <p>为什么必须收敛到一个枚举：这三处各写一份 {@code "总工作量"} 字面量，
 * 改一次列名就会漂移，而漂移的表现是「下载的模板能填、导入却报缺列」——
 * 这种错只会在用户手里出现，开发自测（自己手写的表头）永远碰不到。</p>
 *
 * <p>列分为三类（见 {@link Kind}）：</p>
 * <ul>
 *   <li><b>模板列</b>（{@code TEMPLATE}）：29 列，顺序与《任务详情.xls》表头一致，
 *       模板下载只写这些列，导入时缺必填列直接报文件级错误；</li>
 *   <li><b>兼容列</b>（{@code COMPAT}）：不在新模板里，但导入时仍能识别（老模板、用户自加列），
 *       导出时也会带上，保证「导出文件能原样再导入」；</li>
 *   <li><b>仅导出列</b>（{@code EXPORT_ONLY}）：如更新时间，只出现在导出结果里。</li>
 * </ul>
 *
 * <p>为什么不用 easyexcel 的 {@code @ExcelProperty}：注解值是<b>编译期字面量</b>，
 * 列名一旦写上，就在注解和本枚举里各存一份，正好制造本类要消灭的漂移。
 * 读侧走 {@code Map<Integer, String>} 无模型模式，表头到列的映射由 {@link #resolve(String)} 完成。</p>
 *
 * <p>为什么别名表只增不改、不做模糊匹配：「计划开始」与「计划结束」只差一个字，
 * 模糊匹配会让两者互相命中，把日期写错列还不报错。用户写「功能测试版日期」这类旧表头
 * 是常态，所以留一张精确别名表，能省掉一轮「上传 → 报缺列 → 改表头 → 再传」。</p>
 */
public enum ExchangeColumn {

    // ==================== 模板列（29 列，顺序即《任务详情.xls》列序） ====================

    /** 任务名称 */
    TASK_NAME("任务名称", true, 30, Kind.TEMPLATE),

    /** 任务编号，手工录入/模板提供，全局唯一，创建后不可修改 */
    TASK_NO("任务编号", true, 22, Kind.TEMPLATE),

    /** 任务分类 */
    TASK_CATEGORY("任务分类", false, 16, Kind.TEMPLATE),

    /** 任务类型 */
    TASK_TYPE("任务类型", false, 16, Kind.TEMPLATE),

    /** 软件中心需求编号 */
    SOFTWARE_CENTER_REQ_NO("软件中心需求编号", false, 24, Kind.TEMPLATE),

    /** 牵头部门 */
    LEAD_DEPT_NAME("牵头部门", false, 20, Kind.TEMPLATE),

    /** 牵头产品 */
    LEAD_PRODUCT_NAME("牵头产品", false, 20, Kind.TEMPLATE),

    /** 拟定批次 */
    PLANNED_BATCH("拟定批次", false, 14, Kind.TEMPLATE),

    /** 任务单状态（如 归档；与任务流转状态 status 无关） */
    TASK_SHEET_STATUS("任务单状态", false, 14, Kind.TEMPLATE, "状态"),

    /** 需求项名称（必填：一行即一个需求项） */
    REQ_ITEM_NAME("需求项名称", true, 28, Kind.TEMPLATE),

    /** 产品英文名称 */
    PRODUCT_EN_NAME("产品英文名称", false, 24, Kind.TEMPLATE),

    /** 版本情况（必填，二选一：有版本 / 仅配合测试） */
    VERSION_DESC("版本情况", true, 20, Kind.TEMPLATE),

    /** 实施部门名称 */
    IMPL_DEPT_NAME("实施部门名称", false, 20, Kind.TEMPLATE),

    /** 实施团队名称 */
    IMPL_TEAM_NAME("实施团队名称", false, 20, Kind.TEMPLATE),

    /** 测试版本时间（映射 ft_date） */
    FT_DATE("测试版本时间", true, 18, Kind.TEMPLATE, "功能测试版日期", "功能测试版", "FT日期"),

    /** 正式版本时间（映射 release_date） */
    RELEASE_DATE("正式版本时间", true, 18, Kind.TEMPLATE, "正式版日期", "正式版", "RELEASE日期"),

    /** 投产时间（映射 prod_date） */
    PROD_DATE("投产时间", true, 14, Kind.TEMPLATE, "投产日期", "投产", "PROD日期"),

    /** 总工作量（映射 workload，计划工作量口径即总工作量） */
    WORKLOAD("总工作量", true, 14, Kind.TEMPLATE, "工作量（人天）", "工作量", "人天"),

    /** 功能工作量 */
    FUNC_WORKLOAD("功能工作量", false, 16, Kind.TEMPLATE),

    /** 非功能工作量 */
    NON_FUNC_WORKLOAD("非功能工作量", false, 16, Kind.TEMPLATE),

    /** 管控工作量 */
    CONTROL_WORKLOAD("管控工作量", false, 16, Kind.TEMPLATE),

    /** 厂商功能工作量 */
    VENDOR_FUNC_WORKLOAD("厂商功能工作量", false, 18, Kind.TEMPLATE),

    /** 厂商非功能工作量 */
    VENDOR_NON_FUNC_WORKLOAD("厂商非功能工作量", false, 18, Kind.TEMPLATE),

    /** 分行功能工作量 */
    BRANCH_FUNC_WORKLOAD("分行功能工作量", false, 18, Kind.TEMPLATE),

    /** 分行非功能工作量 */
    BRANCH_NON_FUNC_WORKLOAD("分行非功能工作量", false, 18, Kind.TEMPLATE),

    /** 功能点数 */
    FUNCTION_POINT("功能点数", false, 14, Kind.TEMPLATE),

    /** 功能测试工作量 */
    FUNC_TEST_WORKLOAD("功能测试工作量", false, 18, Kind.TEMPLATE),

    /** 非功能测试工作量 */
    NON_FUNC_TEST_WORKLOAD("非功能测试工作量", false, 18, Kind.TEMPLATE),

    /** 性能测试工作量 */
    PERF_TEST_WORKLOAD("性能测试工作量", false, 18, Kind.TEMPLATE),

    // ==================== 兼容列（不在模板中，导入可识别、导出会带上） ====================

    /** 描述 */
    DESCRIPTION("描述", false, 40, Kind.COMPAT, "任务描述", "说明"),

    /** 计划开始日期；模板已不含，填写则覆盖默认推导值 */
    PLAN_START("计划开始日期", false, 16, Kind.COMPAT, "计划开始", "开始日期"),

    /** 计划结束日期；模板已不含，填写则覆盖默认推导值 */
    PLAN_END("计划结束日期", false, 16, Kind.COMPAT, "计划结束", "结束日期"),

    /** 优先级 */
    PRIORITY("优先级", false, 10, Kind.COMPAT, "优先级(高/中/低)"),

    /** 参与人，多个姓名用分隔符隔开；模板已不含 */
    MEMBERS("参与人", false, 24, Kind.COMPAT, "参与人员", "成员"),

    /** 负责人，必须出现在参与人里；模板已不含 */
    OWNER("负责人", false, 12, Kind.COMPAT, "任务负责人"),

    // ==================== 仅导出列 ====================

    /** 任务状态（开发中/投产完成等流程状态，仅导出，导入忽略） */
    TASK_STATUS("任务状态", false, 14, Kind.EXPORT_ONLY),

    /** 更新时间，仅导出 */
    UPDATED_AT("更新时间", false, 20, Kind.EXPORT_ONLY);

    /** 列的归属类别 */
    public enum Kind {

        /** 模板列：模板下载与导入解析都认，且参与「缺列」判定 */
        TEMPLATE,

        /** 兼容列：不在模板里，导入可识别、导出会带上 */
        COMPAT,

        /** 仅导出列：导入不识别 */
        EXPORT_ONLY
    }

    /** 模板列，顺序即模板列序 */
    private static final List<ExchangeColumn> TEMPLATE_COLUMNS;

    /** 导出列，声明顺序即导出列序（模板列在前、兼容列居中、仅导出列在后） */
    private static final List<ExchangeColumn> EXPORT_COLUMNS;

    static {
        List<ExchangeColumn> template = new ArrayList<>();
        for (ExchangeColumn column : values()) {
            if (column.kind == Kind.TEMPLATE) {
                template.add(column);
            }
        }
        TEMPLATE_COLUMNS = Collections.unmodifiableList(template);
        EXPORT_COLUMNS = Collections.unmodifiableList(Arrays.asList(values()));
    }

    /** 表头文本 */
    private final String header;

    /** 是否必填列 */
    private final boolean required;

    /** 列宽（字符数），写入时换算成 1/256 字符宽 */
    private final int width;

    /** 列的归属类别 */
    private final Kind kind;

    /** 允许的表头别名（读取时匹配） */
    private final List<String> aliases;

    ExchangeColumn(String header, boolean required, int width, Kind kind, String... aliases) {
        this.header = header;
        this.required = required;
        this.width = width;
        this.kind = kind;
        this.aliases = Arrays.asList(aliases);
    }

    public String getHeader() {
        return header;
    }

    public boolean isRequired() {
        return required;
    }

    public int getWidth() {
        return width;
    }

    public Kind getKind() {
        return kind;
    }

    /**
     * 是否模板列（模板下载会写出，导入缺列判定只看模板列）。
     *
     * @return true 表示模板列
     */
    public boolean isTemplateColumn() {
        return kind == Kind.TEMPLATE;
    }

    /**
     * 是否导入可识别列（模板列 + 兼容列）。
     *
     * @return true 表示导入解析时会读取该列
     */
    public boolean isImportable() {
        return kind != Kind.EXPORT_ONLY;
    }

    /**
     * 模板列（29 列），顺序即列序。
     *
     * @return 不可变列表
     */
    public static List<ExchangeColumn> templateColumns() {
        return TEMPLATE_COLUMNS;
    }

    /**
     * 导出列（全部声明列），模板列在前、兼容列居中、仅导出列在后。
     *
     * @return 不可变列表
     */
    public static List<ExchangeColumn> exportColumns() {
        return EXPORT_COLUMNS;
    }

    /**
     * 模板表头，交给 easyexcel 的动态表头参数。
     *
     * @return 每列一个单元素列表，easyexcel 要求的外部形状
     */
    public static List<List<String>> templateHeaders() {
        return headersOf(TEMPLATE_COLUMNS);
    }

    /**
     * 导出表头。
     *
     * @return 每列一个单元素列表
     */
    public static List<List<String>> exportHeaders() {
        return headersOf(EXPORT_COLUMNS);
    }

    /**
     * 按表头文本（含别名）反查列定义。
     *
     * <p>只做归一化后的<b>相等</b>比较，不做包含匹配：见类注释。</p>
     *
     * @param headerText 单元格里的表头文本，可为 null
     * @return 命中的列；未命中返回 null（调用方按「多余列，忽略」处理）
     */
    public static ExchangeColumn resolve(String headerText) {
        String normalized = normalize(headerText);
        if (normalized.isEmpty()) {
            return null;
        }
        for (ExchangeColumn column : values()) {
            if (normalize(column.header).equals(normalized)) {
                return column;
            }
            for (String alias : column.aliases) {
                if (normalize(alias).equals(normalized)) {
                    return column;
                }
            }
        }
        return null;
    }

    /**
     * 归一化表头文本：全角括号转半角、去空白、全角冒号转半角。
     *
     * <p>用户从网页或文档复制表头时常带全角括号与不换行空格，这类字符肉眼不可见，
     * 却会让「看起来一模一样」的两个表头匹配失败。归一化只抹平这类输入噪声，
     * 不做同义词替换（那是别名表的职责）。</p>
     *
     * @param text 原始文本
     * @return 归一化结果，永不为 null
     */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String result = text.replace('（', '(')
                .replace('）', ')')
                .replace('：', ':')
                .replace('\u00A0', ' ')
                .replace('\u3000', ' ');
        // 去掉所有空白：表头里的空格是排版噪声，不是语义
        return result.replaceAll("\\s+", "");
    }

    private static List<List<String>> headersOf(List<ExchangeColumn> columns) {
        List<List<String>> headers = new ArrayList<>(columns.size());
        for (ExchangeColumn column : columns) {
            headers.add(Collections.singletonList(column.header));
        }
        return headers;
    }
}
