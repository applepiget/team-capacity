package com.team.capacity.exchange.service.impl;

import cn.hutool.core.util.StrUtil;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.domain.SettingSnapshot;
import com.team.capacity.config.service.CalendarService;
import com.team.capacity.config.service.ConfigQueryService;
import com.team.capacity.config.vo.CalendarExceptionVO;
import com.team.capacity.exchange.domain.ExchangeColumn;
import com.team.capacity.exchange.domain.TaskImportRow;
import com.team.capacity.exchange.domain.TaskRowMapper;
import com.team.capacity.exchange.domain.TaskSheetParser;
import com.team.capacity.exchange.domain.WorkbookWriter;
import com.team.capacity.exchange.service.ExchangeService;
import com.team.capacity.exchange.vo.ImportFailureVO;
import com.team.capacity.exchange.vo.ImportResultVO;
import com.team.capacity.person.dto.PersonListQueryDTO;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.person.vo.PersonVO;
import com.team.capacity.task.converter.TaskConverter;
import com.team.capacity.task.domain.TaskMemberAssembler;
import com.team.capacity.task.dto.TaskCreateDTO;
import com.team.capacity.task.dto.TaskItemDTO;
import com.team.capacity.task.dto.TaskListQueryDTO;
import com.team.capacity.task.dto.TaskMemberDTO;
import com.team.capacity.task.enums.VersionDescEnum;
import com.team.capacity.task.service.TaskQueryService;
import com.team.capacity.task.service.TaskWriteService;
import com.team.capacity.task.vo.TaskItemVO;
import com.team.capacity.task.vo.TaskMemberVO;
import com.team.capacity.task.vo.TaskVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 数据交换实现：模板 / 导入 / 导出 / 备份。
 *
 * <p>导入是本模块唯一有副作用的路径，流程严格按「解析 → 逐行映射 → 全通过才写」：
 * 边解析边写会让「前 N 行已入库、第 N+1 行报错」，重传时账无法对上。</p>
 *
 * <p>导入口径（2026-12-21 起）：一行 = 一个需求项；同一任务（同任务编号 + 任务名称）的多行归并为一个任务 + 多个需求项。
 * 任务编号已存在于库中时追加需求项（同名需求项报冲突），不新建重复任务；同组公共字段（日期、版本情况等）
 * 不一致时报行级错误；任一行有错整批不写（@Transactional 覆盖新建与追加）。</p>
 *
 * <p>写事务由本类 {@code @Transactional} 统一包住（新建走 createBatch、追加走 appendItems，两者 REQUIRED 加入同一事务），
 * 避免「部分任务已建、部分追加失败」的半写状态。</p>
 */
@Slf4j
@Service
public class ExchangeServiceImpl implements ExchangeService {

    /** 行级错误最多返回条数 */
    private static final int MAX_FAILED_ITEMS = 100;

    /** 导出上限（R-X17），超过不静默截断 */
    private static final int EXPORT_MAX_ROWS = 10000;

    /** 导出翻页时每页行数：列表接口单页上限就是 100 */
    private static final int EXPORT_PAGE_SIZE = 100;

    /** 备份里人员/任务的最大翻页次数，防止异常数据导致死循环 */
    private static final int MAX_PAGES = 200;

    /** xlsx（zip）文件头：PK\x03\x04 */
    private static final byte[] XLSX_MAGIC = {0x50, 0x4B, 0x03, 0x04};

    /** 模板 sheet 名 */
    private static final String SHEET_TEMPLATE = "任务导入";

    /** 模板说明 sheet 名 */
    private static final String SHEET_TEMPLATE_GUIDE = "填写说明";

    /** 导出 sheet 名 */
    private static final String SHEET_TASK = "任务";

    /** 备份里 6 个 sheet 名 */
    private static final String SHEET_BACKUP_PERSON = "人员";
    private static final String SHEET_BACKUP_TASK = "任务";
    private static final String SHEET_BACKUP_ITEM = "任务需求项";
    private static final String SHEET_BACKUP_MEMBER = "任务参与人";
    private static final String SHEET_BACKUP_SETTING = "系统配置";
    private static final String SHEET_BACKUP_CALENDAR = "工作日历";

    /** 文件名日期格式 */
    private static final DateTimeFormatter FILE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** 文件名时间格式 */
    private static final DateTimeFormatter FILE_DATE_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    /** 备份人员表的列 */
    private static final List<String> BACKUP_PERSON_HEAD = Arrays.asList(
            "姓名", "类型", "状态", "是否计入产能", "备注", "更新时间");

    /** 备份任务表的列：与任务导出列保持同源同序，见 {@link ExchangeColumn#exportColumns()} */

    /** 备份任务需求项明细表的列 */
    private static final List<String> BACKUP_ITEM_HEAD = Arrays.asList(
            "任务编号", "任务名称", "需求项名称", "总工作量", "功能工作量", "非功能工作量", "管控工作量",
            "厂商功能工作量", "厂商非功能工作量", "分行功能工作量", "分行非功能工作量",
            "功能点数", "功能测试工作量", "非功能测试工作量", "性能测试工作量");

    /** 备份参与人明细表的列 */
    private static final List<String> BACKUP_MEMBER_HEAD = Arrays.asList(
            "任务编号", "任务名称", "人员姓名", "是否负责人");

    /** 备份配置表的列 */
    private static final List<String> BACKUP_SETTING_HEAD = Arrays.asList("参数名", "参数值", "说明");

    /** 备份日历表的列 */
    private static final List<String> BACKUP_CALENDAR_HEAD = Arrays.asList("日期", "类型", "备注");

    /** 配置参数名的展示文案，与配置页一致 */
    private static final String SETTING_SATURATION = "饱和度系数";
    private static final String SETTING_ONLINE_EXCLUDED = "已投产任务是否移出已排期";
    private static final String SETTING_NEAR_DAYS = "里程碑临近天数";

    /** 参与人拼接分隔符，导出时用全角分号，与模板填写习惯一致 */
    private static final String MEMBER_JOINER = "；";

    private final TaskSheetParser parser = new TaskSheetParser();

