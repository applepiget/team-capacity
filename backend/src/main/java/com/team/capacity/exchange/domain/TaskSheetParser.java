package com.team.capacity.exchange.domain;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.exception.ExcelAnalysisException;
import com.alibaba.excel.exception.ExcelCommonException;
import com.alibaba.excel.metadata.data.ReadCellData;
import com.alibaba.excel.read.listener.ReadListener;
import lombok.extern.slf4j.Slf4j;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 模板解析器：xlsx 输入流 → 行列表 + 文件级错误。
 *
 * <p>只做两件事：<b>认表头</b>（按列名建「列定义 → 列索引」映射）和<b>取文本</b>
 * （把每个单元格变成字符串）。业务规则、类型转换、行级错误文案都不在这里。</p>
 *
 * <p>与 easyexcel 3.0.5 实测行为相关的三点（都影响正确性，不是风格问题）：</p>
 * <ul>
 *   <li><b>数据行回调拿到的是 {@code Map<Integer, String>}</b>，而表头回调拿到的是
 *       {@code Map<Integer, ReadCellData>}。前者是库已经按单元格格式转好的文本，
 *       所以日期型单元格到手时是形如 {@code 2026-12-08 16:42:08} 的字符串，
 *       而不是序列号 —— 序列号兜底只在用户手打成纯数字时才会用到。</li>
 *   <li><b>整行全空的行库会跳过，不回调</b>；但行号来自真实行索引，
 *       所以中间的空行不会让后面行号前移（用户看到的行号与 Excel 左侧一致）。</li>
 *   <li><b>表头文本库已 trim</b>，但全角括号等字符不动，归一化仍在 {@link ExchangeColumn} 里做。</li>
 * </ul>
 */
@Slf4j
public final class TaskSheetParser {

    /** 表头占 1 行 */
    private static final int HEAD_ROW_NUMBER = 1;

    /** 有效数据行上限（R-X05） */
    public static final int MAX_ROWS = 500;

    /** 表头行在 Excel 里的行号 */
    private static final int HEAD_ROW_NUM_IN_EXCEL = 1;

    /**
     * 解析 xlsx 输入流。
     *
     * <p>读缓存不显式配置：easyexcel 3.0.5 默认的 {@code SimpleReadCacheSelector}
     * 在共享字符串数量未超阈值时直接用内存 {@code MapCache}（500 行实测 138 条即走内存），
     * 不会落盘到 {@code java.io.tmpdir}。显式调参会把「阈值单位」这类版本细节
     * 绑进业务代码，收益不抵风险。</p>
     *
     * @param inputStream xlsx 输入流，由调用方负责生命周期（库默认读完即关）
     * @return 解析结果，{@code error} 非空表示文件级失败
     */
    public ParseResult parse(InputStream inputStream) {
        Collector collector = new Collector();
        try {
            EasyExcel.read(inputStream, collector)
                    .headRowNumber(HEAD_ROW_NUMBER)
                    .sheet()
                    .doRead();
        } catch (ExcelCommonException | ExcelAnalysisException e) {
            // 库里所有读侧异常都被包成这两类，真实原因在 getCause() 里（非 xlsx / 加密 / 损坏）。
            // 对用户只给一句能照做的提示：另存为 .xlsx。把 cause 写进日志留给排障。
            log.warn("解析导入文件失败：{}", e.getMessage(), e);
            return ParseResult.failure("文件无法解析，请用 Excel 打开后「另存为」.xlsx 再上传");
        } catch (RuntimeException e) {
            // 兜底：easyexcel 并不把所有底层异常都包装成上面两类。实测「文件头是 PK\x03\x04、
            // 内容却不是合法 zip」（截断文件、改后缀的压缩包）时，抛出的是 POI 的
            // org.apache.poi.openxml4j.exceptions.NotOfficeXmlFileException —— 既不是
            // ExcelCommonException 也不是 ExcelAnalysisException，漏掉就会落到 5001。
            // 这里不逐个枚举 POI 异常类型：读侧异常种类多且随 POI 小版本变化，
            // 而本方法的作用域只有「读这个文件」，任何失败都等价于「这个文件不可用」。
            // 若真是本类回调里的缺陷，解析层 9 条单测会先失败，不会等到线上。
            log.warn("解析导入文件出现未预期异常：{}", e.getMessage(), e);
            return ParseResult.failure("文件无法解析，请用 Excel 打开后「另存为」.xlsx 再上传");
        }
        return collector.toResult();
    }

    /**
     * 解析结果：行列表或文件级错误，二者必有其一。
     */
    public static final class ParseResult {

        private final List<TaskImportRow> rows;

        private final String error;

