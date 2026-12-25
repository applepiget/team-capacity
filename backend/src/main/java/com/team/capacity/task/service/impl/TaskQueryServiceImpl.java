package com.team.capacity.task.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.service.ConfigQueryService;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.task.converter.TaskConverter;
import com.team.capacity.task.domain.TaskStatusResolver;
import com.team.capacity.task.dto.TaskListQueryDTO;
import com.team.capacity.task.entity.TaskEntity;
import com.team.capacity.task.entity.TaskItemEntity;
import com.team.capacity.task.entity.TaskMemberEntity;
import com.team.capacity.task.enums.MilestoneTypeEnum;
import com.team.capacity.task.enums.TaskStatusEnum;
import com.team.capacity.task.enums.VersionDescEnum;
import com.team.capacity.task.mapper.TaskItemMapper;
import com.team.capacity.task.mapper.TaskMapper;
import com.team.capacity.task.mapper.TaskMemberMapper;
import com.team.capacity.task.service.TaskQueryService;
import com.team.capacity.task.vo.DeliveryBucketVO;
import com.team.capacity.task.vo.DeliveryStatsVO;
import com.team.capacity.task.vo.MilestoneItemVO;
import com.team.capacity.task.vo.MilestoneUpcomingVO;
import com.team.capacity.task.vo.TaskItemVO;
import com.team.capacity.task.vo.TaskMemberBriefVO;
import com.team.capacity.task.vo.TaskSliceVO;
import com.team.capacity.task.vo.TaskVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 任务查询实现：全部单表查询，跨表一律「批量 IN + 内存 Map」，无 JOIN。
 */
@Slf4j
@Service
public class TaskQueryServiceImpl implements TaskQueryService {

    /** 默认页码 */
    private static final int DEFAULT_PAGE_NO = 1;

    /** 默认每页行数 */
    private static final int DEFAULT_PAGE_SIZE = 20;

    /** 单页上限，与接口契约一致 */
    private static final int MAX_PAGE_SIZE = 100;

    /** 参与人取数的任务 ID 批大小：20×50=1000 行，卡在单语句返回上限内 */
    private static final int TASK_ID_BATCH_SIZE = 20;

    /** 区间切片按主键游标分批的批大小；500 行在「单语句返回上限」内，翻页次数少 */
    private static final int RANGE_BATCH_SIZE = 500;

    /** 追加 LIMIT 子句的前缀，避免每处手写字符串 */
    private static final String LIMIT_PREFIX = "LIMIT ";

    /** 单语句返回行数参考上限 */
    private static final int ROW_LIMIT = 1000;