    private final WorkbookWriter workbookWriter = new WorkbookWriter();

    private final PersonQueryService personQueryService;

    private final TaskQueryService taskQueryService;

    private final TaskWriteService taskWriteService;

    private final ConfigQueryService configQueryService;

    private final CalendarService calendarService;

    public ExchangeServiceImpl(PersonQueryService personQueryService,
                               TaskQueryService taskQueryService,
                               TaskWriteService taskWriteService,
                               ConfigQueryService configQueryService,
                               CalendarService calendarService) {
        this.personQueryService = personQueryService;
        this.taskQueryService = taskQueryService;
        this.taskWriteService = taskWriteService;
        this.configQueryService = configQueryService;
        this.calendarService = calendarService;
    }

    @Override
    public byte[] buildTaskTemplate() {
        List<WorkbookWriter.SheetSpec> sheets = new ArrayList<>(2);
        // 第 2 行起留空，不放示例行：给了示例行就必然有人忘删，结果导进去一条「示例任务」
        sheets.add(new WorkbookWriter.SheetSpec(SHEET_TEMPLATE,
                ExchangeColumn.templateHeaders(), Collections.emptyList()));
        sheets.add(new WorkbookWriter.SheetSpec(SHEET_TEMPLATE_GUIDE,
                headOf(Arrays.asList("列名", "是否必填", "填写说明")),
                buildGuideRows()));
        return writeToBytes(sheets);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ImportResultVO importTasks(MultipartFile file) {
        String fileName = resolveFileName(file);
        byte[] content = readContent(file, fileName);

        TaskSheetParser.ParseResult parsed = parser.parse(new ByteArrayInputStream(content));
        if (parsed.hasError()) {
            // 文件级失败：一句话说清，不列行（列不了，行内容本身不可信）
            throw new BizException(ErrorCode.FILE_INVALID, parsed.getError());
        }

        List<TaskImportRow> rows = parsed.getRows();
        Set<String> personNames = new LinkedHashSet<>();
        for (TaskImportRow row : rows) {
            collectPersonNames(row, personNames);
        }
        // 姓名 → 人员快照（含离场），整文件只查一次
        Map<String, PersonBriefVO> personMap = personQueryService.mapByNames(personNames);

        List<RowMapping> mapped = new ArrayList<>(rows.size());
        List<ImportFailureVO> failures = new ArrayList<>();
        for (TaskImportRow row : rows) {
            TaskRowMapper.RowOutcome outcome = TaskRowMapper.map(row, personMap);
            if (outcome.isFailed()) {
                failures.addAll(outcome.getFailures());
                continue;
            }
            mapped.add(new RowMapping(row.getRowNum(), outcome.getDto()));
        }

        ImportResultVO result = new ImportResultVO();
        result.setFileName(fileName);
        result.setTotal(rows.size());
        result.setSkipped(0);
        result.setSkippedNames(new ArrayList<>());
        result.setCreated(0);
        result.setAppended(0);
        result.setItemCreated(0);

        // 按（任务编号 + 任务名称）归并：同任务多行 = 一个任务 + 多个需求项
        Map<String, ImportGroup> groups = new LinkedHashMap<>();
        for (RowMapping mapping : mapped) {
            String key = mapping.dto.getTaskNo() + "\u0001" + mapping.dto.getTaskName();
            ImportGroup group = groups.get(key);
            if (group == null) {
                group = new ImportGroup(mapping.dto.getTaskNo(), mapping.dto.getTaskName());
                groups.put(key, group);
            }
            group.rows.add(mapping);
        }

        // 组内校验：公共字段一致 + 需求项名称不重复
        for (ImportGroup group : groups.values()) {
            validateGroupConsistency(group, failures);
        }

        // 查询库中已有任务（按任务编号）：已存在则追加需求项，不新建重复任务
        Set<String> taskNos = new LinkedHashSet<>();
        for (ImportGroup group : groups.values()) {
            taskNos.add(group.taskNo);
        }
        Map<String, List<TaskVO>> existingByNo = new HashMap<>();
        if (!taskNos.isEmpty()) {
            List<TaskVO> existingTasks = taskQueryService.listByTaskNos(taskNos);
            if (existingTasks != null) {
                for (TaskVO task : existingTasks) {
                    existingByNo.computeIfAbsent(task.getTaskNo(), key -> new ArrayList<>()).add(task);
                }
            }
        }

        List<TaskCreateDTO> toCreate = new ArrayList<>();
        List<AppendGroup> toAppend = new ArrayList<>();
        for (ImportGroup group : groups.values()) {
            List<TaskVO> existingList = existingByNo.get(group.taskNo);
            if (existingList == null || existingList.isEmpty()) {
                TaskCreateDTO dto = group.rows.get(0).dto;
                dto.setItems(groupItems(group));
                toCreate.add(dto);
                continue;
            }
            TaskVO existing = existingList.get(0);
            if (!group.taskName.equals(existing.getTaskName())) {
                for (RowMapping rm : group.rows) {
                    failures.add(new ImportFailureVO(rm.rowNum, ExchangeColumn.TASK_NAME.getHeader(),
                            "任务编号已存在且任务名称不一致（已有任务：" + existing.getTaskName() + "）"));
                }
                continue;
            }
            // 同名需求项冲突：与已有任务的需求项重名时拒绝，不写入
            Set<String> existingNames = new HashSet<>();
            if (existing.getItems() != null) {
                for (TaskItemVO item : existing.getItems()) {
                    if (StrUtil.isNotBlank(item.getItemName())) {
                        existingNames.add(item.getItemName().trim());
                    }
                }
            }
            boolean conflict = false;
            for (RowMapping rm : group.rows) {
                String itemName = rm.dto.getItems().get(0).getItemName().trim();
                if (existingNames.contains(itemName)) {
                    failures.add(new ImportFailureVO(rm.rowNum, ExchangeColumn.REQ_ITEM_NAME.getHeader(),
                            "同名需求项已存在：" + itemName));
                    conflict = true;
                }
            }
            validateAgainstExisting(group, existing, failures);
            if (!conflict) {
                toAppend.add(new AppendGroup(existing.getTaskId(), groupItems(group)));
            }
        }

        if (!failures.isEmpty()) {
            result.setFailedCount(failures.size());
            result.setFailed(capFailures(failures));
            log.info("导入校验未通过：file={}，total={}，失败={} 处，本批未写入任何任务",
                    fileName, rows.size(), failures.size());
            return result;
        }

        int taskCreated;
        int taskAppended = 0;
        try {
            taskCreated = toCreate.isEmpty() ? 0 : taskWriteService.createBatch(toCreate);
            for (AppendGroup append : toAppend) {
                taskWriteService.appendItems(append.taskId, append.items);
                taskAppended++;
            }
        } catch (BizException e) {
            throw translateWriteFailure(e);
        }
        result.setCreated(taskCreated);
        result.setAppended(taskAppended);
        result.setItemCreated(mapped.size());
        result.setFailedCount(0);
        log.info("导入完成：file={}，总行数={}，新建任务={}，追加需求项任务={}，写入需求项={}，operator={}",
                fileName, rows.size(), taskCreated, taskAppended, mapped.size(), AuthContext.currentUserId());
        return result;
    }

    /**
     * 组内一致性校验：同任务多行的公共字段必须一致，需求项名称不可重复。
     *
     * @param group    任务分组
     * @param failures 失败收集器
     */
    private void validateGroupConsistency(ImportGroup group, List<ImportFailureVO> failures) {
        RowMapping first = group.rows.get(0);
        Set<String> itemNames = new HashSet<>();
        for (RowMapping rm : group.rows) {
            String itemName = rm.dto.getItems().get(0).getItemName();
            if (!itemNames.add(itemName)) {
                failures.add(new ImportFailureVO(rm.rowNum, ExchangeColumn.REQ_ITEM_NAME.getHeader(),
                        "同一任务下需求项名称重复：" + itemName));
            }
            if (rm == first) {
                continue;
            }
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.TASK_CATEGORY,
                    first.dto.getTaskCategory(), rm.dto.getTaskCategory());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.TASK_TYPE,
                    first.dto.getTaskType(), rm.dto.getTaskType());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.SOFTWARE_CENTER_REQ_NO,
                    first.dto.getSoftwareCenterReqNo(), rm.dto.getSoftwareCenterReqNo());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.LEAD_DEPT_NAME,
                    first.dto.getLeadDeptName(), rm.dto.getLeadDeptName());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.LEAD_PRODUCT_NAME,
                    first.dto.getLeadProductName(), rm.dto.getLeadProductName());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.PLANNED_BATCH,
                    first.dto.getPlannedBatch(), rm.dto.getPlannedBatch());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.TASK_SHEET_STATUS,
                    first.dto.getTaskSheetStatus(), rm.dto.getTaskSheetStatus());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.PRODUCT_EN_NAME,
                    first.dto.getProductEnName(), rm.dto.getProductEnName());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.VERSION_DESC,
                    first.dto.getVersionDesc(), rm.dto.getVersionDesc());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.IMPL_DEPT_NAME,
                    first.dto.getImplDeptName(), rm.dto.getImplDeptName());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.IMPL_TEAM_NAME,
                    first.dto.getImplTeamName(), rm.dto.getImplTeamName());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.DESCRIPTION,
                    first.dto.getDescription(), rm.dto.getDescription());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.FT_DATE,
                    first.dto.getFtDate(), rm.dto.getFtDate());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.RELEASE_DATE,
                    first.dto.getReleaseDate(), rm.dto.getReleaseDate());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.PROD_DATE,
                    first.dto.getProdDate(), rm.dto.getProdDate());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.PLAN_START,
                    first.dto.getPlanStartDate(), rm.dto.getPlanStartDate());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.PLAN_END,
                    first.dto.getPlanEndDate(), rm.dto.getPlanEndDate());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.PRIORITY,
                    first.dto.getPriority(), rm.dto.getPriority());
            compareGroupField(failures, rm, first.rowNum, ExchangeColumn.MEMBERS,
                    membersSignature(first.dto.getMembers()), membersSignature(rm.dto.getMembers()));
        }
    }

    /**
     * 与库中已有任务比对公共字段：模板列严格一致；兼容列（描述/计划日期/优先级/参与人）仅在导入行填写时比对。
     *
     * @param group    任务分组
     * @param existing 已有任务
     * @param failures 失败收集器
     */
    private void validateAgainstExisting(ImportGroup group, TaskVO existing, List<ImportFailureVO> failures) {
        TaskCreateDTO head = group.rows.get(0).dto;
        for (RowMapping rm : group.rows) {
            compareWithExisting(failures, rm, ExchangeColumn.TASK_CATEGORY, head.getTaskCategory(),
                    existing.getTaskCategory());
            compareWithExisting(failures, rm, ExchangeColumn.TASK_TYPE, head.getTaskType(), existing.getTaskType());
            compareWithExisting(failures, rm, ExchangeColumn.SOFTWARE_CENTER_REQ_NO,
                    head.getSoftwareCenterReqNo(), existing.getSoftwareCenterReqNo());
            compareWithExisting(failures, rm, ExchangeColumn.LEAD_DEPT_NAME,
                    head.getLeadDeptName(), existing.getLeadDeptName());
            compareWithExisting(failures, rm, ExchangeColumn.LEAD_PRODUCT_NAME,
                    head.getLeadProductName(), existing.getLeadProductName());
            compareWithExisting(failures, rm, ExchangeColumn.PLANNED_BATCH,
                    head.getPlannedBatch(), existing.getPlannedBatch());
            compareWithExisting(failures, rm, ExchangeColumn.TASK_SHEET_STATUS,
                    head.getTaskSheetStatus(), existing.getTaskSheetStatus());
            compareWithExisting(failures, rm, ExchangeColumn.PRODUCT_EN_NAME,
                    head.getProductEnName(), existing.getProductEnName());
            compareWithExisting(failures, rm, ExchangeColumn.VERSION_DESC,
                    head.getVersionDesc(), existing.getVersionDesc());
            compareWithExisting(failures, rm, ExchangeColumn.IMPL_DEPT_NAME,
                    head.getImplDeptName(), existing.getImplDeptName());
            compareWithExisting(failures, rm, ExchangeColumn.IMPL_TEAM_NAME,
                    head.getImplTeamName(), existing.getImplTeamName());
            compareWithExisting(failures, rm, ExchangeColumn.FT_DATE,
                    dateText(head.getFtDate()), existing.getFtDate());
            compareWithExisting(failures, rm, ExchangeColumn.RELEASE_DATE,
                    dateText(head.getReleaseDate()), existing.getReleaseDate());
            compareWithExisting(failures, rm, ExchangeColumn.PROD_DATE,
                    dateText(head.getProdDate()), existing.getProdDate());
            // 兼容列：仅在导入行填写时比对
            if (head.getDescription() != null) {
                compareWithExisting(failures, rm, ExchangeColumn.DESCRIPTION,
                        head.getDescription(), existing.getDescription());
            }
            if (head.getPlanStartDate() != null) {
                compareWithExisting(failures, rm, ExchangeColumn.PLAN_START,
                        dateText(head.getPlanStartDate()), existing.getPlanStartDate());
            }
            if (head.getPlanEndDate() != null) {
                compareWithExisting(failures, rm, ExchangeColumn.PLAN_END,
                        dateText(head.getPlanEndDate()), existing.getPlanEndDate());
            }
            if (head.getPriority() != null) {
                compareWithExisting(failures, rm, ExchangeColumn.PRIORITY,
                        TaskMemberAssembler.normalizePriority(head.getPriority()), existing.getPriority());
            }
            if (head.getMembers() != null && !head.getMembers().isEmpty()) {
                String importMembers = membersSignature(head.getMembers());
                String existingMembers = existingMembersSignature(existing.getMembers());
                if (!importMembers.equals(existingMembers)) {
                    failures.add(new ImportFailureVO(rm.rowNum, ExchangeColumn.MEMBERS.getHeader(),
                            "与已有任务不一致（任务编号已存在）"));
                }
            }
        }
    }

    private void compareGroupField(List<ImportFailureVO> failures, RowMapping rm, int firstRowNum,
                                   ExchangeColumn column, Object firstValue, Object currentValue) {
        if (!java.util.Objects.equals(firstValue, currentValue)) {
            failures.add(new ImportFailureVO(rm.rowNum, column.getHeader(),
                    "与第 " + firstRowNum + " 行不一致（同一任务下各行的" + column.getHeader() + "必须一致）"));
        }
    }

    private void compareWithExisting(List<ImportFailureVO> failures, RowMapping rm, ExchangeColumn column,
                                     Object importValue, Object existingValue) {
        if (!java.util.Objects.equals(importValue, existingValue)) {
            failures.add(new ImportFailureVO(rm.rowNum, column.getHeader(),
                    "与已有任务不一致（任务编号已存在，仅可追加新需求项）"));
        }
    }

    /**
     * 参与人签名：按 personId + isOwner 排序拼接，用于一致性比较。
     *
     * @param members 参与人入参
     * @return 签名串
     */
    private String membersSignature(List<TaskMemberDTO> members) {
        if (members == null || members.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>(members.size());
        for (TaskMemberDTO member : members) {
            parts.add(member.getPersonId() + ":" + member.getIsOwner());
        }
        Collections.sort(parts);
        return String.join(",", parts);
    }

    /**
     * 已有任务的参与人签名（与入参签名同格式）。
     *
     * @param members 参与人视图
     * @return 签名串
     */
    private String existingMembersSignature(List<TaskMemberVO> members) {
        if (members == null || members.isEmpty()) {
            return "";
        }
        List<String> parts = new ArrayList<>(members.size());
        for (TaskMemberVO member : members) {
            parts.add(member.getPersonId() + ":" + member.getIsOwner());
        }
        Collections.sort(parts);
        return String.join(",", parts);
    }

    private String dateText(LocalDate date) {
        return date == null ? null : TaskConverter.formatDate(date);
    }

    /**
     * 把分组内各行需求项按行序合并为列表。
     *
     * @param group 任务分组
     * @return 需求项列表
     */
    private List<TaskItemDTO> groupItems(ImportGroup group) {
        List<TaskItemDTO> items = new ArrayList<>(group.rows.size());
        for (RowMapping rm : group.rows) {
            items.add(rm.dto.getItems().get(0));
        }
        return items;
    }

    /**
     * 一行映射结果 + 行号（用于分组归并后的错误定位）。
     */
    private static final class RowMapping {

        private final int rowNum;

        private final TaskCreateDTO dto;

        private RowMapping(int rowNum, TaskCreateDTO dto) {
            this.rowNum = rowNum;
            this.dto = dto;
        }
    }

    /**
     * 同一任务（任务编号 + 任务名称）的多行需求项分组。
     */
    private static final class ImportGroup {

        private final String taskNo;

        private final String taskName;

        private final List<RowMapping> rows = new ArrayList<>();

        private ImportGroup(String taskNo, String taskName) {
            this.taskNo = taskNo;
            this.taskName = taskName;
        }
    }

    /**
     * 追加需求项到已有任务的任务分组。
     */
    private static final class AppendGroup {

        private final String taskId;

        private final List<TaskItemDTO> items;

        private AppendGroup(String taskId, List<TaskItemDTO> items) {
            this.taskId = taskId;
            this.items = items;
        }
    }

    @Override
    public byte[] exportTasks(TaskListQueryDTO query) {
        TaskListQueryDTO condition = query == null ? new TaskListQueryDTO() : query;
        condition.setPageNo(1);
        condition.setPageSize(EXPORT_PAGE_SIZE);

        List<List<Object>> rows = new ArrayList<>();
        int pageNo = 1;
        int fetched = 0;
        while (true) {
            condition.setPageNo(pageNo);
            PageResult<TaskVO> page = taskQueryService.list(condition);
            List<TaskVO> tasks = page.getList() == null ? Collections.emptyList() : page.getList();
            fetched += tasks.size();
            if (!tasks.isEmpty()) {
                List<String> ids = tasks.stream().map(TaskVO::getTaskId).collect(Collectors.toList());
                Map<String, List<TaskItemVO>> itemsByTask = taskQueryService.mapItemsByTaskIds(ids);
                for (TaskVO task : tasks) {
                    List<TaskItemVO> items = itemsByTask == null ? null : itemsByTask.get(task.getTaskId());
                    if (items == null || items.isEmpty()) {
                        rows.add(exportRow(task, null));
                        checkExportLimit(rows);
                    } else {
                        // 导出按「任务 × 需求项」展开，列与导入模板一致，导出的文件可直接再导入
                        for (TaskItemVO item : items) {
                            rows.add(exportRow(task, item));
                            checkExportLimit(rows);
                        }
                    }
                }
            }
            if (tasks.isEmpty() || fetched >= page.getTotal() || pageNo >= MAX_PAGES) {
                break;
            }
            pageNo++;
        }

        List<WorkbookWriter.SheetSpec> sheets = Collections.singletonList(
                new WorkbookWriter.SheetSpec(SHEET_TASK, ExchangeColumn.exportHeaders(), rows));
        log.info("任务导出：{} 行", rows.size());
        return writeToBytes(sheets);
    }

    @Override
    public byte[] exportBackup() {
        List<WorkbookWriter.SheetSpec> sheets = new ArrayList<>(6);
        sheets.add(new WorkbookWriter.SheetSpec(SHEET_BACKUP_PERSON, headOf(BACKUP_PERSON_HEAD), backupPersons()));
        List<TaskVO> tasks = listAllTasks();
        Map<String, List<TaskItemVO>> itemsByTask = tasks.isEmpty() ? Collections.emptyMap()
                : taskQueryService.mapItemsByTaskIds(
                        tasks.stream().map(TaskVO::getTaskId).collect(Collectors.toList()));
        // 任务 sheet 直接复用导出列定义：按「任务 × 需求项」展开，保证与导出、导入模板同源
        List<List<Object>> taskRows = new ArrayList<>(tasks.size());
        for (TaskVO task : tasks) {
            List<TaskItemVO> items = itemsByTask.get(task.getTaskId());
            if (items == null || items.isEmpty()) {
                taskRows.add(exportRow(task, null));
            } else {
                for (TaskItemVO item : items) {
                    taskRows.add(exportRow(task, item));
                }
            }
        }
        sheets.add(new WorkbookWriter.SheetSpec(SHEET_BACKUP_TASK, ExchangeColumn.exportHeaders(), taskRows));
        sheets.add(new WorkbookWriter.SheetSpec(SHEET_BACKUP_ITEM, headOf(BACKUP_ITEM_HEAD),
                backupItems(tasks, itemsByTask)));
        sheets.add(new WorkbookWriter.SheetSpec(SHEET_BACKUP_MEMBER, headOf(BACKUP_MEMBER_HEAD), backupMembers(tasks)));
        sheets.add(new WorkbookWriter.SheetSpec(SHEET_BACKUP_SETTING, headOf(BACKUP_SETTING_HEAD), backupSettings()));
        sheets.add(new WorkbookWriter.SheetSpec(SHEET_BACKUP_CALENDAR, headOf(BACKUP_CALENDAR_HEAD), backupCalendar()));
        log.info("全量备份导出：人员/任务/任务需求项/参与人/配置/日历 共 6 个 sheet");
        return writeToBytes(sheets);
    }

    /**
     * 导出上限检查：超限直接报错，不静默截断。
     *
     * @param rows 已拼装导出行
     */
    private void checkExportLimit(List<List<Object>> rows) {
        if (rows.size() > EXPORT_MAX_ROWS) {
            // 不静默截断：少了 2000 行却显示「导出成功」是最坏的一种体验
            throw new BizException(ErrorCode.IMPORT_INVALID,
                    "导出结果超过 " + EXPORT_MAX_ROWS + " 行，请缩小筛选范围后重试");
        }
    }

    /**
     * 生成模板文件名，形如 {@code 任务导入模板_20261208.xlsx}。
     *
     * @return 文件名
     */
    public String templateFileName() {
        return "任务导入模板_" + LocalDate.now().format(FILE_DATE) + ".xlsx";
    }

    /**
     * 生成任务导出文件名，形如 {@code 任务导出_202612081635.xlsx}。
     *
     * @return 文件名
     */
    public String exportFileName() {
        return "任务导出_" + LocalDateTime.now().format(FILE_DATE_TIME) + ".xlsx";
    }

    /**
     * 生成备份文件名，形如 {@code 团队产能数据备份_202612081635.xlsx}。
     *
     * @return 文件名
     */
    public String backupFileName() {
        return "团队产能数据备份_" + LocalDateTime.now().format(FILE_DATE_TIME) + ".xlsx";
    }

    // ------------------------------------------------------------------ 导入辅助

    private String resolveFileName(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.FILE_INVALID, "请选择要导入的文件");
        }
        String original = file.getOriginalFilename();
        return StrUtil.blankToDefault(original, "未命名文件");
    }

    /**
     * 读文件并做「扩展名 + 魔数」双重校验（R-X01）。
     *
     * <p>只看扩展名挡不住「.xls 改名成 .xlsx」：那样 easyexcel 会按 OOXML 解析失败，
     * 用户得到的提示是「文件无法解析」而不是「请另存为 .xlsx」，多绕一圈。
     * 读了字节再判魔数，能把「格式不对」和「文件损坏」分开说。</p>
     */
    private byte[] readContent(MultipartFile file, String fileName) {
        if (!fileName.toLowerCase().endsWith(".xlsx")) {
            throw new BizException(ErrorCode.FILE_INVALID,
                    "只支持 .xlsx 文件，请用模板「另存为」.xlsx 后再上传");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            log.warn("读取上传文件失败：{}", fileName, e);
            throw new BizException(ErrorCode.FILE_INVALID, "文件读取失败，请重新上传");
        }
        if (content.length < XLSX_MAGIC.length || !isXlsx(content)) {
            throw new BizException(ErrorCode.FILE_INVALID,
                    "文件不是有效的 .xlsx（可能是 .xls 或文本文件改了后缀），请用模板另存为 .xlsx");
        }
        return content;
    }

    private boolean isXlsx(byte[] content) {
        for (int i = 0; i < XLSX_MAGIC.length; i++) {
            if (content[i] != XLSX_MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 收集一行里出现的所有姓名（参与人 + 负责人）。
     *
     * <p>负责人也要收：即使它不在参与人里（这是行级错误），预查仍要能判断
     * 「这个人不存在」与「这个人存在但没写进参与人」，否则错误提示会指错方向。</p>
     */
    private void collectPersonNames(TaskImportRow row, Set<String> personNames) {
        for (String part : row.getMembers().split("[;；,，、]")) {
            String name = part.trim();
            if (!name.isEmpty()) {
                personNames.add(name);
            }
        }
        String owner = row.getOwner();
        if (!owner.isEmpty()) {
            personNames.add(owner);
        }
    }

    /**
     * 截断行级错误到 100 条，并按行号、列序排序。
     *
     * <p>排序是给弹窗用的：用户从上往下改，顺序乱的错误列表会让他来回翻。</p>
     */
    private List<ImportFailureVO> capFailures(List<ImportFailureVO> failures) {
        failures.sort((left, right) -> {
            int byRow = Integer.compare(left.getRow(), right.getRow());
            return byRow != 0 ? byRow : Integer.compare(columnOrder(left.getColumn()), columnOrder(right.getColumn()));
        });
        int size = Math.min(failures.size(), MAX_FAILED_ITEMS);
        return new ArrayList<>(failures.subList(0, size));
    }

    /**
     * 列名 → 列序，用于同一行内多错的稳定排序。
     *
     * @param column 列名，可能为 null 或空
     * @return 列序，未识别排最后
     */
    private int columnOrder(String column) {
        ExchangeColumn resolved = ExchangeColumn.resolve(column);
        return resolved == null ? Integer.MAX_VALUE : resolved.ordinal();
    }

    /**
     * 把写阶段的业务异常翻译成导入语义的 2004。
     *
     * <p>可预期的并发情况：参与人在这两步之间被置离场（2002），属「数据变了，你重传一次就好」，
     * 不该报成系统错误。</p>
     */
    private BizException translateWriteFailure(BizException e) {
        if (e.getCode() == ErrorCode.MEMBER_INVALID.getCode()) {
            return new BizException(ErrorCode.IMPORT_INVALID, "参与人状态已变化，请重新上传");
        }
        return e;
    }

    // ------------------------------------------------------------------ 导出辅助

    /**
     * 按 {@link ExchangeColumn#exportColumns()} 的顺序拼一行，避免「加列忘了改这里」。
     *
     * <p>导出列包含 29 个模板列 + 6 个兼容列 + 更新时间：导出文件可直接再导入，
     * 且任务编号、任务单状态、里程碑日期、工作量明细都能在导出里核对。</p>
     */
    private List<Object> exportRow(TaskVO task, TaskItemVO item) {
        Map<ExchangeColumn, Object> values = new EnumMap<>(ExchangeColumn.class);
        values.put(ExchangeColumn.TASK_NAME, task.getTaskName());
        values.put(ExchangeColumn.TASK_NO, task.getTaskNo());
        values.put(ExchangeColumn.TASK_CATEGORY, task.getTaskCategory());
        values.put(ExchangeColumn.TASK_TYPE, task.getTaskType());
        values.put(ExchangeColumn.SOFTWARE_CENTER_REQ_NO, task.getSoftwareCenterReqNo());
        values.put(ExchangeColumn.LEAD_DEPT_NAME, task.getLeadDeptName());
        values.put(ExchangeColumn.LEAD_PRODUCT_NAME, task.getLeadProductName());
        values.put(ExchangeColumn.PLANNED_BATCH, task.getPlannedBatch());
        values.put(ExchangeColumn.TASK_SHEET_STATUS, task.getTaskSheetStatus());
        values.put(ExchangeColumn.TASK_STATUS, task.getStatusDesc());
        // 需求项级列取自当前需求项行（任务无需求项时全部为空）
        values.put(ExchangeColumn.REQ_ITEM_NAME, item == null ? null : item.getItemName());
        values.put(ExchangeColumn.PRODUCT_EN_NAME, task.getProductEnName());
        values.put(ExchangeColumn.VERSION_DESC, task.getVersionDesc());
        values.put(ExchangeColumn.IMPL_DEPT_NAME, task.getImplDeptName());
        values.put(ExchangeColumn.IMPL_TEAM_NAME, task.getImplTeamName());
        values.put(ExchangeColumn.FT_DATE, task.getFtDate());
        values.put(ExchangeColumn.RELEASE_DATE, task.getReleaseDate());
        values.put(ExchangeColumn.PROD_DATE, task.getProdDate());
        values.put(ExchangeColumn.WORKLOAD, item == null ? null : item.getWorkload());
        values.put(ExchangeColumn.FUNC_WORKLOAD, item == null ? null : item.getFuncWorkload());
        values.put(ExchangeColumn.NON_FUNC_WORKLOAD, item == null ? null : item.getNonFuncWorkload());
        values.put(ExchangeColumn.CONTROL_WORKLOAD, item == null ? null : item.getControlWorkload());
        values.put(ExchangeColumn.VENDOR_FUNC_WORKLOAD, item == null ? null : item.getVendorFuncWorkload());
        values.put(ExchangeColumn.VENDOR_NON_FUNC_WORKLOAD, item == null ? null : item.getVendorNonFuncWorkload());
        values.put(ExchangeColumn.BRANCH_FUNC_WORKLOAD, item == null ? null : item.getBranchFuncWorkload());
        values.put(ExchangeColumn.BRANCH_NON_FUNC_WORKLOAD, item == null ? null : item.getBranchNonFuncWorkload());
        values.put(ExchangeColumn.FUNCTION_POINT, item == null ? null : item.getFunctionPoint());
        values.put(ExchangeColumn.FUNC_TEST_WORKLOAD, item == null ? null : item.getFuncTestWorkload());
        values.put(ExchangeColumn.NON_FUNC_TEST_WORKLOAD, item == null ? null : item.getNonFuncTestWorkload());
        values.put(ExchangeColumn.PERF_TEST_WORKLOAD, item == null ? null : item.getPerfTestWorkload());
        values.put(ExchangeColumn.DESCRIPTION, task.getDescription());
        values.put(ExchangeColumn.PLAN_START, task.getPlanStartDate());
        values.put(ExchangeColumn.PLAN_END, task.getPlanEndDate());
        values.put(ExchangeColumn.PRIORITY, task.getPriorityDesc());
        values.put(ExchangeColumn.MEMBERS, joinMemberNames(task.getMembers()));
        values.put(ExchangeColumn.OWNER, task.getOwnerPersonName());
        values.put(ExchangeColumn.UPDATED_AT, task.getUpdatedAt());

        List<Object> row = new ArrayList<>(ExchangeColumn.exportColumns().size());
        for (ExchangeColumn column : ExchangeColumn.exportColumns()) {
            row.add(values.get(column));
        }
        return row;
    }

    /**
     * 需求项明细 sheet：一行一个需求项，便于备份时可读与核对。
     *
     * @param tasks       任务列表
     * @param itemsByTask 任务 ID → 需求项列表
     * @return 行数据
     */
    private List<List<Object>> backupItems(List<TaskVO> tasks, Map<String, List<TaskItemVO>> itemsByTask) {
        List<List<Object>> rows = new ArrayList<>();
        for (TaskVO task : tasks) {
            List<TaskItemVO> items = itemsByTask.get(task.getTaskId());
            if (items == null) {
                continue;
            }
            for (TaskItemVO item : items) {
                rows.add(Arrays.asList(
                        task.getTaskNo(), task.getTaskName(), item.getItemName(),
                        item.getWorkload(), item.getFuncWorkload(), item.getNonFuncWorkload(),
                        item.getControlWorkload(), item.getVendorFuncWorkload(), item.getVendorNonFuncWorkload(),
                        item.getBranchFuncWorkload(), item.getBranchNonFuncWorkload(), item.getFunctionPoint(),
                        item.getFuncTestWorkload(), item.getNonFuncTestWorkload(), item.getPerfTestWorkload()));
            }
        }
        return rows;
    }

    private String joinMemberNames(List<TaskMemberVO> members) {
        if (members == null || members.isEmpty()) {
            return "";
        }
        return members.stream()
                .map(TaskMemberVO::getPersonName)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.joining(MEMBER_JOINER));
    }

    /**
     * 取全量任务（未删除），按 100 行翻页。
     */
    private List<TaskVO> listAllTasks() {
        TaskListQueryDTO condition = new TaskListQueryDTO();
        condition.setScope("all");
        condition.setPageSize(EXPORT_PAGE_SIZE);
        List<TaskVO> tasks = new ArrayList<>();
        for (int pageNo = 1; pageNo <= MAX_PAGES; pageNo++) {
            condition.setPageNo(pageNo);
            PageResult<TaskVO> page = taskQueryService.list(condition);
            tasks.addAll(page.getList());
            if (page.getList().isEmpty() || tasks.size() >= page.getTotal()) {
                break;
            }
        }
        return tasks;
    }

    private List<List<Object>> backupPersons() {
        PersonListQueryDTO condition = new PersonListQueryDTO();
        condition.setPageSize(EXPORT_PAGE_SIZE);
        List<List<Object>> rows = new ArrayList<>();
        for (int pageNo = 1; pageNo <= MAX_PAGES; pageNo++) {
            condition.setPageNo(pageNo);
            PageResult<PersonVO> page = personQueryService.list(condition);
            for (PersonVO person : page.getList()) {
                rows.add(Arrays.asList(
                        person.getPersonName(),
                        person.getPersonTypeDesc(),
                        person.getStatusDesc(),
                        Integer.valueOf(1).equals(person.getCapacityFlag()) ? "是" : "否",
                        person.getRemark(),
                        person.getUpdatedAt()));
            }
            if (page.getList().isEmpty() || rows.size() >= page.getTotal()) {
                break;
            }
        }
        return rows;
    }

    /**
     * 参与人明细 sheet：一行一个「任务 × 人员」。
     *
     * <p>任务 sheet 里已有「参与人（分号拼接）」列，看起来重复。但备份的用途是
     * 「人看得懂 + 能核对」：拼接列适合扫读，一旦要统计「某人参与了几个任务」就没法用公式。
     * 多一个明细 sheet 的成本是几十行代码，收益是备份文件能直接做透视表。</p>
     */
    private List<List<Object>> backupMembers(List<TaskVO> tasks) {
        List<List<Object>> rows = new ArrayList<>();
        for (TaskVO task : tasks) {
            if (task.getMembers() == null) {
                continue;
            }
            for (TaskMemberVO member : task.getMembers()) {
                rows.add(Arrays.asList(
                        task.getTaskNo(),
                        task.getTaskName(),
                        member.getPersonName(),
                        Integer.valueOf(1).equals(member.getIsOwner()) ? "是" : "否"));
            }
        }
        return rows;
    }

    private List<List<Object>> backupSettings() {
        SettingSnapshot snapshot = configQueryService.current();
        List<List<Object>> rows = new ArrayList<>(3);
        rows.add(Arrays.asList(SETTING_SATURATION,
                snapshot.getSaturationFactor().toPlainString(),
                "负载等级判定用：负载率 = 已排期工作量 / (区间工作日 × 系数)"));
        rows.add(Arrays.asList(SETTING_ONLINE_EXCLUDED,
                snapshot.getOnlineExcluded() == 1 ? "是" : "否",
                "是表示已投产任务不计入已排期工作量"));
        rows.add(Arrays.asList(SETTING_NEAR_DAYS,
                String.valueOf(snapshot.getNearDays()),
                "任务列表页「里程碑临近」的窗口天数"));
        return rows;
    }

    private List<List<Object>> backupCalendar() {
        List<CalendarExceptionVO> exceptions = calendarService.listAllExceptions();
        List<List<Object>> rows = new ArrayList<>(exceptions.size());
        for (CalendarExceptionVO exception : exceptions) {
            rows.add(Arrays.asList(
                    exception.getCalendarDate(),
                    Integer.valueOf(1).equals(exception.getDayType()) ? "工作日" : "节假日",
                    exception.getRemark()));
        }
        return rows;
    }

    // ------------------------------------------------------------------ 公共小工具

    private List<List<String>> headOf(List<String> headers) {
        List<List<String>> head = new ArrayList<>(headers.size());
        for (String header : headers) {
            head.add(Collections.singletonList(header));
        }
        return head;
    }

    /**
     * 模板「填写说明」的内容：逐列说明 + 五条注意。
     *
     * <p>五条注意都是「不看就会出错」的：编号/名称允许重复（大任务 + 需求项）、
     * 导入不做去重、计划日期自动推导、状态留空按待开始、参与人是兼容列。</p>
     */
    private List<List<Object>> buildGuideRows() {
        List<List<Object>> rows = new ArrayList<>();
        for (ExchangeColumn column : ExchangeColumn.templateColumns()) {
            rows.add(Arrays.asList(
                    column.getHeader(),
                    column.isRequired() ? "必填" : "选填",
                    guideText(column)));
        }
        rows.add(Arrays.asList("注意 1", "", "任务编号手工填写，必填、不超过 24 字，创建后不可修改；"
                + "同一任务的多行需填写相同的任务编号与任务名称，每行一个需求项（需求项名称必填）"));
        rows.add(Arrays.asList("注意 2", "", "导入按任务编号归并：同文件内相同任务编号+任务名称的多行合并为一个任务和多个需求项；"
                + "库中已存在该任务编号时追加需求项，同名需求项会报冲突，任务级公共字段与已有任务不一致也会报错"));
        rows.add(Arrays.asList("注意 3", "", "模板不含计划开始/结束日期：留空保持为空，"
                + "如需指定可自行添加「计划开始日期」「计划结束日期」列；同一任务各行的日期、版本情况、任务分类等公共字段必须一致"));
        rows.add(Arrays.asList("注意 4", "", "「任务单状态」为任务单自身状态（如 归档），与任务状态（待开始/开发中/投产完成等）不是同一概念；"
                + "任务状态由系统维护，不随导入的状态列改变"));
        rows.add(Arrays.asList("注意 5", "", "参与人、负责人、优先级、描述为兼容列（模板不含）；自行加表头即可填写，"
                + "填写参与人时负责人必填且必须是参与人之一"));
        return rows;
    }

    private String guideText(ExchangeColumn column) {
        switch (column) {
            case TASK_NAME:
                return "不超过 100 字；同一任务的多行填写相同名称";
            case TASK_NO:
                return "必填，不超过 24 字，创建后不可修改；同一任务的多行填写相同编号，已存在时追加需求项";
            case TASK_CATEGORY:
                return "不超过 32 字；同一任务各行须一致";
            case TASK_TYPE:
                return "不超过 32 字";
            case SOFTWARE_CENTER_REQ_NO:
                return "不超过 64 字";
            case LEAD_DEPT_NAME:
                return "不超过 100 字";
            case LEAD_PRODUCT_NAME:
                return "不超过 100 字";
            case PLANNED_BATCH:
                return "不超过 50 字";
            case TASK_SHEET_STATUS:
                return "不超过 32 字，如 归档；与任务状态（开发中/投产完成等）无关";
            case REQ_ITEM_NAME:
                return "必填，不超过 200 字；同一任务下不可重名";
            case PRODUCT_EN_NAME:
                return "不超过 100 字";
            case VERSION_DESC:
                return "必填，只能填写：" + VersionDescEnum.allowedText();
            case IMPL_DEPT_NAME:
                return "不超过 100 字";
            case IMPL_TEAM_NAME:
                return "不超过 100 字";
            case FT_DATE:
                return "日期或 Excel 日期格式，支持 2026-03-01 / 2026/3/1 / 2026.3.1；不能晚于正式版本时间";
            case RELEASE_DATE:
                return "不能早于测试版本时间，不能晚于投产时间";
            case PROD_DATE:
                return "不能早于正式版本时间";
            case WORKLOAD:
                return "需求项总工作量，0 ~ 9999.9（可为 0），必须是 0.5 的整数倍；任务总工作量为各需求项之和";
            case FUNC_WORKLOAD:
            case NON_FUNC_WORKLOAD:
            case CONTROL_WORKLOAD:
            case VENDOR_FUNC_WORKLOAD:
            case VENDOR_NON_FUNC_WORKLOAD:
            case BRANCH_FUNC_WORKLOAD:
            case BRANCH_NON_FUNC_WORKLOAD:
            case FUNC_TEST_WORKLOAD:
            case NON_FUNC_TEST_WORKLOAD:
            case PERF_TEST_WORKLOAD:
                return "非负数，最多 1 位小数，留空表示未填写";
            case FUNCTION_POINT:
                return "非负数，最多 2 位小数，留空表示未填写";
            case DESCRIPTION:
                return "兼容列（模板不含），不超过 1000 字";
            case PLAN_START:
                return "兼容列（模板不含），选填；同一任务各行须一致";
            case PLAN_END:
                return "兼容列（模板不含），选填；同一任务各行须一致";
            case PRIORITY:
                return "兼容列（模板不含），高/中/低 或 1/2/3，留空按「中」";
            case MEMBERS:
                return "兼容列（模板不含），多个用分号或逗号隔开，离场人员不能作为参与人";
            case OWNER:
                return "兼容列（模板不含），填写参与人时必填，且必须是参与人之一";
            default:
                return "";
        }
    }

    private byte[] writeToBytes(List<WorkbookWriter.SheetSpec> sheets) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbookWriter.write(out, sheets);
        return out.toByteArray();
    }
}