        private ParseResult(List<TaskImportRow> rows, String error) {
            this.rows = rows;
            this.error = error;
        }

        static ParseResult failure(String error) {
            return new ParseResult(Collections.emptyList(), error);
        }

        static ParseResult success(List<TaskImportRow> rows) {
            return new ParseResult(rows, null);
        }

        public List<TaskImportRow> getRows() {
            return rows;
        }

        public String getError() {
            return error;
        }

        public boolean hasError() {
            return error != null;
        }
    }

    /**
     * 读监听器：收集表头映射与数据行。
     *
     * <p>不用 {@code throw new ExcelAnalysisStopException()} 来中止超限读取：
     * 那会把「正常的中止」变成异常路径，与真正的解析失败混在同一条 {@code catch} 里，
     * 最终只能给用户一句「文件无法解析」，而真实原因是「你有 1200 行」。
     * 用 {@link #hasNext} 返回 false 干净地停下来。</p>
     */
    private static final class Collector implements ReadListener<Map<Integer, String>> {

        /** 列定义 → 列索引；同一列名出现多次时只认最左边那个 */
        private final Map<ExchangeColumn, Integer> columnIndex = new EnumMap<>(ExchangeColumn.class);

        private final List<TaskImportRow> rows = new ArrayList<>();

        private boolean tooManyRows;

        @Override
        public void invokeHead(Map<Integer, ReadCellData<?>> headMap, AnalysisContext context) {
            for (Map.Entry<Integer, ReadCellData<?>> entry : headMap.entrySet()) {
                ReadCellData<?> cell = entry.getValue();
                ExchangeColumn column = ExchangeColumn.resolve(cell == null ? null : cell.getStringValue());
                // 仅导出列（如更新时间）不参与导入；模板列与兼容列都读
                if (column == null || !column.isImportable() || columnIndex.containsKey(column)) {
                    continue;
                }
                columnIndex.put(column, entry.getKey());
            }
            log.info("导入文件表头：识别到 {} 个可导入列，列索引={}", columnIndex.size(), columnIndex);
        }

        @Override
        public void invoke(Map<Integer, String> row, AnalysisContext context) {
            if (columnIndex.isEmpty()) {
                // 表头都对不上，没必要逐行收集：错误在 toResult() 里一次说清
                return;
            }
            // 3.0.5 的行索引 0 基且含表头：表头 0，第一条数据 1 → Excel 行号 = 索引 + 1
            int rowNum = context.readRowHolder().getRowIndex() + 1;
            Map<ExchangeColumn, String> values = new EnumMap<>(ExchangeColumn.class);
            for (Map.Entry<ExchangeColumn, Integer> entry : columnIndex.entrySet()) {
                values.put(entry.getKey(), row.get(entry.getValue()));
            }
            TaskImportRow importRow = new TaskImportRow(rowNum, values);
            if (importRow.isBlankAll()) {
                // 整行空（只留格式的行）跳过且不计数；rowNum 已固定，后续行号不受影响
                return;
            }
            if (rows.size() >= MAX_ROWS) {
                tooManyRows = true;
                return;
            }
            rows.add(importRow);
        }

        @Override
        public boolean hasNext(AnalysisContext context) {
            // 返回 false 即停止读取：超限后没必要把剩下的行读完再报错
            return !tooManyRows;
        }

        @Override
        public void doAfterAllAnalysed(AnalysisContext context) {
            // 统计已由调用方从 rows.size() 得到，这里无事可做
        }

        /**
         * 汇总成结果，按「缺列 → 超行数 → 无数据」的顺序判定。
         *
         * <p>顺序有讲究：缺列时统计行数没有意义（表头不对，行内容也不可信），
         * 所以缺列优先报。这也是用户最需要先修的那一条。</p>
         *
         * @return 解析结果
         */
        ParseResult toResult() {
            if (columnIndex.isEmpty()) {
                return ParseResult.failure("第 " + HEAD_ROW_NUM_IN_EXCEL
                        + " 行未找到可识别的表头，请用系统下载的模板填写");
            }
            List<String> missing = new ArrayList<>();
            for (ExchangeColumn column : ExchangeColumn.templateColumns()) {
                if (column.isRequired() && !columnIndex.containsKey(column)) {
                    missing.add(column.getHeader());
                }
            }
            if (!missing.isEmpty()) {
                return ParseResult.failure("缺少必需列：" + String.join("、", missing));
            }
            if (tooManyRows) {
                return ParseResult.failure("数据行超过 " + MAX_ROWS + " 行，请拆分后分批导入");
            }
            if (rows.isEmpty()) {
                return ParseResult.failure("文件里没有数据行（第 1 行为表头，数据从第 2 行开始）");
            }
            return ParseResult.success(rows);
        }
    }
}
