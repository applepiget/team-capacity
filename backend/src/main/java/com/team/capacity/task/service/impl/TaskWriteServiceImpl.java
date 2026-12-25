package com.team.capacity.task.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.common.api.BatchResultVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.task.domain.TaskMemberAssembler;
import com.team.capacity.task.domain.TaskStatusMachine;
import com.team.capacity.task.dto.TaskBatchUpdateDTO;
import com.team.capacity.task.dto.TaskCreateDTO;
import com.team.capacity.task.dto.TaskItemDTO;
import com.team.capacity.task.dto.TaskItemWorkloadDTO;
import com.team.capacity.task.dto.TaskMemberDTO;
import com.team.capacity.task.dto.TaskStatusChangeDTO;
import com.team.capacity.task.dto.TaskUpdateDTO;
import com.team.capacity.task.dto.TaskWorkloadUpdateDTO;
import com.team.capacity.task.entity.TaskEntity;
import com.team.capacity.task.entity.TaskItemEntity;
import com.team.capacity.task.entity.TaskMemberEntity;
import com.team.capacity.task.enums.TaskEventEnum;
import com.team.capacity.task.enums.TaskPriorityEnum;
import com.team.capacity.task.enums.TaskStatusEnum;
import com.team.capacity.task.enums.VersionDescEnum;
import com.team.capacity.task.mapper.TaskItemMapper;
import com.team.capacity.task.mapper.TaskMapper;
import com.team.capacity.task.mapper.TaskMemberMapper;
import com.team.capacity.task.service.TaskQueryService;
import com.team.capacity.task.service.TaskStatusRefresher;
import com.team.capacity.task.service.TaskWriteService;
import com.team.capacity.task.vo.TaskStatusVO;
import com.team.capacity.task.vo.TaskVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 任务写实现：任务、需求项与参与人同事务；任务状态 10~50 由日期自动判定，
 * 所有写入路径落库后统一调用 {@link TaskStatusRefresher} 刷新（60/70/80 人工状态不覆盖）。
 *
 * <p>一个任务（team_task）下可以有多个需求项（team_task_item）；任务级工作量
 * （总工作量、功能/非功能/管控）由需求项汇总计算，写入时同事务刷新，不接受直接录入。
 * 任务编号在未删除任务中唯一，导入按任务编号匹配已有任务并追加需求项。</p>
 */
@Slf4j
@Service
public class TaskWriteServiceImpl implements TaskWriteService {

    /** 工作量上限，与接口契约一致 */
    private static final BigDecimal MAX_WORKLOAD = new BigDecimal("9999.9");

    /** 工作量步进，0.5 人天 */
    private static final BigDecimal WORKLOAD_STEP = new BigDecimal("0.5");

    /** 任务编号长度上限，与 team_task.task_no 列宽一致 */
    private static final int TASK_NO_MAX_LENGTH = 24;

    /** 明细工作量字段上限：team_task 对应列为 DECIMAL(8,1) */
    private static final BigDecimal DETAIL_WORKLOAD_MAX = new BigDecimal("9999999.9");

    /** 功能点数字段上限：team_task.function_point 列 DECIMAL(10,2) */
    private static final BigDecimal FUNCTION_POINT_MAX = new BigDecimal("99999999.99");

    /** 明细工作量小数位上限（DECIMAL(8,1)） */
    private static final int DETAIL_WORKLOAD_SCALE = 1;

    /** 功能点数小数位上限（DECIMAL(10,2)） */
    private static final int FUNCTION_POINT_SCALE = 2;

    /** 批量操作单次 ID 数量上限 */
    private static final int BATCH_MAX_SIZE = 200;

    /** 需求项名称长度上限，与 team_task_item.item_name 列宽一致 */
    private static final int ITEM_NAME_MAX_LENGTH = 200;

    /** 汇总工作量精度 */
    private static final int SUMMARY_SCALE = 1;

    private final TaskMapper taskMapper;

    private final TaskMemberMapper taskMemberMapper;

    private final TaskItemMapper taskItemMapper;

    private final PersonQueryService personQueryService;

    private final TaskQueryService taskQueryService;

    private final TaskStatusRefresher taskStatusRefresher;

