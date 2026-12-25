package com.team.capacity.exchange;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.service.CalendarService;
import com.team.capacity.config.service.ConfigQueryService;
import com.team.capacity.exchange.domain.ExchangeColumn;
import com.team.capacity.exchange.domain.WorkbookWriter;
import com.team.capacity.exchange.service.impl.ExchangeServiceImpl;
import com.team.capacity.exchange.vo.ImportResultVO;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.task.dto.TaskCreateDTO;
import com.team.capacity.task.service.TaskQueryService;
import com.team.capacity.task.service.TaskWriteService;
import com.team.capacity.task.vo.TaskItemVO;
import com.team.capacity.task.vo.TaskVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 导入主流程单测：锁住「同任务多行归并为一个任务 + 多个需求项」「需求项名称必填」
 * 「已有任务编号追加需求项、同名需求项冲突」「行级校验全通过才写」四条规则。
 *
 * <p>样本走真实链路：{@link WorkbookWriter} 写 xlsx → 真实 {@code TaskSheetParser} 解析 →
 * 真实 {@code TaskRowMapper} 校验，只把下游服务换成 mock（依赖红线：不引 POI）。</p>
 */
@DisplayName("M-06 导入流程（任务归并 / 需求项冲突 / 校验全通过才写）")
class ExchangeImportOrderTest {

    private PersonQueryService personQueryService;

    private TaskQueryService taskQueryService;

    private TaskWriteService taskWriteService;

    private ExchangeServiceImpl service;

    @BeforeEach
    void setUp() {
        personQueryService = mock(PersonQueryService.class);
        taskQueryService = mock(TaskQueryService.class);
        taskWriteService = mock(TaskWriteService.class);
        service = new ExchangeServiceImpl(personQueryService, taskQueryService, taskWriteService,
                mock(ConfigQueryService.class), mock(CalendarService.class));
    }

