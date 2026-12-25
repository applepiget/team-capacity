package com.team.capacity.task;

import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.auth.enums.DataScopeEnum;
import com.team.capacity.common.api.BatchFailureVO;
import com.team.capacity.common.api.BatchResultVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.enums.PersonStatusEnum;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.task.dto.TaskBatchUpdateDTO;
import com.team.capacity.task.dto.TaskCreateDTO;
import com.team.capacity.task.dto.TaskItemDTO;
import com.team.capacity.task.dto.TaskItemWorkloadDTO;
import com.team.capacity.task.dto.TaskMemberDTO;
import com.team.capacity.task.dto.TaskUpdateDTO;
import com.team.capacity.task.dto.TaskWorkloadUpdateDTO;
import com.team.capacity.task.entity.TaskEntity;
import com.team.capacity.task.entity.TaskItemEntity;
import com.team.capacity.task.mapper.TaskItemMapper;
import com.team.capacity.task.mapper.TaskMapper;
import com.team.capacity.task.mapper.TaskMemberMapper;
import com.team.capacity.task.service.TaskQueryService;
import com.team.capacity.task.service.TaskStatusRefresher;
import com.team.capacity.task.service.impl.TaskWriteServiceImpl;
import com.team.capacity.task.vo.TaskVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 任务写服务单测：覆盖任务编号校验、需求项写入与任务级汇总、明细数值校验、
 * 导入批量建任务、编辑需求项差量、按需求项改工作量、追加需求项、批量删除与批量编辑。
 */
@SuppressWarnings({"unchecked", "rawtypes"})
@ExtendWith(MockitoExtension.class)
@DisplayName("M-02 任务写入")
class TaskWriteServiceImplTest extends TaskTestSupport {

    @Mock
    private TaskMapper taskMapper;

    @Mock
    private TaskMemberMapper taskMemberMapper;

    @Mock
    private TaskItemMapper taskItemMapper;

    @Mock
    private PersonQueryService personQueryService;

    @Mock
    private TaskQueryService taskQueryService;

    @Mock
    private TaskStatusRefresher taskStatusRefresher;

    @InjectMocks
    private TaskWriteServiceImpl taskWriteService;

    @BeforeEach
    void setUpAuth() {
        // 默认以数据范围 ALL 的账号身份运行；权限相关用例在用例内切换为 OWN 范围成员身份
        AuthContext.set(loginUser("uid-admin", null, DataScopeEnum.ALL));
    }

    @AfterEach
    void clearAuth() {
        AuthContext.clear();
    }

    /** 构造成员登录身份（OWN 数据范围；personId 用于判定是否任务负责人） */
    private void loginAsMember(String personId) {
        AuthContext.set(loginUser(personId, personId, DataScopeEnum.OWN));
    }

    /** 构造登录身份：userId / 绑定人员 / 数据范围（权限点由接口拦截器校验，服务层只看数据范围） */
    private AuthUser loginUser(String userId, String personId, DataScopeEnum dataScope) {
        AuthUser user = new AuthUser();
        user.setUserId(userId);
        user.setUsername(userId);
        user.setPersonId(personId);
        user.setDataScope(dataScope);
        return user;
    }

    // ---------------------------------------------------------------- 构造样本

    private TaskItemDTO item(String name, String workload, String func, String nonFunc, String control) {
        TaskItemDTO item = new TaskItemDTO();
        item.setItemName(name);
        item.setWorkload(workload == null ? null : new BigDecimal(workload));
        item.setFuncWorkload(func == null ? null : new BigDecimal(func));
        item.setNonFuncWorkload(nonFunc == null ? null : new BigDecimal(nonFunc));
        item.setControlWorkload(control == null ? null : new BigDecimal(control));
        return item;
    }

    private TaskCreateDTO validCreateDTO() {
        TaskCreateDTO dto = new TaskCreateDTO();
        dto.setTaskNo("  RW-20261217-001  ");
        dto.setTaskName("  登录页改版  ");
        dto.setTaskCategory("版本任务");
        dto.setTaskType("需求类");
        dto.setVersionDesc("有版本");
        dto.setLeadDeptName("科技部");
        TaskItemDTO item = item("登录页改造", "8.5", "5.0", null, null);
        item.setFunctionPoint(new BigDecimal("12.5"));
        dto.setItems(new ArrayList<>(Collections.singletonList(item)));
        dto.setPlanStartDate(LocalDate.of(2026, 3, 1));
        dto.setPlanEndDate(LocalDate.of(2026, 3, 10));
        dto.setFtDate(LocalDate.of(2026, 3, 11));
        dto.setReleaseDate(LocalDate.of(2026, 3, 12));
        dto.setProdDate(LocalDate.of(2026, 3, 13));
        TaskMemberDTO owner = new TaskMemberDTO();
        owner.setPersonId("p1");
        owner.setIsOwner(1);
        dto.setMembers(Collections.singletonList(owner));
        return dto;
    }