    public TaskWriteServiceImpl(TaskMapper taskMapper, TaskMemberMapper taskMemberMapper,
                                TaskItemMapper taskItemMapper,
                                PersonQueryService personQueryService, TaskQueryService taskQueryService,
                                TaskStatusRefresher taskStatusRefresher) {
        this.taskMapper = taskMapper;
        this.taskMemberMapper = taskMemberMapper;
        this.taskItemMapper = taskItemMapper;
        this.personQueryService = personQueryService;
        this.taskQueryService = taskQueryService;
        this.taskStatusRefresher = taskStatusRefresher;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskVO create(TaskCreateDTO dto) {
        String taskName = StrUtil.trim(dto.getTaskName());
        String taskNo = normalizeTaskNo(dto.getTaskNo());
        validateFields(dto);
        checkTaskNoAvailable(taskNo, null);

        List<TaskMemberDTO> members = TaskMemberAssembler.normalize(dto.getMembers());
        // 版本情况为「仅配合测试」时可不指定负责人与参与人；「有版本」必须至少有一名负责人
        boolean allowEmptyMembers = VersionDescEnum.isJointTest(StrUtil.trim(dto.getVersionDesc()));
        if (members.isEmpty()) {
            if (!allowEmptyMembers) {
                throw new BizException(ErrorCode.MEMBER_INVALID, "版本情况为「有版本」时必须指定负责人和参与人");
            }
        } else {
            Map<String, PersonBriefVO> personMap = personQueryService.mapByIds(
                    members.stream().map(TaskMemberDTO::getPersonId).collect(Collectors.toList()));
            // 新建时没有「已有参与关系」，所有参与人都必须是在岗
            TaskMemberAssembler.check(members, Collections.emptySet(), personMap);
        }

        String operator = AuthContext.currentUserId();
        LocalDateTime now = LocalDateTime.now();

        TaskEntity entity = buildEntity(dto, taskName, taskNo, members, now, operator);
        insertTask(entity);
        insertItems(entity.getId(), dto.getItems(), now, operator);
        // 落库后按当天日期刷新状态（含投产当天新建即投产完成），刷新单点见 TaskStatusRefresher
        taskStatusRefresher.refresh(Collections.singletonList(entity.getId()));
        insertMembers(entity.getId(), members, now, operator);
        return taskQueryService.detail(entity.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int createBatch(List<TaskCreateDTO> dtos) {
        if (CollUtil.isEmpty(dtos)) {
            return 0;
        }
        // 人员一次取全：逐行 mapByIds 会变成 500 次往返，而整批任务的人员集合本来就不大。
        // 导入模板不含参与人，允许整批都没有参与人，此时不查人员表。
        List<String> allPersonIds = new ArrayList<>();
        for (TaskCreateDTO dto : dtos) {
            for (TaskMemberDTO member : TaskMemberAssembler.normalize(dto.getMembers())) {
                allPersonIds.add(member.getPersonId());
            }
        }
        Map<String, PersonBriefVO> personMap = allPersonIds.isEmpty()
                ? Collections.emptyMap() : personQueryService.mapByIds(allPersonIds);

        String operator = AuthContext.currentUserId();
        LocalDateTime now = LocalDateTime.now();

        int created = 0;
        List<String> createdIds = new ArrayList<>(dtos.size());
        for (TaskCreateDTO dto : dtos) {
            String taskName = StrUtil.trim(dto.getTaskName());
            String taskNo = normalizeTaskNo(dto.getTaskNo());
            // 导入侧已校验过一遍，这里仍走同一条规则：createBatch 是公开方法，
            // 不能假定调用方一定校验过，否则「改个入口就绕过 0.5 步进」成为可能。
            // 任务编号与任务名称允许重复（大任务下多个需求项），不做批内去重。
            validateFields(dto);
            List<TaskMemberDTO> members = TaskMemberAssembler.normalize(dto.getMembers());
            if (!members.isEmpty()) {
                TaskMemberAssembler.check(members, Collections.emptySet(), personMap);
            }

            TaskEntity entity = buildEntity(dto, taskName, taskNo, members, now, operator);
            insertTask(entity);
            insertItems(entity.getId(), dto.getItems(), now, operator);
            createdIds.add(entity.getId());
            if (!members.isEmpty()) {
                insertMembers(entity.getId(), members, now, operator);
            }
            created++;
        }
        taskStatusRefresher.refresh(createdIds);
        return created;
    }

    /**
     * 由入参装配待插入实体。
     *
     * <p>{@code create} 与 {@code createBatch} 共用：两处各写一份字段拼装，
     * 迟早会出现「单个建的任务有描述、批量建的任务丢描述」这种只在一条路径上出现的差异。</p>
     *
     * @param dto      任务入参
     * @param taskName 已 trim 的任务名
     * @param taskNo   已规范化的任务编号
     * @param members  已规范化的参与人
     * @param now      当前时间
     * @param operator 操作人
     * @return 待插入实体
     */
    private TaskEntity buildEntity(TaskCreateDTO dto, String taskName, String taskNo, List<TaskMemberDTO> members,
                                   LocalDateTime now, String operator) {
        TaskEntity entity = new TaskEntity();
        entity.setId(IdGenerator.nextId());
        entity.setTaskNo(taskNo);
        entity.setTaskName(taskName);
        fillExtendedFields(entity, dto);
        entity.setDescription(StrUtil.trimToNull(dto.getDescription()));
        applySummary(entity, summarize(dto.getItems()));
        entity.setPlanStartDate(dto.getPlanStartDate());
        entity.setPlanEndDate(dto.getPlanEndDate());
        entity.setFtDate(dto.getFtDate());
        entity.setReleaseDate(dto.getReleaseDate());
        entity.setProdDate(dto.getProdDate());
        // 新建统一先落待开始，落库后由 TaskStatusRefresher 按日期刷新为实际状态
        entity.setStatus(TaskStatusEnum.PENDING.getCode());
        entity.setPrevStatus(null);
        entity.setPriority(TaskMemberAssembler.normalizePriority(dto.getPriority()));
        if (members.isEmpty()) {
            // 导入模板不含参与人：允许任务暂无负责人（迁移已放开 owner_person_id 可空）
            entity.setOwnerPersonId(null);
            entity.setMemberCount(0);
        } else {
            entity.setOwnerPersonId(TaskMemberAssembler.ownerPersonId(members));
            entity.setMemberCount(members.size());
        }
        entity.setVersion(1);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setCreatedBy(operator);
        entity.setUpdatedBy(operator);
        return entity;
    }

    /**
     * 填充 team_task 扩展字段（按《任务详情.xls》新增的 22 列）。
     *
     * @param entity 目标实体
     * @param dto    任务入参
     */
    private void fillExtendedFields(TaskEntity entity, TaskCreateDTO dto) {
        entity.setTaskCategory(StrUtil.trimToNull(dto.getTaskCategory()));
        entity.setTaskType(StrUtil.trimToNull(dto.getTaskType()));
        entity.setSoftwareCenterReqNo(StrUtil.trimToNull(dto.getSoftwareCenterReqNo()));
        entity.setLeadDeptName(StrUtil.trimToNull(dto.getLeadDeptName()));
        entity.setLeadProductName(StrUtil.trimToNull(dto.getLeadProductName()));
        entity.setPlannedBatch(StrUtil.trimToNull(dto.getPlannedBatch()));
        entity.setTaskSheetStatus(StrUtil.trimToNull(dto.getTaskSheetStatus()));
        entity.setProductEnName(StrUtil.trimToNull(dto.getProductEnName()));
        entity.setVersionDesc(StrUtil.trimToNull(dto.getVersionDesc()));
        entity.setImplDeptName(StrUtil.trimToNull(dto.getImplDeptName()));
        entity.setImplTeamName(StrUtil.trimToNull(dto.getImplTeamName()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskVO update(TaskUpdateDTO dto) {
        TaskEntity existing = taskMapper.selectById(dto.getTaskId());
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在，请刷新");
        }
        // 权限：系统管理员可编辑任意任务；成员仅可编辑自己负责的任务（负责人 = team_task.owner_person_id）
        checkEditable(existing);
        String taskName = StrUtil.trim(dto.getTaskName());
        String taskNo = normalizeTaskNo(dto.getTaskNo());
        if (!taskNo.equals(existing.getTaskNo())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "任务编号创建后不可修改");
        }
        validateFields(dto);
        List<TaskItemEntity> existingItems = loadItems(dto.getTaskId());
        checkItemsForUpdate(dto.getItems(), existingItems);

        List<TaskMemberEntity> existingRows = taskMemberMapper.selectList(Wrappers.<TaskMemberEntity>lambdaQuery()
                .eq(TaskMemberEntity::getTaskId, dto.getTaskId()));
        Set<String> existingPersonIds = existingRows.stream()
                .map(TaskMemberEntity::getPersonId)
                .collect(Collectors.toSet());

        List<TaskMemberDTO> members = TaskMemberAssembler.normalize(dto.getMembers());
        boolean allowEmptyMembers = VersionDescEnum.isJointTest(StrUtil.trim(dto.getVersionDesc()));
        if (members.isEmpty()) {
            if (!allowEmptyMembers) {
                throw new BizException(ErrorCode.MEMBER_INVALID, "版本情况为「有版本」时必须指定负责人和参与人");
            }
        } else {
            Map<String, PersonBriefVO> personMap = personQueryService.mapByIds(
                    members.stream().map(TaskMemberDTO::getPersonId).collect(Collectors.toList()));
            // 已有参与关系允许保留离场人员，新增的必须是在岗
            TaskMemberAssembler.check(members, existingPersonIds, personMap);
        }
        // 版本情况为「仅配合测试」时允许保持无参与人；负责人/参与人数在下方同步清空

        String operator = AuthContext.currentUserId();
        LocalDateTime now = LocalDateTime.now();

        // 只构造要改的字段：status / prevStatus / taskNo 留 null，既不覆盖也不参与并发判定；
        // 状态在字段更新后由 TaskStatusRefresher 按新日期统一刷新（60/70/80 自动跳过）
        TaskEntity update = new TaskEntity();
        update.setId(dto.getTaskId());
        update.setVersion(dto.getVersion());
        update.setTaskName(taskName);
        fillExtendedFields(update, dto);
        update.setDescription(StrUtil.trimToNull(dto.getDescription()));
        applySummary(update, summarize(dto.getItems()));
        update.setPlanStartDate(dto.getPlanStartDate());
        update.setPlanEndDate(dto.getPlanEndDate());
        update.setFtDate(dto.getFtDate());
        update.setReleaseDate(dto.getReleaseDate());
        update.setProdDate(dto.getProdDate());
        // 优先级已从表单下线：未传（null）时保持库中原值，避免每次编辑都被重置为「中」
        if (dto.getPriority() != null) {
            update.setPriority(TaskMemberAssembler.normalizePriority(dto.getPriority()));
        }
        if (!members.isEmpty()) {
            update.setOwnerPersonId(TaskMemberAssembler.ownerPersonId(members));
            update.setMemberCount(members.size());
        }
        update.setUpdatedAt(now);
        update.setUpdatedBy(operator);

        int affected = taskMapper.updateById(update);
        if (affected == 0) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        if (members.isEmpty() && StrUtil.isNotBlank(existing.getOwnerPersonId())) {
            // updateById 默认忽略 null 字段，清空负责人必须显式 set，否则库里会残留旧负责人
            taskMapper.update(null, Wrappers.<TaskEntity>lambdaUpdate()
                    .eq(TaskEntity::getId, dto.getTaskId())
                    .set(TaskEntity::getOwnerPersonId, null)
                    .set(TaskEntity::getMemberCount, 0));
        }

        applyMemberDiff(dto.getTaskId(), existingRows, members, now, operator);
        applyItemDiff(dto.getTaskId(), existingItems, dto.getItems(), now, operator);
        // 日期可能已变：按当天日期刷新状态后再返回详情
        taskStatusRefresher.refresh(Collections.singletonList(dto.getTaskId()));
        return taskQueryService.detail(dto.getTaskId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String taskId) {
        if (StrUtil.isBlank(taskId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "任务ID不能为空");
        }
        // selectById 受 @TableLogic 影响，已删的查不到，天然实现幂等
        TaskEntity existing = taskMapper.selectById(taskId);
        if (existing == null) {
            return;
        }
        deleteOne(existing, LocalDateTime.now(), AuthContext.currentUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BatchResultVO batchDelete(List<String> taskIds) {
        List<String> ids = normalizeIds(taskIds, "任务ID不能为空");
        List<TaskEntity> existing = taskMapper.selectList(Wrappers.<TaskEntity>lambdaQuery()
                .select(TaskEntity::getId, TaskEntity::getTaskName)
                .in(TaskEntity::getId, ids));
        Map<String, TaskEntity> existingById = existing.stream()
                .collect(Collectors.toMap(TaskEntity::getId, item -> item));
        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        BatchResultVO result = new BatchResultVO();
        for (String id : ids) {
            TaskEntity task = existingById.get(id);
            if (task != null) {
                deleteOne(task, now, operator);
            }
            // 任务不存在也按幂等成功计入，与单条 delete 语义一致
            result.addSuccess();
        }
        log.info("批量删除任务：请求 {} 条，成功 {} 条，operator={}", ids.size(), result.getSuccessCount(), operator);
        return result;
    }

    /**
     * 删除单条任务：关系行物理删除、任务主体逻辑删除。
     *
     * <p>任务名称已无唯一约束，逻辑删除时不再改名释放（保留原名称便于追溯）。</p>
     *
     * @param existing 已存在的任务
     * @param now      当前时间
     * @param operator 操作人
     */
    private void deleteOne(TaskEntity existing, LocalDateTime now, String operator) {
        String taskId = existing.getId();
        // 关系行物理删除：uk_task_person(task_id, person_id) 是唯一索引，
        // 留着逻辑删的行会挡住「删掉再把他加回来」这条最普通的操作路径。
        // 另外人员删除前的引用检查只看关系表（禁止 JOIN），残留行会造成幽灵引用。
        taskMemberMapper.delete(Wrappers.<TaskMemberEntity>lambdaQuery()
                .eq(TaskMemberEntity::getTaskId, taskId));
        // 需求项逻辑删除（与任务主体同事务；保留数据便于追溯）
        taskItemMapper.delete(Wrappers.<TaskItemEntity>lambdaQuery()
                .eq(TaskItemEntity::getTaskId, taskId));

        // 任务主体逻辑删除
        taskMapper.update(null, Wrappers.<TaskEntity>lambdaUpdate()
                .eq(TaskEntity::getId, taskId)
                .set(TaskEntity::getIsDeleted, 1)
                .set(TaskEntity::getUpdatedAt, now)
                .set(TaskEntity::getUpdatedBy, operator));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BatchResultVO batchUpdate(TaskBatchUpdateDTO dto) {
        List<String> ids = normalizeIds(dto.getTaskIds(), "任务ID不能为空");
        boolean hasField = dto.getPriority() != null || dto.getTaskCategory() != null
                || dto.getTaskType() != null || dto.getLeadDeptName() != null
                || dto.getLeadProductName() != null || dto.getPlannedBatch() != null
                || dto.getImplDeptName() != null || dto.getImplTeamName() != null;
        if (!hasField) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请至少选择一个要修改的字段");
        }
        Integer priority = dto.getPriority() == null ? null : TaskPriorityEnum.fromValue(dto.getPriority()).getCode();

        List<TaskEntity> existing = taskMapper.selectList(Wrappers.<TaskEntity>lambdaQuery()
                .select(TaskEntity::getId, TaskEntity::getTaskName)
                .in(TaskEntity::getId, ids));
        Set<String> existingIds = existing.stream().map(TaskEntity::getId).collect(Collectors.toSet());

        BatchResultVO result = new BatchResultVO();
        for (String id : ids) {
            if (!existingIds.contains(id)) {
                result.addFailure(id, null, ErrorCode.NOT_FOUND.getCode(), "任务不存在，请刷新");
            }
        }
        if (existingIds.isEmpty()) {
            return result;
        }

        LocalDateTime now = LocalDateTime.now();
        LambdaUpdateWrapper<TaskEntity> update = Wrappers.lambdaUpdate();
        update.in(TaskEntity::getId, existingIds);
        if (priority != null) {
            update.set(TaskEntity::getPriority, priority);
        }
        if (dto.getTaskCategory() != null) {
            update.set(TaskEntity::getTaskCategory, StrUtil.trimToNull(dto.getTaskCategory()));
        }
        if (dto.getTaskType() != null) {
            update.set(TaskEntity::getTaskType, StrUtil.trimToNull(dto.getTaskType()));
        }
        if (dto.getLeadDeptName() != null) {
            update.set(TaskEntity::getLeadDeptName, StrUtil.trimToNull(dto.getLeadDeptName()));
        }
        if (dto.getLeadProductName() != null) {
            update.set(TaskEntity::getLeadProductName, StrUtil.trimToNull(dto.getLeadProductName()));
        }
        if (dto.getPlannedBatch() != null) {
            update.set(TaskEntity::getPlannedBatch, StrUtil.trimToNull(dto.getPlannedBatch()));
        }
        if (dto.getImplDeptName() != null) {
            update.set(TaskEntity::getImplDeptName, StrUtil.trimToNull(dto.getImplDeptName()));
        }
        if (dto.getImplTeamName() != null) {
            update.set(TaskEntity::getImplTeamName, StrUtil.trimToNull(dto.getImplTeamName()));
        }
        update.set(TaskEntity::getUpdatedAt, now)
                .set(TaskEntity::getUpdatedBy, AuthContext.currentUserId());
        taskMapper.update(null, update);
        result.addSuccess(existingIds.size());
        log.info("批量编辑任务：请求 {} 条，成功 {} 条，跳过不存在 {} 条，operator={}",
                ids.size(), existingIds.size(), result.getFailedCount(), AuthContext.currentUserId());
        return result;
    }


    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskVO updateWorkload(TaskWorkloadUpdateDTO dto) {
        TaskEntity existing = taskMapper.selectById(dto.getTaskId());
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在，请刷新");
        }

        // 数据范围 ALL 可改任意任务；OWN 仅限本人参与的任务（权限点 task:workload 由接口拦截器保证）
        AuthUser user = AuthContext.get();
        boolean canOperate = user != null && (user.hasDataScopeAll()
                || (StrUtil.isNotBlank(user.getPersonId()) && isTaskMember(dto.getTaskId(), user.getPersonId())));
        if (!canOperate) {
            throw new BizException(ErrorCode.NO_PERMISSION, "只能修改自己参与的任务");
        }

        List<TaskItemWorkloadDTO> changes = dto.getItems();
        if (CollUtil.isEmpty(changes)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "至少需要提交一个需求项的工作量");
        }
        List<TaskItemEntity> existingItems = loadItems(dto.getTaskId());
        Map<String, TaskItemEntity> itemById = new HashMap<>(existingItems.size());
        for (TaskItemEntity item : existingItems) {
            itemById.put(item.getId(), item);
        }

        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        Set<String> touched = new HashSet<>();
        for (TaskItemWorkloadDTO change : changes) {
            String itemId = StrUtil.trim(change.getItemId());
            if (StrUtil.isBlank(itemId) || !itemById.containsKey(itemId)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "需求项不存在或不属于当前任务");
            }
            if (!touched.add(itemId)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "同一需求项不能重复提交");
            }
            validateWorkload(change.getWorkload());
            // 只更新总工作量与审计字段：实体字段带 IGNORED 更新策略，用 updateById 传半成品会把
            // 功能/非功能/管控等工作量列一并写成 NULL，必须用显式 set 的局部更新
            taskItemMapper.update(null, Wrappers.<TaskItemEntity>lambdaUpdate()
                    .eq(TaskItemEntity::getId, itemId)
                    .set(TaskItemEntity::getWorkload, change.getWorkload())
                    .set(TaskItemEntity::getUpdatedAt, now)
                    .set(TaskItemEntity::getUpdatedBy, operator));
        }

        // 按更新后的全部需求项重算任务级汇总（只变总工作量，功能/非功能/管控来自各需求项原值）
        List<TaskItemEntity> latest = loadItems(dto.getTaskId());
        TaskEntity update = new TaskEntity();
        update.setId(dto.getTaskId());
        update.setVersion(dto.getVersion());
        applySummary(update, summarizeEntities(latest));
        update.setUpdatedAt(now);
        update.setUpdatedBy(operator);
        if (taskMapper.updateById(update) == 0) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        return taskQueryService.detail(dto.getTaskId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TaskVO appendItems(String taskId, List<TaskItemDTO> items) {
        TaskEntity existing = taskMapper.selectById(taskId);
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在，请刷新");
        }
        validateItems(items);
        List<TaskItemEntity> existingItems = loadItems(taskId);
        Set<String> existingNames = existingItems.stream()
                .map(TaskItemEntity::getItemName)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toSet());
        for (TaskItemDTO item : items) {
            String name = StrUtil.trim(item.getItemName());
            if (existingNames.contains(name)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "需求项名称已存在：" + name);
            }
            existingNames.add(name);
        }

        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        int startSort = nextSortNo(existingItems);
        insertItems(taskId, items, startSort, now, operator);

        List<TaskItemEntity> latest = loadItems(taskId);
        TaskEntity update = new TaskEntity();
        update.setId(taskId);
        update.setVersion(existing.getVersion());
        applySummary(update, summarizeEntities(latest));
        update.setUpdatedAt(now);
        update.setUpdatedBy(operator);
        if (taskMapper.updateById(update) == 0) {
            throw new BizException(ErrorCode.VERSION_CONFLICT);
        }
        return taskQueryService.detail(taskId);
    }

    @Override
    public TaskStatusVO changeStatus(TaskStatusChangeDTO dto) {
        TaskEventEnum event = TaskEventEnum.fromName(dto.getEvent());
        TaskEntity task = taskMapper.selectById(dto.getTaskId());
        if (task == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "任务不存在，请刷新");
        }

        AuthUser user = AuthContext.get();
        boolean fullScope = user != null && user.hasDataScopeAll();
        boolean isOwner = user != null && StrUtil.isNotBlank(user.getPersonId())
                && isTaskMember(task.getId(), user.getPersonId());

        TaskStatusMachine.Transition transition = TaskStatusMachine.decide(task.getStatus(), event, fullScope, isOwner);
        TaskStatusEnum target = transition.targetStatus(task.getPrevStatus());

        Integer newPrevStatus = task.getPrevStatus();
        if (transition.isWritePrevStatus()) {
            newPrevStatus = task.getStatus();
        } else if (transition.isClearPrevStatus()) {
            newPrevStatus = null;
        }

        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();

        // 流转用 status 自身作为并发条件，不用 version：流转的成功条件就是「状态仍是我读到的那个」
        LambdaUpdateWrapper<TaskEntity> update = Wrappers.lambdaUpdate();
        update.eq(TaskEntity::getId, task.getId())
                .eq(TaskEntity::getStatus, task.getStatus())
                .set(TaskEntity::getStatus, target.getCode())
                .set(TaskEntity::getPrevStatus, newPrevStatus)
                .set(TaskEntity::getUpdatedAt, now)
                .set(TaskEntity::getUpdatedBy, operator);
        int affected = taskMapper.update(null, update);
        if (affected == 0) {
            // 影响 0 行只可能是状态被别人改掉了
            throw new BizException(ErrorCode.STATUS_INVALID, "任务状态已变化，请刷新后重试");
        }

        if (StrUtil.isNotBlank(dto.getReason())) {
            log.info("任务状态流转：taskId={}，{} -> {}，事件={}，操作人={}，原因={}",
                    task.getId(), task.getStatus(), target.getCode(), event.name(), operator, dto.getReason());
        } else {
            log.info("任务状态流转：taskId={}，{} -> {}，事件={}，操作人={}",
                    task.getId(), task.getStatus(), target.getCode(), event.name(), operator);
        }
        return new TaskStatusVO(task.getId(), target.getCode(), target.getDesc(), newPrevStatus);
    }

    /**
     * 任务编号规范化：必填、trim、长度上限。
     *
     * @param rawTaskNo 原始编号
     * @return 规范化后的编号
     */
    private String normalizeTaskNo(String rawTaskNo) {
        String taskNo = StrUtil.trim(rawTaskNo);
        if (StrUtil.isBlank(taskNo)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "任务编号不能为空");
        }
        if (taskNo.length() > TASK_NO_MAX_LENGTH) {
            throw new BizException(ErrorCode.PARAM_INVALID,
                    "任务编号不能超过" + TASK_NO_MAX_LENGTH + "个字符");
        }
        return taskNo;
    }

