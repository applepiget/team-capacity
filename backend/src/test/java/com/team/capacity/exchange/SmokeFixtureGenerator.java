package com.team.capacity.exchange;

import com.team.capacity.exchange.domain.ExchangeColumn;
import com.team.capacity.exchange.domain.WorkbookWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 手工造数工具：为 M-06 接口层冒烟生成 xlsx 样本。
 *
 * <p><b>不进自动化套件</b>：类名不以 {@code Test} 结尾，surefire 不会执行它；它没有断言，
 * 只是把文件写到 {@code target/smoke/}。需要时显式跑一次：</p>
 *
 * <pre>mvn -o test -Dtest=SmokeFixtureGenerator</pre>
 *
 * <p>为什么用 {@link WorkbookWriter} 而不是 POI 手搓：保证样本与「用户从模板另存」的形态
 * 完全同源（列序、表头文案、样式），否则冒烟测的是另一份文件格式。</p>
 *
 * <p>生成的样本与对应用途（模板已为 29 列，任务编号手工填写）：</p>
 * <ul>
 *   <li>{@code valid-3.xlsx} — 3 行合法新任务（写路径 + 幂等：连传两次）</li>
 *   <li>{@code invalid-one.xlsx} — 3 行里 1 行总工作量 0.3（整批 2004、零写入）</li>
 *   <li>{@code two-errors.xlsx} — 同一行两处错（验证不 fail-fast）</li>
 *   <li>{@code missing-task-no.xlsx} — 一行缺任务编号（验证编号必填校验）</li>
 *   <li>{@code many-errors.xlsx} — 150 行全错（验证 failedCount=150 而 failed 截断 100）</li>
 *   <li>{@code missing-col.xlsx} / {@code over-500.xlsx} — 文件级失败</li>
 *   <li>{@code huge-over-5mb.xlsx} — 真实 xlsx 且 7.6MB（验证 multipart 5MB 上限）</li>
 *   <li>{@code not-xlsx.xlsx} / {@code wrong-ext.xls} — 魔数 / 扩展名拦截</li>
 * </ul>
 */
@DisplayName("造数：M-06 冒烟样本")
class SmokeFixtureGenerator {

    private static final String DIR = "target/smoke/";

    private List<String> templateHeaders() {
        List<String> headers = new ArrayList<>();
        for (ExchangeColumn column : ExchangeColumn.templateColumns()) {
            headers.add(column.getHeader());
        }
        return headers;
    }

    private List<List<String>> head(List<String> headers) {
        List<List<String>> head = new ArrayList<>();
        for (String header : headers) {
            head.add(Collections.singletonList(header));
        }
        return head;
    }

    /**
     * 按 29 列模板造一行：只填必填列（任务名称/任务编号/测试版本时间/正式版本时间/投产时间/总工作量）。
     *
     * @param taskName 任务名称
     * @param taskNo   任务编号（手工填写）
     * @param workload 总工作量
     */
    private List<Object> row(String taskName, String taskNo, Object workload) {
        List<Object> row = new ArrayList<>();
        row.add(taskName);
        row.add(taskNo);
        int ftIndex = ExchangeColumn.templateColumns().indexOf(ExchangeColumn.FT_DATE);
        for (int i = 2; i < ftIndex; i++) {
            row.add("");
        }
        // 版本情况与需求项名称为必填（2026-12-21 起）：样本统一填「有版本」+ 「<任务名>-需求项」
        row.set(ExchangeColumn.templateColumns().indexOf(ExchangeColumn.VERSION_DESC), "有版本");
        row.set(ExchangeColumn.templateColumns().indexOf(ExchangeColumn.REQ_ITEM_NAME), taskName + "-需求项");
        row.add("2026-03-09");
        row.add("2026-03-10");
        row.add("2026-03-11");
        row.add(workload);
        int size = ExchangeColumn.templateColumns().size();
        for (int i = ExchangeColumn.templateColumns().indexOf(ExchangeColumn.WORKLOAD) + 1; i < size; i++) {
            row.add("");
        }
        return row;
    }

    /** 一行合法数据。 */
    private List<Object> ok(String taskName) {
        return row(taskName, "SMOKE-" + taskName, 8);
    }