    private TaskCreateDTO batchDTO(String taskNo, String taskName, String itemName) {
        TaskCreateDTO dto = new TaskCreateDTO();
        dto.setTaskNo(taskNo);
        dto.setTaskName(taskName);
        dto.setVersionDesc("仅配合测试");
        dto.setItems(new ArrayList<>(Collections.singletonList(item(itemName, "8", "3", "1", null))));
        dto.setPlanStartDate(LocalDate.of(2026, 3, 9));
        dto.setPlanEndDate(LocalDate.of(2026, 3, 11));
        dto.setFtDate(LocalDate.of(2026, 3, 9));
        dto.setReleaseDate(LocalDate.of(2026, 3, 10));
        dto.setProdDate(LocalDate.of(2026, 3, 11));
        dto.setMembers(new ArrayList<>());
        return dto;
    }

    private TaskUpdateDTO updateDTO(String taskNo) {
        TaskUpdateDTO dto = new TaskUpdateDTO();
        dto.setTaskId("t1");
        dto.setVersion(1);
        dto.setTaskNo(taskNo);
        dto.setTaskName("任务");
        dto.setVersionDesc("有版本");
        dto.setItems(new ArrayList<>(Collections.singletonList(item("需求项一", "8", "2", null, null))));
        dto.setPlanStartDate(LocalDate.of(2026, 3, 1));
        dto.setPlanEndDate(LocalDate.of(2026, 3, 10));
        dto.setFtDate(LocalDate.of(2026, 3, 11));
        dto.setReleaseDate(LocalDate.of(2026, 3, 12));
        dto.setProdDate(LocalDate.of(2026, 3, 13));
        return dto;
    }

    private Map<String, PersonBriefVO> personMap() {
        Map<String, PersonBriefVO> map = new HashMap<>();
        map.put("p1", new PersonBriefVO("p1", "张三", PersonStatusEnum.ON_DUTY.getCode()));
        return map;
    }

    private TaskItemEntity existingItem(String id, String name, String workload, String func) {
        TaskItemEntity entity = new TaskItemEntity();
        entity.setId(id);
        entity.setTaskId("t1");
        entity.setItemName(name);
        entity.setWorkload(workload == null ? null : new BigDecimal(workload));
        entity.setFuncWorkload(func == null ? null : new BigDecimal(func));
        entity.setSortNo(0);
        return entity;
    }

    // ---------------------------------------------------------------- create

    @Test
    @DisplayName("新建：任务编号 trim 后落库，需求项写入，任务级工作量按需求项汇总")
    void shouldCreateWithItemsAndSummary() {
        when(personQueryService.mapByIds(anyCollection())).thenReturn(personMap());
        when(taskMapper.insert(any())).thenReturn(1);
        when(taskQueryService.detail(any())).thenReturn(new TaskVO());

        taskWriteService.create(validCreateDTO());

        ArgumentCaptor<TaskEntity> taskCaptor = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskMapper).insert(taskCaptor.capture());
        TaskEntity saved = taskCaptor.getValue();
        assertEquals("RW-20261217-001", saved.getTaskNo(), "编号 trim 后落库");
        assertEquals("登录页改版", saved.getTaskName());
        assertEquals("版本任务", saved.getTaskCategory());
        assertEquals("需求类", saved.getTaskType());
        assertEquals("科技部", saved.getLeadDeptName());
        assertEquals(0, new BigDecimal("8.5").compareTo(saved.getWorkload()), "任务总工作量 = 需求项总工作量");
        assertEquals(0, new BigDecimal("5.0").compareTo(saved.getFuncWorkload()), "任务功能工作量 = 需求项之和");
        assertEquals(0, BigDecimal.ZERO.compareTo(saved.getNonFuncWorkload()), "null 按 0 汇总");
        assertEquals(Integer.valueOf(10), saved.getStatus(), "新建先落待开始，由刷新按日期改写");
        assertEquals("p1", saved.getOwnerPersonId());
        assertEquals(Integer.valueOf(1), saved.getMemberCount());

