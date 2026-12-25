package com.team.capacity.exchange;

import com.team.capacity.exchange.domain.ExchangeColumn;
import com.team.capacity.exchange.domain.TaskImportRow;
import com.team.capacity.exchange.domain.TaskSheetParser;
import com.team.capacity.exchange.domain.WorkbookWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 模板解析单测：对应 R-X01 / R-X02 / R-X04 / R-X05 与 U-01~U-05。
 *
 * <p>样本一律用 {@link WorkbookWriter} 自己写出再喂回解析器（依赖红线：不引 POI 作测试依赖）。
 * 这样「打乱列顺序」「表头写别名」「多一个未知列」都能按用例精确构造，
 * 也不需要一个几十 KB 的二进制 fixture 躺在仓库里。</p>
 *
 * <p>模板列序以 {@link ExchangeColumn#templateColumns()} 为准：29 列，与《任务详情.xls》表头一致。</p>
 */
@DisplayName("M-06 模板解析")
class TaskSheetParserTest {

    private final TaskSheetParser parser = new TaskSheetParser();

    /**
     * 造一个 xlsx：给定表头文本与行数据。
     */
    private byte[] excel(List<String> headers, List<List<Object>> rows) {
        List<List<String>> head = new ArrayList<>();
        for (String header : headers) {
            head.add(Collections.singletonList(header));
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new WorkbookWriter().write(out, Collections.singletonList(
                new WorkbookWriter.SheetSpec("任务导入", head, rows)));
        return out.toByteArray();
    }

    private List<String> templateHeaders() {
        List<String> headers = new ArrayList<>();
        for (ExchangeColumn column : ExchangeColumn.templateColumns()) {
            headers.add(column.getHeader());
        }
        return headers;
    }

    private int indexOf(ExchangeColumn column) {
        return ExchangeColumn.templateColumns().indexOf(column);
    }

    /**
     * 按模板 29 列造一行合法数据：只看必填列（任务名称/任务编号/测试版本时间/正式版本时间/投产时间/总工作量），
     * 其余列留空串，与「用户下载模板只填必填列」的真实形态一致。
     */
    private List<Object> validRow(String taskName, String taskNo) {
        List<Object> row = new ArrayList<>();
        row.add(taskName);
        row.add(taskNo);
        for (int i = 2; i < indexOf(ExchangeColumn.FT_DATE); i++) {
            row.add("");
        }
        row.add("2026-03-09");
        row.add("2026-03-10");
        row.add("2026-03-11");
        row.add("8");
        for (int i = indexOf(ExchangeColumn.WORKLOAD) + 1; i < ExchangeColumn.templateColumns().size(); i++) {
            row.add("");
        }
        return row;
    }

    @Test
    @DisplayName("U-01 标准模板两行数据 → 全部解析，列按名字对上")
    void shouldParseStandardTemplate() {
        byte[] bytes = excel(templateHeaders(),
                Arrays.asList(validRow("任务A", "NO-A"), validRow("任务B", "NO-B")));

        TaskSheetParser.ParseResult result = parser.parse(new ByteArrayInputStream(bytes));

        assertFalse(result.hasError(), result.getError());
        assertEquals(2, result.getRows().size());
        TaskImportRow first = result.getRows().get(0);
        assertEquals(2, first.getRowNum(), "第一条数据在 Excel 第 2 行");
        assertEquals("任务A", first.getTaskName());
        assertEquals("NO-A", first.getTaskNo());
        assertEquals("8", first.getWorkload());
        assertEquals("2026-03-09", first.getFtDate());
        assertEquals("2026-03-10", first.getReleaseDate());
        assertEquals("2026-03-11", first.getProdDate());
        assertEquals("", first.getMembers(), "新模板不含参与人列，应为空串");
    }

    @Test
    @DisplayName("U-02 表头写别名（工作量（人天） / 功能测试版日期）→ 仍能识别")
    void shouldResolveAliasHeaders() {
        List<String> headers = templateHeaders();
        headers.set(indexOf(ExchangeColumn.WORKLOAD), "工作量（人天）");
        headers.set(indexOf(ExchangeColumn.FT_DATE), "功能测试版日期");
        byte[] bytes = excel(headers, Collections.singletonList(validRow("任务A", "NO-A")));

        TaskSheetParser.ParseResult result = parser.parse(new ByteArrayInputStream(bytes));

        assertFalse(result.hasError(), result.getError());
        assertEquals(1, result.getRows().size());
        assertEquals("8", result.getRows().get(0).getWorkload());
        assertEquals("2026-03-09", result.getRows().get(0).getFtDate());
    }

    @Test
    @DisplayName("U-03 少一个必填列（任务编号）→ 文件级失败并点名该列")
    void shouldRejectMissingRequiredColumn() {
        List<String> headers = templateHeaders();
        headers.remove("任务编号");
        List<Object> row = new ArrayList<>(validRow("任务A", "NO-A"));
        row.remove(indexOf(ExchangeColumn.TASK_NO));
        byte[] bytes = excel(headers, Collections.singletonList(row));

        TaskSheetParser.ParseResult result = parser.parse(new ByteArrayInputStream(bytes));

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("缺少必需列"), result.getError());
        assertTrue(result.getError().contains("任务编号"), result.getError());
    }

    @Test
    @DisplayName("U-03b 少一个必填日期列（投产时间）→ 文件级失败并点名该列")
    void shouldRejectMissingRequiredDateColumn() {
        List<String> headers = templateHeaders();
        headers.remove("投产时间");
        List<Object> row = new ArrayList<>(validRow("任务A", "NO-A"));
        row.remove(indexOf(ExchangeColumn.PROD_DATE));
        byte[] bytes = excel(headers, Collections.singletonList(row));

        TaskSheetParser.ParseResult result = parser.parse(new ByteArrayInputStream(bytes));

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("投产时间"), result.getError());
    }

    @Test
    @DisplayName("U-04 多一个未知列 → 忽略该列，其余照常")
    void shouldIgnoreUnknownColumn() {
        List<String> headers = templateHeaders();
        headers.add("备注（自定义）");
        List<Object> row = new ArrayList<>(validRow("任务A", "NO-A"));
        row.add("随便写点");
        byte[] bytes = excel(headers, Collections.singletonList(row));

        TaskSheetParser.ParseResult result = parser.parse(new ByteArrayInputStream(bytes));

        assertFalse(result.hasError(), result.getError());
        assertEquals("任务A", result.getRows().get(0).getTaskName());
        assertEquals("NO-A", result.getRows().get(0).getTaskNo());
    }

    @Test
    @DisplayName("U-05 中间有空行 → 跳过且不压缩行号")
    void shouldSkipBlankRowWithoutCompressingRowNum() {
        List<Object> blank = Collections.emptyList();
        byte[] bytes = excel(templateHeaders(),
                Arrays.asList(validRow("任务A", "NO-A"), blank, validRow("任务C", "NO-C")));

        TaskSheetParser.ParseResult result = parser.parse(new ByteArrayInputStream(bytes));

        assertFalse(result.hasError(), result.getError());
        assertEquals(2, result.getRows().size());
        assertEquals(2, result.getRows().get(0).getRowNum());
        assertEquals(4, result.getRows().get(1).getRowNum(), "空行占位，第二条数据仍在 Excel 第 4 行");
    }

    @Test
    @DisplayName("U-06 超过 500 行 → 文件级失败（不是行级）")
    void shouldRejectTooManyRows() {
        List<List<Object>> rows = new ArrayList<>();
        for (int i = 1; i <= TaskSheetParser.MAX_ROWS + 1; i++) {
            rows.add(validRow("任务" + i, "NO-" + i));
        }
        byte[] bytes = excel(templateHeaders(), rows);

        TaskSheetParser.ParseResult result = parser.parse(new ByteArrayInputStream(bytes));

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("超过 500 行"), result.getError());
    }

    @Test
    @DisplayName("U-07 只有表头没有数据 → 文件级失败")
    void shouldRejectEmptySheet() {
        byte[] bytes = excel(templateHeaders(), Collections.emptyList());

        TaskSheetParser.ParseResult result = parser.parse(new ByteArrayInputStream(bytes));

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("没有数据行"), result.getError());
    }

    @Test
    @DisplayName("U-08 非 xlsx 字节 → 解析失败而不是系统异常")
    void shouldFailOnNotExcelContent() {
        TaskSheetParser.ParseResult result = parser.parse(
                new ByteArrayInputStream("not an excel".getBytes()));

        assertTrue(result.hasError());
        assertTrue(result.getError().contains("无法解析"), result.getError());
    }

    @Test
    @DisplayName("U-09 列顺序打乱 → 仍按列名对上")
    void shouldMatchByNameNotByOrder() {
        List<String> headers = new ArrayList<>(templateHeaders());
        Collections.reverse(headers);
        List<Object> row = new ArrayList<>(validRow("任务A", "NO-A"));
        Collections.reverse(row);
        byte[] bytes = excel(headers, Collections.singletonList(row));

        TaskSheetParser.ParseResult result = parser.parse(new ByteArrayInputStream(bytes));

        assertFalse(result.hasError(), result.getError());
        assertEquals("任务A", result.getRows().get(0).getTaskName());
        assertEquals("NO-A", result.getRows().get(0).getTaskNo());
        assertEquals("2026-03-09", result.getRows().get(0).getFtDate());
    }

    @Test
    @DisplayName("U-10 模板表头固定 29 列，首列任务名称、次列任务编号、末列性能测试工作量")
    void shouldKeepTemplateHeaderShape() {
        List<ExchangeColumn> columns = ExchangeColumn.templateColumns();

        assertEquals(29, columns.size());
        assertEquals("任务名称", columns.get(0).getHeader());
        assertEquals("任务编号", columns.get(1).getHeader());
        assertEquals("性能测试工作量", columns.get(columns.size() - 1).getHeader());
        assertEquals(29, ExchangeColumn.templateHeaders().size());
    }

    @Test
    @DisplayName("U-11 导出文件（含兼容列与更新时间）可原样再导入：兼容列被读取、仅导出列被忽略")
    void shouldParseExportedWorkbookWithCompatColumns() {
        List<String> headers = new ArrayList<>();
        for (ExchangeColumn column : ExchangeColumn.exportColumns()) {
            headers.add(column.getHeader());
        }
        List<Object> row = new ArrayList<>();
        for (ExchangeColumn column : ExchangeColumn.exportColumns()) {
            row.add(valueFor(column));
        }
        byte[] bytes = excel(headers, Collections.singletonList(row));

        TaskSheetParser.ParseResult result = parser.parse(new ByteArrayInputStream(bytes));

        assertFalse(result.hasError(), result.getError());
        TaskImportRow parsed = result.getRows().get(0);
        assertEquals("任务A", parsed.getTaskName());
        assertEquals("NO-A", parsed.getTaskNo());
        assertEquals("描述文本", parsed.getDescription());
        assertEquals("张三;李四", parsed.getMembers());
        assertEquals("张三", parsed.getOwner());
        assertEquals("2026-03-01", parsed.getPlanStartDate());
        assertEquals("高", parsed.getPriority());
    }

    private Object valueFor(ExchangeColumn column) {
        switch (column) {
            case TASK_NAME:
                return "任务A";
            case TASK_NO:
                return "NO-A";
            case FT_DATE:
                return "2026-03-09";
            case RELEASE_DATE:
                return "2026-03-10";
            case PROD_DATE:
                return "2026-03-11";
            case WORKLOAD:
                return "8";
            case DESCRIPTION:
                return "描述文本";
            case MEMBERS:
                return "张三;李四";
            case OWNER:
                return "张三";
            case PLAN_START:
                return "2026-03-01";
            case PLAN_END:
                return "2026-03-20";
            case PRIORITY:
                return "高";
            case UPDATED_AT:
                return "2026-12-17 10:00:00";
            default:
                return "";
        }
    }
}
