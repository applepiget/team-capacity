package com.team.capacity.exchange.domain;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.write.handler.AbstractCellWriteHandler;
import com.alibaba.excel.write.handler.SheetWriteHandler;
import com.alibaba.excel.write.metadata.WriteSheet;
import com.alibaba.excel.write.metadata.holder.WriteSheetHolder;
import com.alibaba.excel.write.metadata.holder.WriteWorkbookHolder;
import com.alibaba.excel.metadata.Head;
import com.alibaba.excel.metadata.data.WriteCellData;
import com.alibaba.excel.write.metadata.holder.WriteTableHolder;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 工作簿写出：动态表头 + 分批写行，表头文本与列宽全部来自 {@link ExchangeColumn}。
 *
 * <p>为什么用 {@code ExcelWriter} 分批 {@code write} 而不是 {@code doWrite(全量List)}：
 * 后者会把整份数据先建成一个内存工作簿（SXSSF 之外的路径），1 万行导出时堆占用与行数成正比；
 * 分批写是流式的，内存恒定。</p>
 *
 * <p>为什么表头用 {@code List<List<String>>} 动态传入而不是 {@code @ExcelProperty} 注解类：
 * 注解值是编译期字面量，列名一旦写进注解就有第二个来源（见 {@link ExchangeColumn} 类注释）。</p>
 */
public final class WorkbookWriter {

    /** 每批写出的行数：200 行约为若干毫秒一次 flush，兼顾内存与调用次数 */
    private static final int BATCH_SIZE = 200;

    /**
     * 写一个多 sheet 的工作簿。
     *
     * <p>即使某个 sheet 没有数据也会被创建（只有表头），调用方不必特判：
     * 备份文件里「本月没有例外日」是正常情况，缺 sheet 会让人以为导出失败。</p>
     *
     * @param outputStream 输出流，由调用方负责关闭
     * @param sheets       工作表列表，顺序即 sheet 顺序
     */
    public void write(OutputStream outputStream, List<SheetSpec> sheets) {
        ExcelWriter writer = EasyExcel.write(outputStream)
                .registerWriteHandler(new HeaderStyleHandler())
                .registerWriteHandler(new ColumnWidthHandler())
                .build();
        try {
            int sheetNo = 0;
            for (SheetSpec spec : sheets) {
                WriteSheet writeSheet = EasyExcel.writerSheet(sheetNo++, spec.getName())
                        .head(spec.getHead())
                        .build();
                writeInBatches(writer, writeSheet, spec.getRows());
            }
        } finally {
            // finish() 必须在 finally：写出中途抛异常时也要把 zip 收尾，否则前端拿到的是半个文件
            writer.finish();
        }
    }

    private void writeInBatches(ExcelWriter writer, WriteSheet writeSheet, List<List<Object>> rows) {
        if (rows.isEmpty()) {
            // 空 sheet 也要写一次：easyexcel 在 write() 里才创建 sheet 与表头
            writer.write(new ArrayList<>(), writeSheet);
            return;
        }
        for (int start = 0; start < rows.size(); start += BATCH_SIZE) {
            int end = Math.min(start + BATCH_SIZE, rows.size());
            writer.write(new ArrayList<>(rows.subList(start, end)), writeSheet);
        }
    }

    /**
     * 一个工作表的数据：名称、表头、行。
     */
    public static final class SheetSpec {

        private final String name;

        private final List<List<String>> head;

        private final List<List<Object>> rows;

        /**
         * 构造工作表。
         *
         * @param name 工作表名
         * @param head 表头，每列一个单元素列表
         * @param rows 行数据，列顺序与表头一致
         */
        public SheetSpec(String name, List<List<String>> head, List<List<Object>> rows) {
            this.name = name;
            this.head = head;
            this.rows = rows;
        }

        public String getName() {
            return name;
        }

        public List<List<String>> getHead() {
            return head;
        }

        public List<List<Object>> getRows() {
            return rows;
        }
    }

    /**
     * 表头样式：加粗 + 底色（必填列浅红、选填列浅灰）。
     *
     * <p>为什么用底色区分必填而不是在表头文字里加 {@code *}：一旦表头写成
     * {@code 任务名称 *}，用户把它复制到自己表里就带上了星号，而解析器按表头名匹配
     * 就会认为「缺列」。要么在归一化里剥星号（还得处理 {@code 任务名称*}、全角星号等变体），
     * 要么干脆不加。底色与说明页已足够表达必填信息。</p>
     */
    private static final class HeaderStyleHandler extends AbstractCellWriteHandler {

        /** 必填列底色 */
        private static final short REQUIRED_COLOR = IndexedColors.ROSE.getIndex();

        /** 选填列底色 */
        private static final short OPTIONAL_COLOR = IndexedColors.GREY_25_PERCENT.getIndex();

        @Override
        public void afterCellDispose(WriteSheetHolder writeSheetHolder, WriteTableHolder writeTableHolder,
                                     List<WriteCellData<?>> cellDataList, Cell cell, Head head,
                                     Integer relativeRowIndex, Boolean isHead) {
            if (!Boolean.TRUE.equals(isHead) || cell == null) {
                return;
            }
            CellStyle style = writeSheetHolder.getSheet().getWorkbook().createCellStyle();
            style.cloneStyleFrom(cell.getCellStyle());
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            style.setFillForegroundColor(isRequiredColumn(cell) ? REQUIRED_COLOR : OPTIONAL_COLOR);
            Font font = writeSheetHolder.getSheet().getWorkbook().createFont();
            font.setBold(true);
            style.setFont(font);
            cell.setCellStyle(style);
        }

        /**
         * 判断列是否必填：按表头文本反查 {@link ExchangeColumn}，必填标记与列定义同源。
         *
         * <p>不按下标取 {@code templateColumns()}：导出 sheet 的列序含兼容列，
         * 下标与模板列并不一一对应，用下标会标错底色。</p>
         */
        private boolean isRequiredColumn(Cell cell) {
            ExchangeColumn column = ExchangeColumn.resolve(cell.getStringCellValue());
            return column != null && column.isRequired();
        }
    }

    /**
     * 列宽与冻结首行。
     */
    private static final class ColumnWidthHandler implements SheetWriteHandler {

        @Override
        public void afterSheetCreate(WriteWorkbookHolder workbookHolder, WriteSheetHolder sheetHolder) {
            List<ExchangeColumn> export = ExchangeColumn.exportColumns();
            for (int i = 0; i < export.size(); i++) {
                sheetHolder.getSheet().setColumnWidth(i, export.get(i).getWidth() * 256);
            }
            // 表头冻结：500 行的模板往下翻时永远能看见列名，这是「导入文件」最基本的可用性
            sheetHolder.getSheet().createFreezePane(0, 1);
        }
    }
}