    private void write(String fileName, List<String> headers, List<List<Object>> rows) throws IOException {
        Files.createDirectories(Paths.get(DIR));
        try (OutputStream out = new FileOutputStream(DIR + fileName)) {
            new WorkbookWriter().write(out,
                    Collections.singletonList(new WorkbookWriter.SheetSpec("任务导入", head(headers), rows)));
        }
        System.out.println("[fixture] " + fileName + " rows=" + rows.size()
                + " size=" + Files.size(Paths.get(DIR + fileName)));
    }

    @Test
    @DisplayName("生成 6 个样本")
    void generate() throws IOException {
        // 1) 3 行合法新任务：写路径 + 幂等（连传两次）
        write("valid-3.xlsx", templateHeaders(),
                Arrays.asList(ok("ZZ烟测-01"), ok("ZZ烟测-02"), ok("ZZ烟测-03")));

        // 2) 3 行里 1 行总工作量 0.3 → 整批 2004，零写入
        write("invalid-one.xlsx", templateHeaders(), Arrays.asList(
                ok("ZZ烟测-V01"), ok("ZZ烟测-V02"), row("ZZ烟测-V03", "SMOKE-V03", 0.3)));

        // 3) 同一行两个错：总工作量 0.3 + 测试版本时间格式非法 → failed 应有 2 条
        List<Object> twoErrors = row("ZZ烟测-E01", "SMOKE-E01", 0.3);
        twoErrors.set(ExchangeColumn.templateColumns().indexOf(ExchangeColumn.FT_DATE), "2026年3月9日");
        write("two-errors.xlsx", templateHeaders(), Collections.singletonList(twoErrors));

        // 3b) 缺任务编号 → 行级失败「任务编号不能为空」
        write("missing-task-no.xlsx", templateHeaders(), Collections.singletonList(
                row("ZZ烟测-N01", "", 8)));

        // 4) 缺「任务编号」列 → 2007
        List<String> missing = new ArrayList<>(templateHeaders());
        missing.remove("任务编号");
        write("missing-col.xlsx", missing, Collections.singletonList(ok("ZZ烟测-M01")));

        // 5) 501 行 → 2007 超上限
        List<List<Object>> many = new ArrayList<>();
        for (int i = 1; i <= 501; i++) {
            many.add(ok(String.format("ZZ烟测-R%03d", i)));
        }
        write("over-500.xlsx", templateHeaders(), many);

        // 6) 真实 xlsx 但体积 > 5MB：把随机长串放进「需求项名称」列（该行会因超长失败，
        //    但样本只用于验证 multipart 5MB 上限，不关心业务校验）
        java.util.Random random = new java.util.Random(20261208L);
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        List<List<Object>> huge = new ArrayList<>();
        int reqItemIndex = ExchangeColumn.templateColumns().indexOf(ExchangeColumn.REQ_ITEM_NAME);
        for (int i = 1; i <= 500; i++) {
            char[] chars = new char[20000];
            for (int c = 0; c < chars.length; c++) {
                chars[c] = alphabet.charAt(random.nextInt(alphabet.length()));
            }
            List<Object> big = row(String.format("ZZ烟测-H%03d", i), "SMOKE-H" + i, 8);
            big.set(reqItemIndex, new String(chars));
            huge.add(big);
        }
        write("huge-over-5mb.xlsx", templateHeaders(), huge);

        // 7) 纯文本改名成 .xlsx（魔数不对）
        Files.write(Paths.get(DIR + "not-xlsx.xlsx"), "这不是 Excel".getBytes("UTF-8"));
        // 8) 合法 xlsx 内容但扩展名 .xls（扩展名拦截）
        Files.copy(Paths.get(DIR + "valid-3.xlsx"), Paths.get(DIR + "wrong-ext.xls"),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);

        // 9) 150 行全部总工作量非法 → failedCount=150，failed 截断到 100 条
        List<List<Object>> bad = new ArrayList<>();
        for (int i = 1; i <= 150; i++) {
            bad.add(row(String.format("ZZ烟测-X%03d", i), "SMOKE-X" + i, 0.3));
        }
        write("many-errors.xlsx", templateHeaders(), bad);
        System.out.println("[fixture] 完成");
    }
}