    /**
     * 业务规则校验：区间与先后顺序的错误码统一为 2001，不混用 1001。
     *
     * @param dto 任务入参
     */
    private void validateFields(TaskCreateDTO dto) {
        validateItems(dto.getItems());
        String versionDesc = StrUtil.trim(dto.getVersionDesc());
        if (StrUtil.isBlank(versionDesc)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "版本情况不能为空");
        }
        if (!VersionDescEnum.isValid(versionDesc)) {
            throw new BizException(ErrorCode.PARAM_INVALID,
                    "版本情况只能为：" + VersionDescEnum.allowedText());
        }
        // 计划起止日期选填（导入任务模板不含该列）：两端都有值时才校验先后顺序
        if (dto.getPlanStartDate() != null && dto.getPlanEndDate() != null
                && dto.getPlanStartDate().isAfter(dto.getPlanEndDate())) {
            throw new BizException(ErrorCode.STATUS_INVALID, "计划开始日期不能晚于计划结束日期");
        }
        if (!checkMilestoneOrder(dto.getFtDate(), dto.getReleaseDate(), dto.getProdDate())) {
            throw new BizException(ErrorCode.STATUS_INVALID, "里程碑日期必须满足 功能测试 ≤ 正式交付 ≤ 投产");
        }
    }

    /**
     * 需求项集合校验：至少 1 项，逐项校验名称与全部数值字段。
     *
     * @param items 需求项列表
     */
    private void validateItems(List<TaskItemDTO> items) {
        if (CollUtil.isEmpty(items)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "至少需要一个需求项");
        }
        for (TaskItemDTO item : items) {
            validateItem(item);
        }
    }

    /**
     * 单个需求项校验：名称必填且不超长；总工作量 0~9999.9、0.5 步进；明细字段非负、精度与列宽一致。
     *
     * @param item 需求项入参
     */
    private void validateItem(TaskItemDTO item) {
        if (item == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "需求项不能为空");
        }
        String name = StrUtil.trim(item.getItemName());
        if (StrUtil.isBlank(name)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "需求项名称不能为空");
        }
        if (name.length() > ITEM_NAME_MAX_LENGTH) {
            throw new BizException(ErrorCode.PARAM_INVALID, "需求项名称不能超过" + ITEM_NAME_MAX_LENGTH + "个字符");
        }
        validateWorkload(item.getWorkload());
        validateOptionalDecimal(item.getFuncWorkload(), "功能工作量", DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE);
        validateOptionalDecimal(item.getNonFuncWorkload(), "非功能工作量", DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE);
        validateOptionalDecimal(item.getControlWorkload(), "管控工作量", DETAIL_WORKLOAD_MAX, DETAIL_WORKLOAD_SCALE);
        validateOptionalDecimal(item.getVendorFuncWorkload(), "厂商功能工作量", DETAIL_WORKLOAD_MAX,
                DETAIL_WORKLOAD_SCALE);
        validateOptionalDecimal(item.getVendorNonFuncWorkload(), "厂商非功能工作量", DETAIL_WORKLOAD_MAX,
                DETAIL_WORKLOAD_SCALE);
        validateOptionalDecimal(item.getBranchFuncWorkload(), "分行功能工作量", DETAIL_WORKLOAD_MAX,
                DETAIL_WORKLOAD_SCALE);
        validateOptionalDecimal(item.getBranchNonFuncWorkload(), "分行非功能工作量", DETAIL_WORKLOAD_MAX,
                DETAIL_WORKLOAD_SCALE);
        validateOptionalDecimal(item.getFunctionPoint(), "功能点数", FUNCTION_POINT_MAX, FUNCTION_POINT_SCALE);
        validateOptionalDecimal(item.getFuncTestWorkload(), "功能测试工作量", DETAIL_WORKLOAD_MAX,
                DETAIL_WORKLOAD_SCALE);
        validateOptionalDecimal(item.getNonFuncTestWorkload(), "非功能测试工作量", DETAIL_WORKLOAD_MAX,
                DETAIL_WORKLOAD_SCALE);
        validateOptionalDecimal(item.getPerfTestWorkload(), "性能测试工作量", DETAIL_WORKLOAD_MAX,
                DETAIL_WORKLOAD_SCALE);
    }

    /**
     * 选填非负数值校验：为空直接通过。
     *
     * @param value    字段值
     * @param label    字段中文名，用于提示
     * @param max      列可存最大值
     * @param maxScale 列小数位上限
     */
    private void validateOptionalDecimal(BigDecimal value, String label, BigDecimal max, int maxScale) {
        if (value == null) {
            return;
        }
        if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(max) > 0) {
            throw new BizException(ErrorCode.STATUS_INVALID,
                    label + "必须在 0 ~ " + max.toPlainString() + " 之间");
        }
        if (value.stripTrailingZeros().scale() > maxScale) {
            throw new BizException(ErrorCode.STATUS_INVALID, label + "最多保留 " + maxScale + " 位小数");
        }
    }

    /**
     * 工作量校验，create / update / updateWorkload 三处共用。
     *
     * <p>抽出来是因为成员改工作量走独立接口，如果只在 validateFields 里校验，
     * 成员通道就会漏掉 0.5 步进这条规则，产生「系统管理员改不了、成员却能改」的不一致。</p>
     *
     * <p>允许 0（如仅配合测试、无开发投入的任务），小于 0 仍拒绝；0 是 0.5 的整数倍，步进规则不受影响。</p>
     *
     * @param workload 工作量
     */
    private void validateWorkload(BigDecimal workload) {
        if (workload == null || workload.compareTo(BigDecimal.ZERO) < 0
                || workload.compareTo(MAX_WORKLOAD) > 0) {
            throw new BizException(ErrorCode.STATUS_INVALID, "工作量必须在 0 ~ 9999.9 之间");
        }
        if (workload.remainder(WORKLOAD_STEP).compareTo(BigDecimal.ZERO) != 0) {
            throw new BizException(ErrorCode.STATUS_INVALID, "工作量必须是 0.5 的整数倍");
        }
    }

    private boolean checkMilestoneOrder(LocalDate ft, LocalDate release, LocalDate prod) {
        return !ft.isAfter(release) && !release.isAfter(prod);
    }

    /**
     * 校验任务编号在未删除任务中未被占用（新建任务入口）。
     *
     * <p>迁移后任务编号代表唯一任务；导入按任务编号合并到已有任务，不再新建重复编号任务。</p>
     *
     * @param taskNo       已规范化的任务编号
     * @param excludeTaskId 需要排除的任务 ID（编辑场景；当前入口不涉及，传 null）
     */
    private void checkTaskNoAvailable(String taskNo, String excludeTaskId) {
        List<TaskEntity> hits = taskMapper.selectList(Wrappers.<TaskEntity>lambdaQuery()
                .select(TaskEntity::getId)
                .eq(TaskEntity::getTaskNo, taskNo));
        boolean occupied = hits.stream().anyMatch(row -> excludeTaskId == null || !excludeTaskId.equals(row.getId()));
        if (occupied) {
            throw new BizException(ErrorCode.PARAM_INVALID, "任务编号已存在：" + taskNo);
        }
    }

    /**
     * 查询任务下未删除的需求项，按 sort_no、id 升序。
     *
     * @param taskId 任务 ID
     * @return 需求项实体列表
     */
    private List<TaskItemEntity> loadItems(String taskId) {
        return taskItemMapper.selectList(Wrappers.<TaskItemEntity>lambdaQuery()
                .eq(TaskItemEntity::getTaskId, taskId)
                .orderByAsc(TaskItemEntity::getSortNo)
                .orderByAsc(TaskItemEntity::getId));
    }

    /**
     * 写入需求项（新建任务场景），排序号从 0 开始按入参顺序赋值。
     *
     * @param taskId   任务 ID
     * @param items    需求项入参（已校验）
     * @param now      当前时间
     * @param operator 操作人
     */
    private void insertItems(String taskId, List<TaskItemDTO> items, LocalDateTime now, String operator) {
        insertItems(taskId, items, 0, now, operator);
    }

    /**
     * 追加写入需求项（导入追加场景），排序号从现有最大排序号之后顺延。
     *
     * @param taskId   任务 ID
     * @param items    需求项入参（已校验）
     * @param startSort 起始排序号
     * @param now      当前时间
     * @param operator 操作人
     */
    private void insertItems(String taskId, List<TaskItemDTO> items, int startSort,
                             LocalDateTime now, String operator) {
        if (CollUtil.isEmpty(items)) {
            return;
        }
        int sort = startSort;
        for (TaskItemDTO dto : items) {
            TaskItemEntity entity = new TaskItemEntity();
            entity.setId(IdGenerator.nextId());
            entity.setTaskId(taskId);
            entity.setSortNo(dto.getSortNo() == null ? sort : dto.getSortNo());
            fillItemEntity(entity, dto);
            entity.setCreatedAt(now);
            entity.setUpdatedAt(now);
            entity.setCreatedBy(operator);
            entity.setUpdatedBy(operator);
            entity.setIsDeleted(0);
            taskItemMapper.insert(entity);
            sort++;
        }
    }

    /**
     * 编辑需求项归属校验：带 itemId 的必须属于当前任务；入参内 itemId 不重复、需求项名称不重复。
     *
     * @param items         入参需求项
     * @param existingItems 当前任务已有需求项
     */
    private void checkItemsForUpdate(List<TaskItemDTO> items, List<TaskItemEntity> existingItems) {
        Set<String> existingIds = existingItems.stream().map(TaskItemEntity::getId).collect(Collectors.toSet());
        Set<String> seenIds = new HashSet<>();
        Set<String> seenNames = new HashSet<>();
        for (TaskItemDTO item : items) {
            String itemId = StrUtil.trim(item.getItemId());
            if (StrUtil.isNotBlank(itemId)) {
                if (!existingIds.contains(itemId)) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "需求项不存在或不属于当前任务");
                }
                if (!seenIds.add(itemId)) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "需求项不能重复提交");
                }
            }
            String name = StrUtil.trim(item.getItemName());
            if (!seenNames.add(name)) {
                throw new BizException(ErrorCode.PARAM_INVALID, "需求项名称重复：" + name);
            }
        }
    }

    /**
     * 需求项差量落库：有 itemId 的更新、无 itemId 的新增、原有但本次未提交的逻辑删除。
     *
     * @param taskId        任务 ID
     * @param existingItems 当前任务已有需求项
     * @param items         入参需求项（已校验）
     * @param now           当前时间
     * @param operator      操作人
     */
    private void applyItemDiff(String taskId, List<TaskItemEntity> existingItems, List<TaskItemDTO> items,
                               LocalDateTime now, String operator) {
        Map<String, TaskItemEntity> existingById = new HashMap<>(existingItems.size());
        for (TaskItemEntity entity : existingItems) {
            existingById.put(entity.getId(), entity);
        }
        Set<String> keptIds = new HashSet<>();
        int sort = 0;
        for (TaskItemDTO dto : items) {
            String itemId = StrUtil.trim(dto.getItemId());
            if (StrUtil.isNotBlank(itemId) && existingById.containsKey(itemId)) {
                TaskItemEntity update = new TaskItemEntity();
                update.setId(itemId);
                update.setSortNo(sort);
                fillItemEntity(update, dto);
                update.setUpdatedAt(now);
                update.setUpdatedBy(operator);
                taskItemMapper.updateById(update);
                keptIds.add(itemId);
            } else {
                TaskItemEntity entity = new TaskItemEntity();
                entity.setId(IdGenerator.nextId());
                entity.setTaskId(taskId);
                entity.setSortNo(sort);
                fillItemEntity(entity, dto);
                entity.setCreatedAt(now);
                entity.setUpdatedAt(now);
                entity.setCreatedBy(operator);
                entity.setUpdatedBy(operator);
                entity.setIsDeleted(0);
                taskItemMapper.insert(entity);
            }
            sort++;
        }
        List<String> removedIds = existingIds(existingById).stream()
                .filter(id -> !keptIds.contains(id))
                .collect(Collectors.toList());
        if (!removedIds.isEmpty()) {
            taskItemMapper.delete(Wrappers.<TaskItemEntity>lambdaQuery()
                    .eq(TaskItemEntity::getTaskId, taskId)
                    .in(TaskItemEntity::getId, removedIds));
        }
    }

    /**
     * 把需求项入参的业务字段复制到实体。
     *
     * @param entity 目标实体
     * @param dto    需求项入参
     */
    private void fillItemEntity(TaskItemEntity entity, TaskItemDTO dto) {
        entity.setItemName(StrUtil.trim(dto.getItemName()));
        entity.setWorkload(dto.getWorkload());
        entity.setFuncWorkload(dto.getFuncWorkload());
        entity.setNonFuncWorkload(dto.getNonFuncWorkload());
        entity.setControlWorkload(dto.getControlWorkload());
        entity.setVendorFuncWorkload(dto.getVendorFuncWorkload());
        entity.setVendorNonFuncWorkload(dto.getVendorNonFuncWorkload());
        entity.setBranchFuncWorkload(dto.getBranchFuncWorkload());
        entity.setBranchNonFuncWorkload(dto.getBranchNonFuncWorkload());
        entity.setFunctionPoint(dto.getFunctionPoint());
        entity.setFuncTestWorkload(dto.getFuncTestWorkload());
        entity.setNonFuncTestWorkload(dto.getNonFuncTestWorkload());
        entity.setPerfTestWorkload(dto.getPerfTestWorkload());
    }

    /**
     * 已有需求项的最大排序号 + 1；无需求项返回 0。
     *
     * @param items 已有需求项
     * @return 下一个排序号
     */
    private int nextSortNo(List<TaskItemEntity> items) {
        int max = -1;
        for (TaskItemEntity item : items) {
            if (item.getSortNo() != null && item.getSortNo() > max) {
                max = item.getSortNo();
            }
        }
        return max + 1;
    }

    /**
     * 汇总需求项入参的工作量：任务级总工作量 = Σ 需求项总工作量；功能/非功能/管控 = 各自求和（null 按 0）。
     *
     * @param items 需求项入参（已校验）
     * @return 汇总结果
     */
    private ItemSummary summarize(List<TaskItemDTO> items) {
        BigDecimal workload = BigDecimal.ZERO;
        BigDecimal func = BigDecimal.ZERO;
        BigDecimal nonFunc = BigDecimal.ZERO;
        BigDecimal control = BigDecimal.ZERO;
        if (items != null) {
            for (TaskItemDTO item : items) {
                workload = workload.add(zeroIfNull(item.getWorkload()));
                func = func.add(zeroIfNull(item.getFuncWorkload()));
                nonFunc = nonFunc.add(zeroIfNull(item.getNonFuncWorkload()));
                control = control.add(zeroIfNull(item.getControlWorkload()));
            }
        }
        return new ItemSummary(workload, func, nonFunc, control);
    }

    /**
     * 汇总需求项实体的工作量（从库中重算场景使用）。
     *
     * @param items 需求项实体
     * @return 汇总结果
     */
    private ItemSummary summarizeEntities(List<TaskItemEntity> items) {
        BigDecimal workload = BigDecimal.ZERO;
        BigDecimal func = BigDecimal.ZERO;
        BigDecimal nonFunc = BigDecimal.ZERO;
        BigDecimal control = BigDecimal.ZERO;
        if (items != null) {
            for (TaskItemEntity item : items) {
                workload = workload.add(zeroIfNull(item.getWorkload()));
                func = func.add(zeroIfNull(item.getFuncWorkload()));
                nonFunc = nonFunc.add(zeroIfNull(item.getNonFuncWorkload()));
                control = control.add(zeroIfNull(item.getControlWorkload()));
            }
        }
        return new ItemSummary(workload, func, nonFunc, control);
    }

    /**
     * 把汇总结果写入任务实体；汇总值不得超过 DECIMAL(8,1) 列上限。
     *
     * @param entity  任务实体
     * @param summary 汇总结果
     */
    private void applySummary(TaskEntity entity, ItemSummary summary) {
        if (summary.workload.compareTo(DETAIL_WORKLOAD_MAX) > 0
                || summary.func.compareTo(DETAIL_WORKLOAD_MAX) > 0
                || summary.nonFunc.compareTo(DETAIL_WORKLOAD_MAX) > 0
                || summary.control.compareTo(DETAIL_WORKLOAD_MAX) > 0) {
            throw new BizException(ErrorCode.STATUS_INVALID, "需求项工作量合计超出上限");
        }
        entity.setWorkload(summary.workload.setScale(SUMMARY_SCALE, RoundingMode.HALF_UP));
        entity.setFuncWorkload(summary.func.setScale(SUMMARY_SCALE, RoundingMode.HALF_UP));
        entity.setNonFuncWorkload(summary.nonFunc.setScale(SUMMARY_SCALE, RoundingMode.HALF_UP));
        entity.setControlWorkload(summary.control.setScale(SUMMARY_SCALE, RoundingMode.HALF_UP));
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private List<String> existingIds(Map<String, TaskItemEntity> existingById) {
        return new ArrayList<>(existingById.keySet());
    }

    /**
     * 任务级工作量汇总结果。
     */
    private static final class ItemSummary {

        private final BigDecimal workload;

        private final BigDecimal func;

        private final BigDecimal nonFunc;

        private final BigDecimal control;

        private ItemSummary(BigDecimal workload, BigDecimal func, BigDecimal nonFunc, BigDecimal control) {
            this.workload = workload;
            this.func = func;
            this.nonFunc = nonFunc;
            this.control = control;
        }
    }

    /**
     * 插入任务；非预期的主键冲突统一翻译为系统错误。
     *
     * @param entity 待插入实体
     */
    private void insertTask(TaskEntity entity) {
        try {
            taskMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            log.error("任务插入失败：{}", ex.getMessage(), ex);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "任务创建失败，请重试");
        }
    }

    /**
     * 批量入参 ID 去重、去空白与数量校验。
     *
     * @param rawIds 原始 ID 列表
     * @param emptyMsg 空列表时的提示
     * @return 去重后的 ID 列表
     */
    private List<String> normalizeIds(List<String> rawIds, String emptyMsg) {
        Set<String> distinct = new LinkedHashSet<>();
        if (rawIds != null) {
            for (String rawId : rawIds) {
                String id = StrUtil.trim(rawId);
                if (StrUtil.isNotBlank(id)) {
                    distinct.add(id);
                }
            }
        }
        if (distinct.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, emptyMsg);
        }
        if (distinct.size() > BATCH_MAX_SIZE) {
            throw new BizException(ErrorCode.PARAM_INVALID, "单次批量操作不能超过" + BATCH_MAX_SIZE + "条");
        }
        return new ArrayList<>(distinct);
    }

    private void insertMembers(String taskId, List<TaskMemberDTO> members, LocalDateTime now, String operator) {
        for (TaskMemberDTO member : members) {
            TaskMemberEntity row = new TaskMemberEntity();
            row.setId(IdGenerator.nextId());
            row.setTaskId(taskId);
            row.setPersonId(member.getPersonId());
            row.setIsOwner(member.getIsOwner());
            row.setDevTask(member.getDevTask() == null ? "" : member.getDevTask());
            row.setCreatedAt(now);
            row.setCreatedBy(operator);
            taskMemberMapper.insert(row);
        }
    }

    /**
     * 差量落库：只增删改真正变化的行。
     *
     * @param taskId      任务 ID
     * @param existingRows 现有关系行
     * @param members     已校验的全量参与人
     * @param now         当前时间
     * @param operator    操作人
     */
    private void applyMemberDiff(String taskId, List<TaskMemberEntity> existingRows,
                                 List<TaskMemberDTO> members, LocalDateTime now, String operator) {
        TaskMemberAssembler.MemberDiff diff = TaskMemberAssembler.diff(existingRows, members);
        if (diff.isEmpty()) {
            return;
        }
        if (CollUtil.isNotEmpty(diff.getDeleteRowIds())) {
            taskMemberMapper.deleteBatchIds(new ArrayList<>(diff.getDeleteRowIds()));
        }
        if (CollUtil.isNotEmpty(diff.getInsertMembers())) {
            insertMembers(taskId, diff.getInsertMembers(), now, operator);
        }
        for (TaskMemberEntity memberUpdate : diff.getUpdates()) {
            // 显式 set：updateById 默认忽略 null，清空开发任务时必须用 UpdateWrapper
            taskMemberMapper.update(null, Wrappers.<TaskMemberEntity>lambdaUpdate()
                    .eq(TaskMemberEntity::getId, memberUpdate.getId())
                    .set(TaskMemberEntity::getIsOwner, memberUpdate.getIsOwner())
                    .set(TaskMemberEntity::getDevTask, memberUpdate.getDevTask()));
        }
    }

    /**
     * 判断人员是否为该任务参与人，供 R-own 判定。
     *
     * @param taskId   任务 ID
     * @param personId 人员 ID
     * @return true 表示是参与人
     */
    private boolean isTaskMember(String taskId, String personId) {
        List<TaskMemberEntity> rows = taskMemberMapper.selectList(Wrappers.<TaskMemberEntity>lambdaQuery()
                .select(TaskMemberEntity::getId)
                .eq(TaskMemberEntity::getTaskId, taskId)
                .eq(TaskMemberEntity::getPersonId, personId));
        return !rows.isEmpty();
    }

    /**
     * 编辑权限判定：数据范围 ALL 可编辑任意任务；OWN 仅可编辑自己负责的任务（owner_person_id = 当前人员）；
     * 其他一律 1003。普通参与人（非负责人）不能整单编辑，只能通过改工作量接口调整。
     * 权限点 task:update 已由接口拦截器校验，这里只判数据归属。
     *
     * @param existing 已存在的任务
     */
    private void checkEditable(TaskEntity existing) {
        AuthUser user = AuthContext.get();
        if (user == null) {
            throw new BizException(ErrorCode.NO_PERMISSION, "只能编辑自己负责的任务");
        }
        if (user.hasDataScopeAll()) {
            return;
        }
        if (!user.isSelf(existing.getOwnerPersonId())) {
            throw new BizException(ErrorCode.NO_PERMISSION, "只能编辑自己负责的任务");
        }
    }
}