    /** 造一个 xlsx：表头取模板列，行数据按列序给。 */
    private MockMultipartFile upload(List<List<Object>> rows) {
        List<List<String>> head = new ArrayList<>();
        for (ExchangeColumn column : ExchangeColumn.templateColumns()) {
            head.add(Collections.singletonList(column.getHeader()));
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new WorkbookWriter().write(out, Collections.singletonList(
                new WorkbookWriter.SheetSpec("任务导入", head, rows)));
        return new MockMultipartFile("file", "任务导入.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
    }

    /** 按 29 列模板造一行合法需求项（只填必填列）。 */
    private List<Object> row(String taskName, String taskNo) {
        return rowWithItem(taskName, taskNo, taskName + "-需求项", 8);
    }

    private List<Object> rowWithItem(String taskName, String taskNo, String itemName, Object workload) {
        List<Object> row = new ArrayList<>();
        row.add(taskName);
        row.add(taskNo);
        for (int i = 2; i < ExchangeColumn.templateColumns().indexOf(ExchangeColumn.FT_DATE); i++) {
            row.add("");
        }
        // 版本情况为必填列（有版本 / 仅配合测试），合法样本统一填「有版本」
        row.set(ExchangeColumn.templateColumns().indexOf(ExchangeColumn.VERSION_DESC), "有版本");
        row.set(ExchangeColumn.templateColumns().indexOf(ExchangeColumn.REQ_ITEM_NAME), itemName);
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

    @Test
    @DisplayName("U-31 文件内同任务编号+名称的多行 → 归并为一个任务 + 多个需求项")
    void shouldMergeSameTaskRowsIntoOneTask() {
        when(taskWriteService.createBatch(any())).thenReturn(1);

        ImportResultVO result = service.importTasks(upload(Arrays.asList(
                rowWithItem("大任务A", "NO-SAME", "需求项1", 8),
                rowWithItem("大任务A", "NO-SAME", "需求项2", 4))));

        assertEquals(2, result.getTotal());
        assertEquals(0, result.getSkipped());
        assertEquals(0, result.getFailedCount());
        assertEquals(1, result.getCreated(), "两行归并为一个任务");
        assertEquals(0, result.getAppended());
        assertEquals(2, result.getItemCreated(), "写入两个需求项");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TaskCreateDTO>> captor = ArgumentCaptor.forClass(List.class);
        verify(taskWriteService).createBatch(captor.capture());
        assertEquals(1, captor.getValue().size(), "同任务只建一个任务");
        assertEquals(2, captor.getValue().get(0).getItems().size(), "该任务包含两个需求项");
        assertEquals("需求项1", captor.getValue().get(0).getItems().get(0).getItemName());
        assertEquals("需求项2", captor.getValue().get(0).getItems().get(1).getItemName());
    }

    @Test
    @DisplayName("U-32 库中已存在同任务编号 → 追加需求项，不新建任务")
    void shouldAppendItemsToExistingTask() {
        TaskVO existing = existingTask();
        TaskItemVO oldItem = new TaskItemVO();
        oldItem.setItemName("已有需求项");
        existing.setItems(Collections.singletonList(oldItem));
        when(taskQueryService.listByTaskNos(anyCollection())).thenReturn(Collections.singletonList(existing));
        when(taskWriteService.appendItems(eq("t-exist"), any())).thenReturn(new TaskVO());

        ImportResultVO result = service.importTasks(upload(Collections.singletonList(
                rowWithItem("大任务A", "NO-SAME", "新需求项", 8))));

        assertEquals(0, result.getFailedCount());
        assertEquals(0, result.getCreated(), "不新建任务");
        assertEquals(1, result.getAppended(), "追加到已有任务");
        assertEquals(1, result.getItemCreated());
        verify(taskWriteService, never()).createBatch(any());
        verify(taskWriteService).appendItems(eq("t-exist"), any());
    }

    @Test
    @DisplayName("U-32b 库中已有任务存在同名需求项 → 报冲突，不写入")
    void shouldRejectDuplicateItemNameAgainstExistingTask() {
        TaskVO existing = existingTask();
        TaskItemVO oldItem = new TaskItemVO();
        oldItem.setItemName("重复需求项");
        existing.setItems(Collections.singletonList(oldItem));
        when(taskQueryService.listByTaskNos(anyCollection())).thenReturn(Collections.singletonList(existing));

        ImportResultVO result = service.importTasks(upload(Collections.singletonList(
                rowWithItem("大任务A", "NO-SAME", "重复需求项", 8))));

        assertEquals(1, result.getFailedCount());
        assertEquals("需求项名称", result.getFailed().get(0).getColumn());
        assertTrue(result.getFailed().get(0).getMessage().contains("同名需求项已存在"),
                result.getFailed().get(0).getMessage());
        assertEquals(0, result.getCreated());
        verify(taskWriteService, never()).createBatch(any());
        verify(taskWriteService, never()).appendItems(any(), any());
    }

    @Test
    @DisplayName("U-32c 同组公共字段不一致 → 行级报错「必须一致」，不写入")
    void shouldRejectInconsistentFieldsWithinSameTask() {
        List<Object> second = rowWithItem("大任务A", "NO-SAME", "需求项2", 4);
        second.set(ExchangeColumn.templateColumns().indexOf(ExchangeColumn.VERSION_DESC), "仅配合测试");
        ImportResultVO result = service.importTasks(upload(Arrays.asList(
                rowWithItem("大任务A", "NO-SAME", "需求项1", 8), second)));

        assertEquals(1, result.getFailedCount());
        assertEquals("版本情况", result.getFailed().get(0).getColumn());
        assertTrue(result.getFailed().get(0).getMessage().contains("必须一致"),
                result.getFailed().get(0).getMessage());
        verify(taskWriteService, never()).createBatch(any());
    }

    @Test
    @DisplayName("U-32d 同组需求项名称重复 → 行级报错")
    void shouldRejectDuplicateItemNameInSameGroup() {
        ImportResultVO result = service.importTasks(upload(Arrays.asList(
                rowWithItem("大任务A", "NO-SAME", "需求项1", 8),
                rowWithItem("大任务A", "NO-SAME", "需求项1", 4))));

        assertEquals(1, result.getFailedCount());
        assertEquals("需求项名称", result.getFailed().get(0).getColumn());
        assertTrue(result.getFailed().get(0).getMessage().contains("重复"),
                result.getFailed().get(0).getMessage());
        verify(taskWriteService, never()).createBatch(any());
    }

    private TaskVO existingTask() {
        TaskVO existing = new TaskVO();
        existing.setTaskId("t-exist");
        existing.setTaskNo("NO-SAME");
        existing.setTaskName("大任务A");
        existing.setVersionDesc("有版本");
        existing.setFtDate("2026-03-09");
        existing.setReleaseDate("2026-03-10");
        existing.setProdDate("2026-03-11");
        return existing;
    }

    @Test
    @DisplayName("U-33 任一行有行内错误 → 整批不写，错误照常上报")
    void shouldStillReportRowErrorsAndNotWrite() {
        ImportResultVO result = service.importTasks(upload(Arrays.asList(
                rowWithItem("新任务", "NO-NEW", "需求项A", 8),
                rowWithItem("坏任务", "NO-BAD", "需求项B", 0.3))));

        assertEquals(0, result.getSkipped());
        assertEquals(1, result.getFailedCount());
        assertEquals(0, result.getCreated());
        assertTrue(result.getFailed().get(0).getMessage().contains("0.5 的整数倍"));
        verify(taskWriteService, never()).createBatch(any());
    }

    @Test
    @DisplayName("U-39 模板缺少任务编号 → 行级失败「不能为空」，不写入")
    void shouldRejectBlankTaskNo() {
        ImportResultVO result = service.importTasks(upload(Collections.singletonList(
                row("新任务", ""))));

        assertEquals(1, result.getFailedCount());
        assertEquals("任务编号", result.getFailed().get(0).getColumn());
        assertEquals("不能为空", result.getFailed().get(0).getMessage());
        verify(taskWriteService, never()).createBatch(any());
    }

    @Test
    @DisplayName("U-40 需求项名称为空 → 行级失败「不能为空」")
    void shouldRejectBlankReqItemName() {
        ImportResultVO result = service.importTasks(upload(Collections.singletonList(
                rowWithItem("新任务", "NO-1", "", 8))));

        assertEquals(1, result.getFailedCount());
        assertEquals("需求项名称", result.getFailed().get(0).getColumn());
        assertEquals("不能为空", result.getFailed().get(0).getMessage());
        verify(taskWriteService, never()).createBatch(any());
    }

    @Test
    @DisplayName("U-35 只有表头 → 文件级失败 2007，不产生行级结果")
    void shouldRejectSheetWithoutDataRows() {
        BizException e = assertThrows(BizException.class,
                () -> service.importTasks(upload(new ArrayList<List<Object>>())));

        assertEquals(ErrorCode.FILE_INVALID.getCode(), e.getCode());
        assertTrue(e.getMessage().contains("没有数据行"), e.getMessage());
    }

    @Test
    @DisplayName("U-36 扩展名不是 .xlsx → 2007，且不读内容")
    void shouldRejectNonXlsxExtension() {
        MockMultipartFile file = new MockMultipartFile("file", "任务导入.xls",
                "application/vnd.ms-excel", new byte[] {0x50, 0x4B, 0x03, 0x04});

        BizException e = assertThrows(BizException.class, () -> service.importTasks(file));

        assertEquals(ErrorCode.FILE_INVALID.getCode(), e.getCode());
        assertTrue(e.getMessage().contains(".xlsx"), e.getMessage());
    }

    @Test
    @DisplayName("U-37 前缀是 xlsx 魔数但内容不是合法 zip → 解析层 2007")
    void shouldRejectBrokenXlsxContent() {
        MockMultipartFile file = new MockMultipartFile("file", "任务导入.xlsx",
                "application/octet-stream", new byte[] {0x50, 0x4B, 0x03, 0x04, 0x00, 0x00, 0x00, 0x00});

        BizException e = assertThrows(BizException.class, () -> service.importTasks(file));

        assertEquals(ErrorCode.FILE_INVALID.getCode(), e.getCode());
    }
}