        ArgumentCaptor<TaskItemEntity> itemCaptor = ArgumentCaptor.forClass(TaskItemEntity.class);
        verify(taskItemMapper).insert(itemCaptor.capture());
        TaskItemEntity savedItem = itemCaptor.getValue();
        assertEquals("登录页改造", savedItem.getItemName());
        assertEquals(saved.getId(), savedItem.getTaskId());
        assertEquals(Integer.valueOf(0), savedItem.getSortNo());
        assertEquals(0, new BigDecimal("8.5").compareTo(savedItem.getWorkload()));
        assertEquals(0, new BigDecimal("5.0").compareTo(savedItem.getFuncWorkload()));
        assertEquals(0, new BigDecimal("12.5").compareTo(savedItem.getFunctionPoint()));
        verify(taskStatusRefresher).refresh(Collections.singletonList(saved.getId()));
    }

    @Test
    @DisplayName("新建：多个需求项 → 任务总工作量与功能/非功能/管控分别为各项之和")
    void shouldSumMultipleItems() {
        TaskCreateDTO dto = validCreateDTO();
        dto.setItems(new ArrayList<>(Arrays.asList(
                item("需求项A", "10", "4", "2", "1"),
                item("需求项B", "5.5", "3", null, "0.5"))));
        when(personQueryService.mapByIds(anyCollection())).thenReturn(personMap());
        when(taskMapper.insert(any())).thenReturn(1);
        when(taskQueryService.detail(any())).thenReturn(new TaskVO());

        taskWriteService.create(dto);

        ArgumentCaptor<TaskEntity> captor = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskMapper).insert(captor.capture());
        TaskEntity saved = captor.getValue();
        assertEquals(0, new BigDecimal("15.5").compareTo(saved.getWorkload()));
        assertEquals(0, new BigDecimal("7.0").compareTo(saved.getFuncWorkload()));
        assertEquals(0, new BigDecimal("2.0").compareTo(saved.getNonFuncWorkload()));
        assertEquals(0, new BigDecimal("1.5").compareTo(saved.getControlWorkload()));
        verify(taskItemMapper, times(2)).insert(any());
        ArgumentCaptor<TaskItemEntity> itemCaptor = ArgumentCaptor.forClass(TaskItemEntity.class);
        verify(taskItemMapper, times(2)).insert(itemCaptor.capture());
        assertEquals(Integer.valueOf(0), itemCaptor.getAllValues().get(0).getSortNo());
        assertEquals(Integer.valueOf(1), itemCaptor.getAllValues().get(1).getSortNo());
    }

    @Test
    @DisplayName("新建：需求项集合为空 → 1001「至少需要一个需求项」，不写库")
    void shouldRejectEmptyItems() {
        TaskCreateDTO dto = validCreateDTO();
        dto.setItems(new ArrayList<>());

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.create(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("至少需要一个需求项", ex.getMessage());
        verify(taskMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新建：需求项名称缺失 → 1001「需求项名称不能为空」，不写库")
    void shouldRejectBlankItemName() {
        TaskCreateDTO dto = validCreateDTO();
        dto.getItems().get(0).setItemName("  ");

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.create(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("需求项名称不能为空", ex.getMessage());
        verify(taskMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新建：任务编号缺失 → 1001「任务编号不能为空」，不写库")
    void shouldRejectBlankTaskNoOnCreate() {
        TaskCreateDTO dto = validCreateDTO();
        dto.setTaskNo("   ");

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.create(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("任务编号不能为空", ex.getMessage());
        verify(taskMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新建：任务编号超过 24 字符 → 1001")
    void shouldRejectTooLongTaskNoOnCreate() {
        TaskCreateDTO dto = validCreateDTO();
        StringBuilder longNo = new StringBuilder();
        for (int i = 0; i < 25; i++) {
            longNo.append("N");
        }
        dto.setTaskNo(longNo.toString());

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.create(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("不能超过24个字符"), ex.getMessage());
    }

    @Test
    @DisplayName("新建：任务编号已存在 → 1001「任务编号已存在」，不写库")
    void shouldRejectDuplicateTaskNoOnCreate() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t0");
        existing.setTaskNo("RW-20261217-001");
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(existing));
        TaskCreateDTO dto = validCreateDTO();
        dto.setTaskNo("RW-20261217-001");

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.create(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("任务编号已存在"), ex.getMessage());
        verify(taskMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新建：版本情况缺失/非法 → 1001，不写库")
    void shouldRejectBlankOrIllegalVersionDescOnCreate() {
        TaskCreateDTO blank = validCreateDTO();
        blank.setVersionDesc("   ");
        BizException ex1 = assertThrows(BizException.class, () -> taskWriteService.create(blank));
        assertEquals("版本情况不能为空", ex1.getMessage());

        TaskCreateDTO illegal = validCreateDTO();
        illegal.setVersionDesc("其他版本");
        BizException ex2 = assertThrows(BizException.class, () -> taskWriteService.create(illegal));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex2.getCode());
        assertTrue(ex2.getMessage().contains("有版本 / 仅配合测试"), ex2.getMessage());
        verify(taskMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新建：明细工作量小数超过 1 位 → 2001「最多保留 1 位小数」")
    void shouldRejectTooPreciseDetailWorkload() {
        TaskCreateDTO dto = validCreateDTO();
        dto.getItems().get(0).setFuncWorkload(new BigDecimal("1.25"));

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.create(dto));
        assertEquals(ErrorCode.STATUS_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("功能工作量"), ex.getMessage());
        assertTrue(ex.getMessage().contains("最多保留 1 位小数"), ex.getMessage());
        verify(taskMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新建：功能点数为负数 → 2001「必须在 0 ~ 99999999.99 之间」")
    void shouldRejectNegativeFunctionPoint() {
        TaskCreateDTO dto = validCreateDTO();
        dto.getItems().get(0).setFunctionPoint(new BigDecimal("-1"));

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.create(dto));
        assertEquals(ErrorCode.STATUS_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("功能点数"), ex.getMessage());
        verify(taskMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新建：需求项总工作量为 0 → 允许，任务汇总为 0")
    void shouldAllowZeroWorkloadOnCreate() {
        TaskCreateDTO dto = validCreateDTO();
        dto.getItems().get(0).setWorkload(BigDecimal.ZERO);
        dto.getItems().get(0).setFuncWorkload(null);
        when(personQueryService.mapByIds(anyCollection())).thenReturn(personMap());
        when(taskMapper.insert(any())).thenReturn(1);
        when(taskQueryService.detail(any())).thenReturn(new TaskVO());

        taskWriteService.create(dto);

        ArgumentCaptor<TaskEntity> captor = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskMapper).insert(captor.capture());
        assertEquals(0, BigDecimal.ZERO.compareTo(captor.getValue().getWorkload()), "总工作量 0 应原样汇总");
    }

    @Test
    @DisplayName("新建：需求项总工作量为负数 → 2001；0.3 → 步进错误")
    void shouldRejectInvalidWorkloadOnCreate() {
        TaskCreateDTO negative = validCreateDTO();
        negative.getItems().get(0).setWorkload(new BigDecimal("-0.5"));
        BizException ex1 = assertThrows(BizException.class, () -> taskWriteService.create(negative));
        assertEquals(ErrorCode.STATUS_INVALID.getCode(), ex1.getCode());
        assertTrue(ex1.getMessage().contains("0 ~ 9999.9"), ex1.getMessage());

        TaskCreateDTO halfStep = validCreateDTO();
        halfStep.getItems().get(0).setWorkload(new BigDecimal("0.3"));
        BizException ex2 = assertThrows(BizException.class, () -> taskWriteService.create(halfStep));
        assertTrue(ex2.getMessage().contains("0.5 的整数倍"), ex2.getMessage());
        verify(taskMapper, never()).insert(any());
    }

    // ---------------------------------------------------------------- create：版本情况与参与人规则

    @Test
    @DisplayName("新建：版本情况为「仅配合测试」时允许没有负责人与参与人")
    void shouldAllowEmptyMembersWhenJointTestOnCreate() {
        TaskCreateDTO dto = validCreateDTO();
        dto.setVersionDesc("仅配合测试");
        dto.setMembers(Collections.emptyList());
        when(taskMapper.insert(any())).thenReturn(1);
        when(taskQueryService.detail(any())).thenReturn(new TaskVO());

        taskWriteService.create(dto);

        ArgumentCaptor<TaskEntity> captor = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskMapper).insert(captor.capture());
        TaskEntity saved = captor.getValue();
        assertNull(saved.getOwnerPersonId(), "仅配合测试允许暂无负责人");
        assertEquals(Integer.valueOf(0), saved.getMemberCount());
        verify(personQueryService, never()).mapByIds(any());
        verify(taskMemberMapper, never()).insert(any());
    }

    @Test
    @DisplayName("新建：版本情况为「有版本」时没有负责人与参与人 → 2002")
    void shouldRejectEmptyMembersWhenHasVersionOnCreate() {
        TaskCreateDTO dto = validCreateDTO();
        dto.setVersionDesc("有版本");
        dto.setMembers(Collections.emptyList());

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.create(dto));
        assertEquals(ErrorCode.MEMBER_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("有版本"), ex.getMessage());
        verify(taskMapper, never()).insert(any());
    }

    // ---------------------------------------------------------------- createBatch

    @Test
    @DisplayName("导入批量建任务：无参与人 → 负责人置空、参与人数 0，且不查人员表；每任务写入需求项")
    void shouldAllowEmptyMembersInBatch() {
        when(taskMapper.insert(any())).thenReturn(1);

        int created = taskWriteService.createBatch(
                Collections.singletonList(batchDTO("NO-1", "导入任务", "需求项一")));

        assertEquals(1, created);
        ArgumentCaptor<TaskEntity> captor = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskMapper).insert(captor.capture());
        TaskEntity saved = captor.getValue();
        assertNull(saved.getOwnerPersonId(), "导入任务允许暂无负责人");
        assertEquals(Integer.valueOf(0), saved.getMemberCount());
        assertEquals(Integer.valueOf(10), saved.getStatus());
        assertEquals(0, new BigDecimal("8").compareTo(saved.getWorkload()));
        assertEquals(0, new BigDecimal("3").compareTo(saved.getFuncWorkload()));
        verify(taskItemMapper, times(1)).insert(any());
        verify(personQueryService, never()).mapByIds(any());
        verify(taskMemberMapper, never()).insert(any());
        verify(taskStatusRefresher).refresh(Collections.singletonList(saved.getId()));
    }

    @Test
    @DisplayName("导入批量建任务：空列表直接返回 0")
    void shouldReturnZeroForEmptyBatch() {
        assertEquals(0, taskWriteService.createBatch(Collections.emptyList()));
        verify(taskMapper, never()).insert(any());
    }

    // ---------------------------------------------------------------- update

    @Test
    @DisplayName("编辑：传入的任务编号与库中不一致 → 1001「任务编号创建后不可修改」")
    void shouldRejectTaskNoChangeOnUpdate() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskNo("NO-ORIGIN");
        when(taskMapper.selectById("t1")).thenReturn(existing);

        TaskUpdateDTO dto = updateDTO("NO-CHANGED");

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.update(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("任务编号创建后不可修改", ex.getMessage());
        verify(taskMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("编辑：需求项差量保存（保留并更新原项、新增无 ID 项、移除未提交项）并重算汇总")
    void shouldApplyItemDiffOnUpdate() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskNo("NO-1");
        existing.setOwnerPersonId("p1");
        existing.setMemberCount(1);
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskMapper.updateById(any())).thenReturn(1);
        when(taskMemberMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(personQueryService.mapByIds(anyCollection())).thenReturn(personMap());
        when(taskQueryService.detail(any())).thenReturn(new TaskVO());
        when(taskItemMapper.selectList(any())).thenReturn(Collections.singletonList(
                existingItem("i1", "旧需求项", "5", "2")));

        TaskUpdateDTO dto = updateDTO("NO-1");
        TaskItemDTO keep = item("保留项", "9", "4", null, null);
        keep.setItemId("i1");
        TaskItemDTO added = item("新增项", "3", "1", "1", "1");
        dto.setItems(new ArrayList<>(Arrays.asList(keep, added)));
        TaskMemberDTO owner = new TaskMemberDTO();
        owner.setPersonId("p1");
        owner.setIsOwner(1);
        dto.setMembers(Collections.singletonList(owner));

        taskWriteService.update(dto);

        ArgumentCaptor<TaskEntity> taskCaptor = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskMapper).updateById(taskCaptor.capture());
        TaskEntity updated = taskCaptor.getValue();
        assertEquals(0, new BigDecimal("12").compareTo(updated.getWorkload()), "任务总工作量 = 9 + 3");
        assertEquals(0, new BigDecimal("5").compareTo(updated.getFuncWorkload()), "任务功能工作量 = 4 + 1");
        assertEquals(0, new BigDecimal("1").compareTo(updated.getNonFuncWorkload()));
        assertEquals(0, new BigDecimal("1").compareTo(updated.getControlWorkload()));

        ArgumentCaptor<TaskItemEntity> itemCaptor = ArgumentCaptor.forClass(TaskItemEntity.class);
        verify(taskItemMapper).updateById(itemCaptor.capture());
        TaskItemEntity itemUpdate = itemCaptor.getValue();
        assertEquals("i1", itemUpdate.getId());
        assertEquals("保留项", itemUpdate.getItemName());
        assertEquals(0, new BigDecimal("9").compareTo(itemUpdate.getWorkload()));
        verify(taskItemMapper, times(1)).insert(any());
        // 原需求项 i1 已被保留，不应被删除
        verify(taskItemMapper, never()).delete(any());
    }

    @Test
    @DisplayName("编辑：未提交的原有需求项被逻辑删除")
    void shouldRemoveMissingItemsOnUpdate() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskNo("NO-1");
        existing.setOwnerPersonId("p1");
        existing.setMemberCount(1);
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskMapper.updateById(any())).thenReturn(1);
        when(taskMemberMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(personQueryService.mapByIds(anyCollection())).thenReturn(personMap());
        when(taskQueryService.detail(any())).thenReturn(new TaskVO());
        when(taskItemMapper.selectList(any())).thenReturn(Collections.singletonList(
                existingItem("i1", "旧需求项", "5", "2")));

        TaskUpdateDTO dto = updateDTO("NO-1");
        TaskMemberDTO owner = new TaskMemberDTO();
        owner.setPersonId("p1");
        owner.setIsOwner(1);
        dto.setMembers(Collections.singletonList(owner));

        taskWriteService.update(dto);

        verify(taskItemMapper).delete(any());
        verify(taskItemMapper, times(1)).insert(any());
    }

    @Test
    @DisplayName("编辑：提交不存在的需求项 ID → 1001「需求项不存在或不属于当前任务」")
    void shouldRejectUnknownItemIdOnUpdate() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskNo("NO-1");
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskItemMapper.selectList(any())).thenReturn(Collections.singletonList(
                existingItem("i1", "旧需求项", "5", "2")));

        TaskUpdateDTO dto = updateDTO("NO-1");
        dto.getItems().get(0).setItemId("i-not-exist");

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.update(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("需求项不存在"), ex.getMessage());
        verify(taskMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("编辑：版本情况为「仅配合测试」时可没有参与人，负责人与参与人数被显式清空")
    void shouldAllowEmptyMembersForJointTestOnUpdate() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskNo("NO-ORIGIN");
        existing.setOwnerPersonId("p1");
        existing.setMemberCount(1);
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskMapper.updateById(any())).thenReturn(1);
        when(taskQueryService.detail(any())).thenReturn(new TaskVO());

        TaskUpdateDTO dto = updateDTO("NO-ORIGIN");
        dto.setTaskName("配合测试任务");
        dto.setVersionDesc("仅配合测试");
        dto.setMembers(new ArrayList<>());

        taskWriteService.update(dto);

        verify(taskMapper, times(1)).updateById(any());
        verify(taskMapper, times(1)).update(isNull(), any());
        verify(personQueryService, never()).mapByIds(any());
        verify(taskStatusRefresher).refresh(Collections.singletonList("t1"));
    }

    @Test
    @DisplayName("编辑：版本情况为「有版本」时没有参与人 → 2002，不写库")
    void shouldRejectEmptyMembersWhenHasVersionOnUpdate() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskNo("NO-ORIGIN");
        when(taskMapper.selectById("t1")).thenReturn(existing);

        TaskUpdateDTO dto = updateDTO("NO-ORIGIN");
        dto.setTaskName("有版本任务");
        dto.setVersionDesc("有版本");
        dto.setMembers(new ArrayList<>());

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.update(dto));
        assertEquals(ErrorCode.MEMBER_INVALID.getCode(), ex.getCode());
        verify(taskMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("编辑：任务负责人（成员角色）可编辑自己负责的任务")
    void shouldAllowOwnerMemberToEditTask() {
        loginAsMember("p1");
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskNo("NO-1");
        existing.setOwnerPersonId("p1");
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskMemberMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(personQueryService.mapByIds(anyCollection())).thenReturn(personMap());
        when(taskMapper.updateById(any())).thenReturn(1);
        when(taskQueryService.detail(any())).thenReturn(new TaskVO());

        TaskUpdateDTO dto = updateDTO("NO-1");
        dto.setTaskName("我负责的任务");
        TaskMemberDTO owner = new TaskMemberDTO();
        owner.setPersonId("p1");
        owner.setIsOwner(1);
        dto.setMembers(Collections.singletonList(owner));

        taskWriteService.update(dto);

        verify(taskMapper, times(1)).updateById(any());
    }

    @Test
    @DisplayName("编辑：非负责人成员编辑任务 → 1003，不写库")
    void shouldRejectNonOwnerMemberOnUpdate() {
        loginAsMember("p2");
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskNo("NO-1");
        existing.setOwnerPersonId("p1");
        when(taskMapper.selectById("t1")).thenReturn(existing);

        TaskUpdateDTO dto = updateDTO("NO-1");
        dto.setTaskName("他人负责的任务");

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.update(dto));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), ex.getCode());
        verify(taskMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("编辑：任务负责人（成员角色）切换为「仅配合测试」并清空参与人可保存")
    void shouldAllowOwnerMemberToClearMembersWhenJointTest() {
        loginAsMember("p1");
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskNo("NO-1");
        existing.setOwnerPersonId("p1");
        existing.setMemberCount(1);
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskMapper.updateById(any())).thenReturn(1);
        when(taskQueryService.detail(any())).thenReturn(new TaskVO());

        TaskUpdateDTO dto = updateDTO("NO-1");
        dto.setTaskName("转为配合测试");
        dto.setVersionDesc("仅配合测试");
        dto.setMembers(new ArrayList<>());

        taskWriteService.update(dto);

        verify(taskMapper, times(1)).updateById(any());
        verify(taskMapper, times(1)).update(isNull(), any());
    }

    // ---------------------------------------------------------------- updateWorkload（按需求项）

    private TaskWorkloadUpdateDTO workloadDTO(String itemId, String workload) {
        TaskItemWorkloadDTO change = new TaskItemWorkloadDTO();
        change.setItemId(itemId);
        change.setWorkload(workload == null ? null : new BigDecimal(workload));
        TaskWorkloadUpdateDTO dto = new TaskWorkloadUpdateDTO();
        dto.setTaskId("t1");
        dto.setVersion(2);
        dto.setItems(Collections.singletonList(change));
        return dto;
    }

    @Test
    @DisplayName("按需求项改工作量：更新需求项总工作量并重算任务总工作量（功能/非功能/管控不变）")
    void shouldUpdateItemWorkloadAndRecomputeSummary() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setVersion(2);
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskItemMapper.selectList(any())).thenReturn(
                Collections.singletonList(existingItem("i1", "需求项一", "5", "2")),
                Collections.singletonList(existingItem("i1", "需求项一", "7.5", "2")));
        when(taskMapper.updateById(any())).thenReturn(1);
        when(taskQueryService.detail("t1")).thenReturn(new TaskVO());

        taskWriteService.updateWorkload(workloadDTO("i1", "7.5"));

        // 需求项只做局部更新（lambdaUpdate 显式 set 总工作量），不能用 updateById 覆盖其他工作量列
        verify(taskItemMapper).update(isNull(), any());
        verify(taskItemMapper, never()).updateById(any());

        ArgumentCaptor<TaskEntity> taskCaptor = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskMapper).updateById(taskCaptor.capture());
        TaskEntity updated = taskCaptor.getValue();
        assertEquals(0, new BigDecimal("7.5").compareTo(updated.getWorkload()));
        assertEquals(0, new BigDecimal("2").compareTo(updated.getFuncWorkload()));
        assertEquals(Integer.valueOf(2), updated.getVersion());
    }

    @Test
    @DisplayName("按需求项改工作量：需求项不属于当前任务 → 1001")
    void shouldRejectUnknownItemOnUpdateWorkload() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskItemMapper.selectList(any())).thenReturn(Collections.singletonList(
                existingItem("i1", "需求项一", "5", "2")));

        BizException ex = assertThrows(BizException.class,
                () -> taskWriteService.updateWorkload(workloadDTO("i-other", "6")));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("需求项不存在"), ex.getMessage());
        verify(taskItemMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("按需求项改工作量：工作量非法 → 2001，不写库")
    void shouldRejectInvalidWorkloadOnUpdateWorkload() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskItemMapper.selectList(any())).thenReturn(Collections.singletonList(
                existingItem("i1", "需求项一", "5", "2")));

        BizException ex = assertThrows(BizException.class,
                () -> taskWriteService.updateWorkload(workloadDTO("i1", "1.2")));
        assertEquals(ErrorCode.STATUS_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("0.5 的整数倍"), ex.getMessage());
        verify(taskItemMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("按需求项改工作量：普通成员非参与人 → 1003；参与人可改")
    void shouldEnforceMemberPermissionOnUpdateWorkload() {
        loginAsMember("p2");
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskMemberMapper.selectList(any())).thenReturn(Collections.emptyList());

        BizException ex = assertThrows(BizException.class,
                () -> taskWriteService.updateWorkload(workloadDTO("i1", "6")));
        assertEquals(ErrorCode.NO_PERMISSION.getCode(), ex.getCode());
        verify(taskItemMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("按需求项改工作量：版本冲突 → 2006")
    void shouldRejectVersionConflictOnUpdateWorkload() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskItemMapper.selectList(any())).thenReturn(Collections.singletonList(
                existingItem("i1", "需求项一", "5", "2")));
        when(taskMapper.updateById(any())).thenReturn(0);

        BizException ex = assertThrows(BizException.class,
                () -> taskWriteService.updateWorkload(workloadDTO("i1", "6")));
        assertEquals(ErrorCode.VERSION_CONFLICT.getCode(), ex.getCode());
    }

    // ---------------------------------------------------------------- appendItems

    @Test
    @DisplayName("追加需求项：写入需求项并重算任务汇总，排序号顺延")
    void shouldAppendItemsAndRecomputeSummary() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setVersion(3);
        when(taskMapper.selectById("t1")).thenReturn(existing);
        TaskItemEntity old = existingItem("i1", "已有需求项", "5", "2");
        TaskItemEntity added = existingItem("i2", "新增需求项", "4", "3");
        added.setSortNo(1);
        when(taskItemMapper.selectList(any())).thenReturn(
                Collections.singletonList(old),
                Arrays.asList(old, added));
        when(taskMapper.updateById(any())).thenReturn(1);
        when(taskQueryService.detail("t1")).thenReturn(new TaskVO());

        taskWriteService.appendItems("t1", Collections.singletonList(item("新增需求项", "4", "3", null, null)));

        ArgumentCaptor<TaskItemEntity> itemCaptor = ArgumentCaptor.forClass(TaskItemEntity.class);
        verify(taskItemMapper).insert(itemCaptor.capture());
        TaskItemEntity savedItem = itemCaptor.getValue();
        assertEquals("新增需求项", savedItem.getItemName());
        assertEquals("t1", savedItem.getTaskId());
        assertEquals(Integer.valueOf(1), savedItem.getSortNo(), "排序号接在已有需求项之后");

        ArgumentCaptor<TaskEntity> taskCaptor = ArgumentCaptor.forClass(TaskEntity.class);
        verify(taskMapper).updateById(taskCaptor.capture());
        TaskEntity updated = taskCaptor.getValue();
        assertEquals(0, new BigDecimal("9").compareTo(updated.getWorkload()));
        assertEquals(0, new BigDecimal("5").compareTo(updated.getFuncWorkload()));
        assertEquals(Integer.valueOf(3), updated.getVersion());
    }

    @Test
    @DisplayName("追加需求项：与已有需求项同名 → 1001「需求项名称已存在」，不写入")
    void shouldRejectDuplicateItemNameOnAppend() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        when(taskMapper.selectById("t1")).thenReturn(existing);
        when(taskItemMapper.selectList(any())).thenReturn(Collections.singletonList(
                existingItem("i1", "已有需求项", "5", "2")));

        BizException ex = assertThrows(BizException.class,
                () -> taskWriteService.appendItems("t1", Collections.singletonList(item("已有需求项", "4", "3", null, null))));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("需求项名称已存在"), ex.getMessage());
        verify(taskItemMapper, never()).insert(any());
    }

    @Test
    @DisplayName("追加需求项：任务不存在 → 1004")
    void shouldRejectAppendForMissingTask() {
        when(taskMapper.selectById("t-missing")).thenReturn(null);

        BizException ex = assertThrows(BizException.class,
                () -> taskWriteService.appendItems("t-missing", Collections.singletonList(item("新需求项", "1", null, null, null))));
        assertEquals(ErrorCode.NOT_FOUND.getCode(), ex.getCode());
        verify(taskItemMapper, never()).insert(any());
    }

    // ---------------------------------------------------------------- batchDelete

    @Test
    @DisplayName("批量删除：存在的任务逻辑删除（不再改名），需求项同步逻辑删除，不存在的按幂等成功计数")
    void shouldBatchDeleteTasks() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskName("任务一");
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(existing));

        BatchResultVO result = taskWriteService.batchDelete(Arrays.asList("t1", "t2"));

        assertEquals(Integer.valueOf(2), result.getSuccessCount(), "不存在的 ID 也按幂等成功计入");
        assertEquals(Integer.valueOf(0), result.getFailedCount());
        verify(taskMemberMapper, times(1)).delete(any());
        verify(taskItemMapper, times(1)).delete(any());
        verify(taskMapper, times(1)).update(isNull(), any());
    }

    @Test
    @DisplayName("批量删除：空 ID 列表或超过 200 条 → 1001")
    void shouldRejectInvalidBatchDeleteIds() {
        BizException empty = assertThrows(BizException.class,
                () -> taskWriteService.batchDelete(Collections.emptyList()));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), empty.getCode());

        List<String> tooMany = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            tooMany.add("t" + i);
        }
        BizException over = assertThrows(BizException.class, () -> taskWriteService.batchDelete(tooMany));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), over.getCode());
        assertTrue(over.getMessage().contains("200"), over.getMessage());
    }

    // ---------------------------------------------------------------- batchUpdate

    @Test
    @DisplayName("批量编辑：不存在的任务记失败明细，其余成功并一次批量更新")
    void shouldBatchUpdateTasksWithPartialFailure() {
        TaskEntity existing = new TaskEntity();
        existing.setId("t1");
        existing.setTaskName("任务一");
        when(taskMapper.selectList(any())).thenReturn(Collections.singletonList(existing));

        TaskBatchUpdateDTO dto = new TaskBatchUpdateDTO();
        dto.setTaskIds(Arrays.asList("t1", "t2"));
        dto.setPriority(1);
        dto.setTaskCategory("版本任务");

        BatchResultVO result = taskWriteService.batchUpdate(dto);

        assertEquals(Integer.valueOf(1), result.getSuccessCount());
        assertEquals(Integer.valueOf(1), result.getFailedCount());
        BatchFailureVO failure = result.getFailed().get(0);
        assertEquals("t2", failure.getId());
        assertEquals(ErrorCode.NOT_FOUND.getCode(), failure.getCode());
        verify(taskMapper, times(1)).update(isNull(), any());
    }

    @Test
    @DisplayName("批量编辑：未选择任何字段 → 1001「请至少选择一个要修改的字段」")
    void shouldRejectBatchUpdateWithoutFields() {
        TaskBatchUpdateDTO dto = new TaskBatchUpdateDTO();
        dto.setTaskIds(Collections.singletonList("t1"));

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.batchUpdate(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("请至少选择一个要修改的字段", ex.getMessage());
        verify(taskMapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("批量编辑：优先级非法 → 1001")
    void shouldRejectInvalidPriorityInBatchUpdate() {
        TaskBatchUpdateDTO dto = new TaskBatchUpdateDTO();
        dto.setTaskIds(Collections.singletonList("t1"));
        dto.setPriority(9);

        BizException ex = assertThrows(BizException.class, () -> taskWriteService.batchUpdate(dto));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("优先级"), ex.getMessage());
    }
}