    /** 排序白名单，禁止前端直传列名 */
    private static final Set<String> SORT_FIELDS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("updatedAt", "taskName", "planStartDate", "status", "priority",
                    "workload", "prodDate")));

    /** 默认排序字段 */
    private static final String DEFAULT_SORT_FIELD = "updatedAt";

    /** 升序标识 */
    private static final String ORDER_ASC = "asc";

    /** 降序标识 */
    private static final String ORDER_DESC = "desc";

    /** 我的任务范围标识 */
    private static final String SCOPE_MINE = "mine";

    /** 任务名 IN 查询的批大小，与 00 §4.6 的单语句上限对齐 */
    /** 业务时区：与 M-03 核算、日历判日同源，避免跨时区跑出「今天算哪天」的分歧 */
    private static final ZoneId BIZ_ZONE = ZoneId.of("Asia/Shanghai");

    /** 临近天数请求下限：0 表示只看今天到期 */
    private static final int MIN_NEAR_DAYS = 0;

    /** 临近天数上限，与 M-04 配置校验区间一致 */
    private static final int MAX_NEAR_DAYS = 30;

    /** 年份下限，仅用于挡住明显不合理的入参 */
    private static final int MIN_YEAR = 1970;

    /** 年份上限 */
    private static final int MAX_YEAR = 2999;

    /** 一年 12 个月，交付统计固定返回这么多桶 */
    private static final int MONTHS_OF_YEAR = 12;

    /** 工作量展示精度：任务工作量本身是 0.5 步进，1 位小数即精确值 */
    private static final int WORKLOAD_SCALE = 1;

    /** 功能点数展示精度 */
    private static final int FUNCTION_POINT_SCALE = 2;

    private final TaskMapper taskMapper;

    private final TaskMemberMapper taskMemberMapper;

    private final TaskItemMapper taskItemMapper;

    private final PersonQueryService personQueryService;

    /** 里程碑临近天数的缺省值来源（M-04），本模块不直读 team_setting */
    private final ConfigQueryService configQueryService;

    public TaskQueryServiceImpl(TaskMapper taskMapper, TaskMemberMapper taskMemberMapper,
                                TaskItemMapper taskItemMapper,
                                PersonQueryService personQueryService,
                                ConfigQueryService configQueryService) {
        this.taskMapper = taskMapper;
        this.taskMemberMapper = taskMemberMapper;
        this.taskItemMapper = taskItemMapper;
        this.personQueryService = personQueryService;
        this.configQueryService = configQueryService;
    }

    @Override
    public PageResult<TaskVO> list(TaskListQueryDTO query) {
        int pageNo = query.getPageNo() == null ? DEFAULT_PAGE_NO : query.getPageNo();
        int pageSize = query.getPageSize() == null ? DEFAULT_PAGE_SIZE : query.getPageSize();
        if (pageNo < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new BizException(ErrorCode.PARAM_INVALID, "分页参数不合法");
        }
        String sortBy = StrUtil.blankToDefault(query.getSortBy(), DEFAULT_SORT_FIELD);
        if (!SORT_FIELDS.contains(sortBy)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "排序字段不合法");
        }
        String sortOrder = StrUtil.blankToDefault(query.getSortOrder(), ORDER_DESC);
        if (!ORDER_ASC.equalsIgnoreCase(sortOrder) && !ORDER_DESC.equalsIgnoreCase(sortOrder)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "排序方向不合法");
        }
        boolean asc = ORDER_ASC.equalsIgnoreCase(sortOrder);
        // 第二排序（可选）：与主排序一起生效，用于「工作量 + 投产时间」这类多列排序
        String secondSortBy = StrUtil.trim(query.getSecondSortBy());
        boolean hasSecondSort = StrUtil.isNotBlank(secondSortBy);
        boolean secondAsc = false;
        if (hasSecondSort) {
            if (!SORT_FIELDS.contains(secondSortBy)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "第二排序字段不合法");
            }
            if (secondSortBy.equals(sortBy)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "第二排序字段不能与主排序相同");
            }
            String secondSortOrder = StrUtil.blankToDefault(StrUtil.trim(query.getSecondSortOrder()), ORDER_ASC);
            if (!ORDER_ASC.equalsIgnoreCase(secondSortOrder) && !ORDER_DESC.equalsIgnoreCase(secondSortOrder)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "第二排序方向不合法");
            }
            secondAsc = ORDER_ASC.equalsIgnoreCase(secondSortOrder);
        }

        LambdaQueryWrapper<TaskEntity> wrapper = Wrappers.lambdaQuery();

        // 1) 范围收窄：mine 与参与人筛选都要先取 task_id 集合，同时传时取交集
        Set<String> scopedTaskIds = resolveScopeTaskIds(query);
        if (scopedTaskIds != null) {
            if (scopedTaskIds.isEmpty()) {
                return emptyPage(pageNo, pageSize);
            }
            wrapper.in(TaskEntity::getId, scopedTaskIds);
        }

        // 1.1) 负责人筛选：直接走 team_task.owner_person_id；无负责人的任务（导入任务）不会命中
        String ownerPersonId = StrUtil.trim(query.getOwnerPersonId());
        if (StrUtil.isNotBlank(ownerPersonId)) {
            wrapper.eq(TaskEntity::getOwnerPersonId, ownerPersonId);
        }

        // 1.2) 版本情况筛选：仅两个合法选项，非法值按入参错误处理
        String versionDesc = StrUtil.trim(query.getVersionDesc());
        if (StrUtil.isNotBlank(versionDesc)) {
            if (!VersionDescEnum.isValid(versionDesc)) {
                throw new BizException(ErrorCode.PARAM_INVALID,
                        "版本情况只能为：" + VersionDescEnum.allowedText());
            }
            wrapper.eq(TaskEntity::getVersionDesc, versionDesc);
        }

        // 2) 状态集合
        if (CollUtil.isNotEmpty(query.getStatus())) {
            List<Integer> statusCodes = query.getStatus().stream()
                    .map(TaskStatusEnum::fromValue)
                    .map(TaskStatusEnum::getCode)
                    .collect(Collectors.toList());
            wrapper.in(TaskEntity::getStatus, statusCodes);
        }

        // 3) 关键字后模糊：任务名或任务编号命中任一即可
        //    外层必须用 and(...) 把两个 like 包起来。若直接写 like(name).or().like(taskNo)，
        //    拼出来的条件是「(status in ... AND name like ...) OR task_no like ...」，
        //    按编号搜索会绕过状态与范围筛选，返回用户以为已被过滤掉的任务。
        String keyword = StrUtil.trim(query.getKeyword());
        if (StrUtil.isNotBlank(keyword)) {
            wrapper.and(nested -> nested.like(TaskEntity::getTaskName, keyword)
                    .or().like(TaskEntity::getTaskNo, keyword));
        }

        // 4) 里程碑月份：三类日期任一命中。用三次单列区间查询而非 OR，避免索引失效
        String milestoneMonth = StrUtil.trim(query.getMilestoneMonth());
        if (StrUtil.isNotBlank(milestoneMonth)) {
            Set<String> monthTaskIds = resolveMilestoneMonthTaskIds(milestoneMonth);
            if (monthTaskIds.isEmpty()) {
                return emptyPage(pageNo, pageSize);
            }
            wrapper.in(TaskEntity::getId, monthTaskIds);
        }

        // 排序用 ORDER BY 字符串一次性拼好：工作量列按「功能 + 非功能 + 管控」表达式排序，
        // 不能再用 lambda orderBy（只能传单列），且必须与列表展示的 devWorkload 同口径
        List<String> orderParts = new ArrayList<>();
        appendSort(orderParts, sortBy, asc);
        if (hasSecondSort) {
            appendSort(orderParts, secondSortBy, secondAsc);
        }
        // 主键兜底排序，保证翻页稳定
        orderParts.add("id ASC");
        wrapper.last("ORDER BY " + String.join(", ", orderParts));

        Page<TaskEntity> page = new Page<>(pageNo, pageSize);
        IPage<TaskEntity> pageResult = taskMapper.selectPage(page, wrapper);
        List<TaskVO> list = assemble(pageResult.getRecords());
        return new PageResult<>(list, pageResult.getTotal(), pageNo, pageSize);
    }

    @Override
    public TaskVO detail(String taskId) {
        TaskEntity entity = taskMapper.selectById(taskId);
        if (entity == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在，请刷新");
        }
        List<TaskMemberEntity> rows = taskMemberMapper.selectList(Wrappers.<TaskMemberEntity>lambdaQuery()
                .eq(TaskMemberEntity::getTaskId, taskId));
        Map<String, PersonBriefVO> personMap = personQueryService.mapByIds(
                rows.stream().map(TaskMemberEntity::getPersonId).collect(Collectors.toList()));
        TaskVO vo = TaskConverter.toVO(entity);
        TaskConverter.fillMembers(vo, rows, personMap);
        List<TaskItemVO> items = loadItems(taskId);
        vo.setItems(items);
        fillItemSummary(vo, items);
        return vo;
    }

    @Override
    public List<TaskSliceVO> listByProdDateRange(LocalDate start, LocalDate end, Collection<Integer> includeStatus) {
        if (start == null || end == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "区间开始与结束日期都不能为空");
        }
        if (CollUtil.isEmpty(includeStatus)) {
            return new ArrayList<>();
        }
        List<TaskSliceVO> result = new ArrayList<>();
        String lastId = null;
        while (true) {
            LambdaQueryWrapper<TaskEntity> wrapper = Wrappers.<TaskEntity>lambdaQuery()
                    .select(TaskEntity::getId, TaskEntity::getTaskNo, TaskEntity::getTaskName,
                            TaskEntity::getWorkload,
                            // 产能按开发工作量（功能 + 非功能 + 管控）核算，三列必须一并查出
                            TaskEntity::getFuncWorkload, TaskEntity::getNonFuncWorkload,
                            TaskEntity::getControlWorkload,
                            TaskEntity::getPlanStartDate, TaskEntity::getPlanEndDate,
                            TaskEntity::getProdDate,
                            TaskEntity::getStatus)
                    // 归属口径：任务工作量整笔计入投产日期所在区间，按投产日期取数（不再按计划区间重叠）
                    .ge(TaskEntity::getProdDate, start)
                    .le(TaskEntity::getProdDate, end)
                    .in(TaskEntity::getStatus, includeStatus)
                    .orderByAsc(TaskEntity::getId)
                    .last(LIMIT_PREFIX + RANGE_BATCH_SIZE);
            if (lastId != null) {
                // 主键游标翻页：不用 offset，避免深翻页退化；也不截断（截断会静默少算工作量）
                wrapper.gt(TaskEntity::getId, lastId);
            }
            List<TaskEntity> rows = taskMapper.selectList(wrapper);
            for (TaskEntity row : rows) {
                result.add(TaskConverter.toSlice(row));
            }
            if (rows.size() < RANGE_BATCH_SIZE) {
                break;
            }
            lastId = rows.get(rows.size() - 1).getId();
        }
        if (result.size() > ROW_LIMIT) {
            log.warn("区间任务取数超过 {} 行，当前 {} 行，产能核算耗时需评估", ROW_LIMIT, result.size());
        }
        return result;
    }

    @Override
    public Map<String, List<TaskMemberBriefVO>> mapMembersByTaskIds(Collection<String> taskIds) {
        if (CollUtil.isEmpty(taskIds)) {
            return Collections.emptyMap();
        }
        Set<String> distinctIds = new LinkedHashSet<>();
        for (String taskId : taskIds) {
            if (StrUtil.isNotBlank(taskId)) {
                distinctIds.add(taskId);
            }
        }
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, List<TaskMemberBriefVO>> result = new HashMap<>(distinctIds.size());
        List<String> batch = new ArrayList<>(TASK_ID_BATCH_SIZE);
        for (String taskId : distinctIds) {
            batch.add(taskId);
            if (batch.size() >= TASK_ID_BATCH_SIZE) {
                loadMemberBriefBatch(batch, result);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            loadMemberBriefBatch(batch, result);
        }
        return result;
    }

    @Override
    public Map<String, List<TaskItemVO>> mapItemsByTaskIds(Collection<String> taskIds) {
        if (CollUtil.isEmpty(taskIds)) {
            return Collections.emptyMap();
        }
        Set<String> distinctIds = new LinkedHashSet<>();
        for (String taskId : taskIds) {
            if (StrUtil.isNotBlank(taskId)) {
                distinctIds.add(taskId);
            }
        }
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, List<TaskItemVO>> result = new HashMap<>(distinctIds.size());
        List<String> batch = new ArrayList<>(TASK_ID_BATCH_SIZE);
        for (String taskId : distinctIds) {
            batch.add(taskId);
            if (batch.size() >= TASK_ID_BATCH_SIZE) {
                loadItemsBatch(batch, result);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            loadItemsBatch(batch, result);
        }
        return result;
    }

    @Override
    public List<TaskVO> listByTaskNos(Collection<String> taskNos) {
        if (CollUtil.isEmpty(taskNos)) {
            return new ArrayList<>();
        }
        Set<String> distinctNos = new LinkedHashSet<>();
        for (String taskNo : taskNos) {
            if (StrUtil.isNotBlank(taskNo)) {
                distinctNos.add(taskNo);
            }
        }
        if (distinctNos.isEmpty()) {
            return new ArrayList<>();
        }
        List<TaskEntity> entities = new ArrayList<>();
        List<String> batch = new ArrayList<>(TASK_ID_BATCH_SIZE);
        for (String taskNo : distinctNos) {
            batch.add(taskNo);
            if (batch.size() >= TASK_ID_BATCH_SIZE) {
                entities.addAll(taskMapper.selectList(Wrappers.<TaskEntity>lambdaQuery()
                        .in(TaskEntity::getTaskNo, new ArrayList<>(batch))
                        .orderByAsc(TaskEntity::getId)));
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            entities.addAll(taskMapper.selectList(Wrappers.<TaskEntity>lambdaQuery()
                    .in(TaskEntity::getTaskNo, new ArrayList<>(batch))
                    .orderByAsc(TaskEntity::getId)));
        }
        if (entities.isEmpty()) {
            return new ArrayList<>();
        }
        List<String> ids = entities.stream().map(TaskEntity::getId).collect(Collectors.toList());
        Map<String, List<TaskItemVO>> itemsByTask = mapItemsByTaskIds(ids);
        List<TaskVO> result = new ArrayList<>(entities.size());
        for (TaskEntity entity : entities) {
            TaskVO vo = TaskConverter.toVO(entity);
            List<TaskItemVO> items = itemsByTask.getOrDefault(entity.getId(), new ArrayList<>());
            vo.setItems(items);
            fillItemSummary(vo, items);
            result.add(vo);
        }
        return result;
    }

    /**
     * 查询单个任务的需求项清单，按 sort_no、id 升序。
     *
     * @param taskId 任务 ID
     * @return 需求项视图列表（无需求项返回空列表）
     */
    private List<TaskItemVO> loadItems(String taskId) {
        List<TaskItemEntity> rows = taskItemMapper.selectList(Wrappers.<TaskItemEntity>lambdaQuery()
                .eq(TaskItemEntity::getTaskId, taskId)
                .orderByAsc(TaskItemEntity::getSortNo)
                .orderByAsc(TaskItemEntity::getId));
        List<TaskItemVO> items = new ArrayList<>(rows.size());
        for (TaskItemEntity row : rows) {
            items.add(TaskConverter.toItemVO(row));
        }
        return items;
    }

    /**
     * 批量取需求项并按任务分组。
     *
     * @param batch  任务 ID 批次（≤20）
     * @param target 目标 map
     */
    private void loadItemsBatch(List<String> batch, Map<String, List<TaskItemVO>> target) {
        List<TaskItemEntity> rows = taskItemMapper.selectList(Wrappers.<TaskItemEntity>lambdaQuery()
                .in(TaskItemEntity::getTaskId, new ArrayList<>(batch))
                .orderByAsc(TaskItemEntity::getSortNo)
                .orderByAsc(TaskItemEntity::getId));
        for (TaskItemEntity row : rows) {
            target.computeIfAbsent(row.getTaskId(), key -> new ArrayList<>())
                    .add(TaskConverter.toItemVO(row));
        }
    }

    /**
     * 把需求项级字段（厂商/分行/功能点/测试工作量）汇总到任务视图，供详情页展示。
     * 全部需求项该字段均为 null 时保持 null（「未填写」不按 0 展示）。
     *
     * @param vo    任务视图
     * @param items 需求项列表
     */
    private void fillItemSummary(TaskVO vo, List<TaskItemVO> items) {
        vo.setVendorFuncWorkload(sumItems(items, TaskItemVO::getVendorFuncWorkload, WORKLOAD_SCALE));
        vo.setVendorNonFuncWorkload(sumItems(items, TaskItemVO::getVendorNonFuncWorkload, WORKLOAD_SCALE));
        vo.setBranchFuncWorkload(sumItems(items, TaskItemVO::getBranchFuncWorkload, WORKLOAD_SCALE));
        vo.setBranchNonFuncWorkload(sumItems(items, TaskItemVO::getBranchNonFuncWorkload, WORKLOAD_SCALE));
        vo.setFuncTestWorkload(sumItems(items, TaskItemVO::getFuncTestWorkload, WORKLOAD_SCALE));
        vo.setNonFuncTestWorkload(sumItems(items, TaskItemVO::getNonFuncTestWorkload, WORKLOAD_SCALE));
        vo.setPerfTestWorkload(sumItems(items, TaskItemVO::getPerfTestWorkload, WORKLOAD_SCALE));
        vo.setFunctionPoint(sumItems(items, TaskItemVO::getFunctionPoint, FUNCTION_POINT_SCALE));
    }

    /**
     * 汇总需求项某个数值字段：全部为 null 返回 null，否则求和并按指定精度输出。
     *
     * @param items 需求项列表
     * @param getter 字段读取函数
     * @param scale 小数位
     * @return 汇总值或 null
     */
    private BigDecimal sumItems(List<TaskItemVO> items, SFunction<TaskItemVO, BigDecimal> getter, int scale) {
        if (CollUtil.isEmpty(items)) {
            return null;
        }
        BigDecimal sum = null;
        for (TaskItemVO item : items) {
            BigDecimal value = getter.apply(item);
            if (value != null) {
                sum = sum == null ? value : sum.add(value);
            }
        }
        return sum == null ? null : sum.setScale(scale, RoundingMode.HALF_UP);
    }

    @Override
    public MilestoneUpcomingVO upcomingMilestones(Integer days) {
        int window = resolveNearDays(days);
        LocalDate today = LocalDate.now(BIZ_ZONE);
        LocalDate end = today.plusDays(window);
        List<Integer> excluded = excludedStatusCodes();

        // 三次单列区间查询，按 taskId 去重：同一任务的多个节点可能同时命中，去重后只出一条
        Map<String, TaskEntity> hitTasks = new LinkedHashMap<>();
        collectByDateColumn(TaskEntity::getFtDate, today, end, excluded, hitTasks);
        collectByDateColumn(TaskEntity::getReleaseDate, today, end, excluded, hitTasks);
        collectByDateColumn(TaskEntity::getProdDate, today, end, excluded, hitTasks);

        List<MilestoneItemVO> items = new ArrayList<>(hitTasks.size());
        for (TaskEntity task : hitTasks.values()) {
            MilestoneHit hit = nearestHit(task, today, end);
            if (hit == null) {
                // 能进 map 说明至少一列落在窗口内，走到这里只能是数据异常；跳过的代价远小于整页 500
                continue;
            }
            items.add(new MilestoneItemVO(task.getId(), task.getTaskNo(), task.getTaskName(),
                    hit.type.getCode(), hit.type.getDesc(), hit.date,
                    (int) ChronoUnit.DAYS.between(today, hit.date),
                    task.getStatus(), TaskStatusEnum.descOf(task.getStatus()),
                    TaskStatusResolver.hintOf(today, task.getPlanStartDate(), task.getFtDate(),
                            task.getReleaseDate(), task.getProdDate(), task.getStatus())));
        }
        items.sort(Comparator.comparing(MilestoneItemVO::getDaysLeft)
                .thenComparing(MilestoneItemVO::getMilestoneType)
                .thenComparing(MilestoneItemVO::getTaskId));
        return new MilestoneUpcomingVO(window, items);
    }

    @Override
    public DeliveryStatsVO deliveryStats(Integer year) {
        int targetYear = resolveYear(year);
        LocalDate start = LocalDate.of(targetYear, 1, 1);
        LocalDate end = LocalDate.of(targetYear, 12, 31);
        List<Integer> excluded = excludedStatusCodes();

        Map<String, TaskEntity> tasks = new LinkedHashMap<>();
        collectByDateColumn(TaskEntity::getFtDate, start, end, excluded, tasks);
        collectByDateColumn(TaskEntity::getReleaseDate, start, end, excluded, tasks);
        collectByDateColumn(TaskEntity::getProdDate, start, end, excluded, tasks);

        BucketAccumulator[] buckets = new BucketAccumulator[MONTHS_OF_YEAR];
        for (int i = 0; i < MONTHS_OF_YEAR; i++) {
            buckets[i] = new BucketAccumulator();
        }
        for (TaskEntity task : tasks.values()) {
            // 三类日期分别入桶：一个任务的「测试版 2 月、正式版 5 月、投产 11 月」是三件事
            putIntoBucket(buckets, task.getFtDate(), targetYear, MilestoneTypeEnum.FT, task.getWorkload());
            putIntoBucket(buckets, task.getReleaseDate(), targetYear, MilestoneTypeEnum.RELEASE, task.getWorkload());
            putIntoBucket(buckets, task.getProdDate(), targetYear, MilestoneTypeEnum.PROD, task.getWorkload());
        }

        int totalFt = 0;
        int totalRelease = 0;
        int totalProd = 0;
        List<DeliveryBucketVO> list = new ArrayList<>(MONTHS_OF_YEAR);
        for (int i = 0; i < MONTHS_OF_YEAR; i++) {
            list.add(buckets[i].toVO(monthText(targetYear, i + 1)));
            totalFt += buckets[i].ftCount;
            totalRelease += buckets[i].releaseCount;
            totalProd += buckets[i].prodCount;
        }
        return new DeliveryStatsVO(targetYear, totalFt, totalRelease, totalProd, list);
    }

    /**
     * 解析临近天数：入参优先，缺省取 M-04 配置。
     *
     * @param days 请求值，可为 null
     * @return 实际生效的天数
     */
    private int resolveNearDays(Integer days) {
        if (days == null) {
            int configured = configQueryService.current().getNearDays();
            if (configured < MIN_NEAR_DAYS || configured > MAX_NEAR_DAYS) {
                // 配置写入时已校验 1~30，这里只兜直接改库的情况：宁可截到上限，也不让窗口无界放大
                log.warn("配置的里程碑临近天数 {} 越界，按上限 {} 处理", configured, MAX_NEAR_DAYS);
                return MAX_NEAR_DAYS;
            }
            return configured;
        }
        if (days < MIN_NEAR_DAYS || days > MAX_NEAR_DAYS) {
            throw new BizException(ErrorCode.PARAM_INVALID, "临近天数应在 0~30 之间");
        }
        return days;
    }

    /**
     * 解析统计年份：缺省取业务时区当前年。
     *
     * @param year 请求值，可为 null
     * @return 实际统计年份
     */
    private int resolveYear(Integer year) {
        int target = year == null ? LocalDate.now(BIZ_ZONE).getYear() : year;
        if (target < MIN_YEAR || target > MAX_YEAR) {
            throw new BizException(ErrorCode.PARAM_INVALID, "年份不合法");
        }
        return target;
    }

    /**
     * 终态状态码：已关闭 / 已取消。两视图都排除它们（R-T14 / R-T15）。
     *
     * <p>从枚举的 {@code terminal} 标记派生而不是手写 {@code [60, 80]}：将来新增终态时，
     * 忘改这里的后果是「取消掉的任务还在提醒页上催」，而这种遗漏测不出来。</p>
     *
     * @return 终态码列表
     */
    private List<Integer> excludedStatusCodes() {
        return Arrays.stream(TaskStatusEnum.values())
                .filter(TaskStatusEnum::isTerminal)
                .map(TaskStatusEnum::getCode)
                .collect(Collectors.toList());
    }

    /**
     * 按单个日期列取任务，主键游标分批，结果按 id 去重写入目标 map。
     *
     * <p>不用 SQL {@code OR} 把三列并成一次查询：三列各自有索引，{@code OR} 会让优化器退化成全表扫；
     * 也不用 {@code LIMIT 1000} 截断：交付统计要把工作量加总，少取就是静默算小。</p>
     *
     * @param column       日期列
     * @param start        起始日期（含）
     * @param end          结束日期（含）
     * @param excluded     要排除的状态码
     * @param target       目标 map，key=任务 ID
     */
    private void collectByDateColumn(SFunction<TaskEntity, LocalDate> column, LocalDate start, LocalDate end,
                                     List<Integer> excluded, Map<String, TaskEntity> target) {
        String lastId = null;
        while (true) {
            LambdaQueryWrapper<TaskEntity> wrapper = Wrappers.<TaskEntity>lambdaQuery()
                    .select(TaskEntity::getId, TaskEntity::getTaskNo, TaskEntity::getTaskName,
                            TaskEntity::getWorkload, TaskEntity::getFtDate, TaskEntity::getReleaseDate,
                            TaskEntity::getProdDate, TaskEntity::getStatus)
                    .between(column, start, end)
                    .notIn(TaskEntity::getStatus, excluded)
                    .orderByAsc(TaskEntity::getId)
                    .last(LIMIT_PREFIX + RANGE_BATCH_SIZE);
            if (lastId != null) {
                wrapper.gt(TaskEntity::getId, lastId);
            }
            List<TaskEntity> rows = taskMapper.selectList(wrapper);
            for (TaskEntity row : rows) {
                // 同一任务被多列命中时，任一行都带全三个日期，保留先到的那行即可
                target.putIfAbsent(row.getId(), row);
            }
            if (rows.size() < RANGE_BATCH_SIZE) {
                break;
            }
            lastId = rows.get(rows.size() - 1).getId();
        }
    }

    /**
     * 取窗口内最靠前的里程碑节点。
     *
     * @param task  任务
     * @param today 今天
     * @param end   窗口结束（含）
     * @return 最近节点；三个日期都不在窗口内时返回 null
     */
    private MilestoneHit nearestHit(TaskEntity task, LocalDate today, LocalDate end) {
        MilestoneHit best = null;
        best = earlierOf(best, hit(MilestoneTypeEnum.FT, task.getFtDate(), today, end));
        best = earlierOf(best, hit(MilestoneTypeEnum.RELEASE, task.getReleaseDate(), today, end));
        best = earlierOf(best, hit(MilestoneTypeEnum.PROD, task.getProdDate(), today, end));
        return best;
    }

    /**
     * 构造候选节点，日期为空或不在窗口内则返回 null。
     *
     * @param type  里程碑类型
     * @param date  该类型日期，可为 null
     * @param today 今天
     * @param end   窗口结束（含）
     * @return 候选节点或 null
     */
    private MilestoneHit hit(MilestoneTypeEnum type, LocalDate date, LocalDate today, LocalDate end) {
        if (date == null || date.isBefore(today) || date.isAfter(end)) {
            return null;
        }
        return new MilestoneHit(type, date);
    }

    /**
     * 取更早的节点。
     *
     * <p>用「严格早于才替换」而不是「不晚于」：同一天时保留先遍历到的，
     * 也就是 {@code 功能测试版 → 正式版 → 投产} 的顺序，与 R-T14 的优先级一致。</p>
     *
     * @param current   当前最优，可为 null
     * @param candidate 候选，可为 null
     * @return 更早的那个
     */
    private MilestoneHit earlierOf(MilestoneHit current, MilestoneHit candidate) {
        if (candidate == null) {
            return current;
        }
        if (current == null || candidate.date.isBefore(current.date)) {
            return candidate;
        }
        return current;
    }

    /**
     * 把一条里程碑日期计入对应月份桶；日期为空或不在统计年份内则忽略。
     *
     * @param buckets 12 个桶
     * @param date    里程碑日期，可为 null
     * @param year    统计年份
     * @param type    里程碑类型
     * @param workload 任务工作量，可为 null
     */
    private void putIntoBucket(BucketAccumulator[] buckets, LocalDate date, int year,
                               MilestoneTypeEnum type, BigDecimal workload) {
        if (date == null || date.getYear() != year) {
            return;
        }
        buckets[date.getMonthValue() - 1].add(type, workload);
    }

    /**
     * 月份文本。
     *
     * @param year  年份
     * @param month 月份 1~12
     * @return yyyy-MM
     */
    private String monthText(int year, int month) {
        return String.format("%04d-%02d", year, month);
    }

    /**
     * 单个里程碑节点。
     */
    private static final class MilestoneHit {

        private final MilestoneTypeEnum type;

        private final LocalDate date;

        private MilestoneHit(MilestoneTypeEnum type, LocalDate date) {
            this.type = type;
            this.date = date;
        }
    }

    /**
     * 一个月桶的累加器：把「三组数量 + 三组工作量」的加法收在一处。
     *
     * <p>直接在 {@code DeliveryBucketVO} 上累加也行，但那样 VO 就得带 setter 的可变状态；
     * 累加器只活在一次请求内，VO 出来就是终值。</p>
     */
    private static final class BucketAccumulator {

        private int ftCount;

        private BigDecimal ftWorkload = BigDecimal.ZERO;

        private int releaseCount;

        private BigDecimal releaseWorkload = BigDecimal.ZERO;

        private int prodCount;

        private BigDecimal prodWorkload = BigDecimal.ZERO;

        /**
         * 计一条里程碑。
         *
         * @param type     里程碑类型
         * @param workload 任务工作量，可为 null
         */
        private void add(MilestoneTypeEnum type, BigDecimal workload) {
            BigDecimal amount = workload == null ? BigDecimal.ZERO : workload;
            switch (type) {
                case FT:
                    ftCount++;
                    ftWorkload = ftWorkload.add(amount);
                    break;
                case RELEASE:
                    releaseCount++;
                    releaseWorkload = releaseWorkload.add(amount);
                    break;
                default:
                    prodCount++;
                    prodWorkload = prodWorkload.add(amount);
                    break;
            }
        }

        /**
         * 转成出参 VO，工作量统一 1 位小数（含 0 → 0.0，避免前端显示成「0」与「0.0」两种样式）。
         *
         * @param month yyyy-MM
         * @return 月桶
         */
        private DeliveryBucketVO toVO(String month) {
            return new DeliveryBucketVO(month,
                    ftCount, ftWorkload.setScale(WORKLOAD_SCALE, RoundingMode.HALF_UP),
                    releaseCount, releaseWorkload.setScale(WORKLOAD_SCALE, RoundingMode.HALF_UP),
                    prodCount, prodWorkload.setScale(WORKLOAD_SCALE, RoundingMode.HALF_UP));
        }
    }

    /**
     * 批量取参与人精简信息并写入目标 map。
     *
     * @param batch  任务 ID 批次（≤20）
     * @param target 目标 map
     */
    private void loadMemberBriefBatch(List<String> batch, Map<String, List<TaskMemberBriefVO>> target) {        // 传副本：复用同一 List 分批时避免底层持有可变引用
        List<TaskMemberEntity> rows = taskMemberMapper.selectList(Wrappers.<TaskMemberEntity>lambdaQuery()
                .select(TaskMemberEntity::getTaskId, TaskMemberEntity::getPersonId, TaskMemberEntity::getIsOwner)
                .in(TaskMemberEntity::getTaskId, new ArrayList<>(batch)));
        for (TaskMemberEntity row : rows) {
            target.computeIfAbsent(row.getTaskId(), key -> new ArrayList<>())
                    .add(new TaskMemberBriefVO(row.getPersonId(), row.getIsOwner()));
        }
    }

    /**
     * 解析范围条件，返回 null 表示不限制。
     *
     * @param query 查询条件
     * @return 限定的任务 ID 集合；null 表示全团队
     */
    private Set<String> resolveScopeTaskIds(TaskListQueryDTO query) {
        boolean mine = SCOPE_MINE.equalsIgnoreCase(StrUtil.trim(query.getScope()));
        String personId = StrUtil.trim(query.getPersonId());
        if (!mine && StrUtil.isBlank(personId)) {
            return null;
        }
        Set<String> scoped = null;
        if (mine) {
            // mine 只认令牌里的成员身份；系统管理员与只读用户没有人员身份，按「无任务」处理
            AuthUser user = AuthContext.get();
            String targetPersonId = user == null ? null : user.getPersonId();
            if (StrUtil.isBlank(targetPersonId)) {
                return Collections.emptySet();
            }
            scoped = taskIdsByPerson(targetPersonId);
        }
        if (StrUtil.isBlank(personId)) {
            return scoped;
        }
        Set<String> byPerson = taskIdsByPerson(personId);
        if (scoped == null) {
            return byPerson;
        }
        // 我的任务 + 参与人筛选：取交集，而不是让其中一个条件失效
        scoped.retainAll(byPerson);
        return scoped;
    }

    /**
     * 按参与人取任务 ID，单次上限 1000 行。
     *
     * @param personId 人员 ID
     * @return 任务 ID 集合
     */
    private Set<String> taskIdsByPerson(String personId) {
        Page<TaskMemberEntity> page = new Page<>(1, ROW_LIMIT, false);
        List<TaskMemberEntity> rows = taskMemberMapper.selectPage(page,
                Wrappers.<TaskMemberEntity>lambdaQuery()
                        .select(TaskMemberEntity::getTaskId)
                        .eq(TaskMemberEntity::getPersonId, personId)).getRecords();
        if (rows.size() >= ROW_LIMIT) {
            log.warn("人员 {} 关联任务达到 {} 行上限，列表结果可能不完整", personId, ROW_LIMIT);
        }
        return rows.stream().map(TaskMemberEntity::getTaskId).collect(Collectors.toSet());
    }

    /**
     * 里程碑月份命中的任务 ID：三类日期任一落在该自然月即命中。
     *
     * @param month yyyy-MM
     * @return 任务 ID 集合
     */
    private Set<String> resolveMilestoneMonthTaskIds(String month) {
        YearMonth yearMonth;
        try {
            yearMonth = YearMonth.parse(month);
        } catch (DateTimeParseException ex) {
            throw new BizException(ErrorCode.PARAM_INVALID, "里程碑月份格式应为 yyyy-MM");
        }
        LocalDate start = yearMonth.atDay(1);
        LocalDate end = yearMonth.atEndOfMonth();

        Set<String> ids = new LinkedHashSet<>();
        ids.addAll(taskIdsBetween(TaskEntity::getFtDate, start, end));
        ids.addAll(taskIdsBetween(TaskEntity::getReleaseDate, start, end));
        ids.addAll(taskIdsBetween(TaskEntity::getProdDate, start, end));
        return ids;
    }

    /**
     * 单列日期区间取任务 ID。
     *
     * @param column 日期列
     * @param start  起始日期（含）
     * @param end    结束日期（含）
     * @return 任务 ID 集合
     */
    private Set<String> taskIdsBetween(SFunction<TaskEntity, LocalDate> column, LocalDate start, LocalDate end) {
        Page<TaskEntity> page = new Page<>(1, ROW_LIMIT, false);
        List<TaskEntity> rows = taskMapper.selectPage(page, Wrappers.<TaskEntity>lambdaQuery()
                .select(TaskEntity::getId)
                .between(column, start, end)).getRecords();
        return rows.stream().map(TaskEntity::getId).collect(Collectors.toSet());
    }

    /**
     * 批量装配参与人姓名：先按任务分批取关系行，再一次性取名。
     *
     * @param records 任务实体列表
     * @return 任务视图列表
     */
    private List<TaskVO> assemble(List<TaskEntity> records) {
        if (CollUtil.isEmpty(records)) {
            return new ArrayList<>();
        }
        List<String> taskIds = records.stream().map(TaskEntity::getId).collect(Collectors.toList());
        Map<String, List<TaskMemberEntity>> membersByTask = new HashMap<>(records.size());
        List<String> batch = new ArrayList<>(TASK_ID_BATCH_SIZE);
        for (String taskId : taskIds) {
            batch.add(taskId);
            if (batch.size() >= TASK_ID_BATCH_SIZE) {
                loadMemberBatch(batch, membersByTask);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            loadMemberBatch(batch, membersByTask);
        }

        Set<String> personIds = membersByTask.values().stream()
                .flatMap(List::stream)
                .map(TaskMemberEntity::getPersonId)
                .collect(Collectors.toSet());
        Map<String, PersonBriefVO> personMap = personQueryService.mapByIds(personIds);

        List<TaskVO> result = new ArrayList<>(records.size());
        for (TaskEntity entity : records) {
            TaskVO vo = TaskConverter.toVO(entity);
            TaskConverter.fillMembers(vo, membersByTask.getOrDefault(entity.getId(), Collections.emptyList()), personMap);
            result.add(vo);
        }
        return result;
    }

    private void loadMemberBatch(List<String> batch, Map<String, List<TaskMemberEntity>> target) {
        // 传副本：复用同一 List 分批时，避免底层持有可变引用导致后续 clear 影响已发出的查询
        List<TaskMemberEntity> rows = taskMemberMapper.selectList(Wrappers.<TaskMemberEntity>lambdaQuery()
                .in(TaskMemberEntity::getTaskId, new ArrayList<>(batch)));
        for (TaskMemberEntity row : rows) {
            target.computeIfAbsent(row.getTaskId(), key -> new ArrayList<>()).add(row);
        }
    }

    /**
     * 空页结果，不查库直接返回。
     *
     * @param pageNo   页码
     * @param pageSize 每页行数
     * @return 空分页
     */
    private PageResult<TaskVO> emptyPage(int pageNo, int pageSize) {
        return new PageResult<>(new ArrayList<>(), 0L, pageNo, pageSize);
    }

    /**
     * 按排序字段追加 ORDER BY，字段已在调用前完成白名单校验。
     *
     * <p>planStartDate 仍保留「开始日期 → 结束日期」的二级排序，保证「计划区间」顺序稳定；
     * prodDate 用于投产时间排序，可与 workload 组合成多列排序。</p>
     *
     * @param wrapper 查询条件
     * @param sortBy  排序字段
     * @param asc     是否升序
     */
    /**
     * 追加单列排序片段（已过白名单的字段 → 固定 SQL 片段，不接收前端原始列名）。
     *
     * <p>工作量排序使用开发工作量表达式 {@code 功能 + 非功能 + 管控}（null 按 0），
     * 与 {@code TaskVO.devWorkload} 展示口径一致；数据库端只做算术与 COALESCE，无业务函数运算。</p>
     *
     * @param parts  排序片段集合
     * @param sortBy 排序字段
     * @param asc    是否升序
     */
    private void appendSort(List<String> parts, String sortBy, boolean asc) {
        String dir = asc ? "ASC" : "DESC";
        switch (sortBy) {
            case "taskName":
                parts.add("task_name " + dir);
                break;
            case "planStartDate":
                // 计划区间排序：先按开始日期，同日再按结束日期，保证「区间」顺序稳定
                parts.add("plan_start_date " + dir);
                parts.add("plan_end_date " + dir);
                break;
            case "workload":
                parts.add("(COALESCE(func_workload, 0) + COALESCE(non_func_workload, 0)"
                        + " + COALESCE(control_workload, 0)) " + dir);
                break;
            case "status":
                parts.add("status " + dir);
                break;
            case "priority":
                parts.add("priority " + dir);
                break;
            case "prodDate":
                parts.add("prod_date " + dir);
                break;
            default:
                parts.add("updated_at " + dir);
                break;
        }
    }
}
