package com.team.capacity.person;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.dto.PersonListQueryDTO;
import com.team.capacity.person.entity.PersonEntity;
import com.team.capacity.person.mapper.PersonMapper;
import com.team.capacity.person.service.impl.PersonQueryServiceImpl;
import com.team.capacity.person.vo.CapacityPersonVO;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.person.vo.PersonStatsVO;
import com.team.capacity.person.vo.PersonVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 人员查询单测：对应 TC-PM-001~005、TC-PM-020，重点覆盖分页护栏、统计口径与批量 IN 分批。
 */
@SuppressWarnings({"unchecked", "rawtypes"})
@ExtendWith(MockitoExtension.class)
@DisplayName("M-01 人员查询")
class PersonQueryServiceImplTest extends PersonTestSupport {

    @Mock
    private PersonMapper personMapper;

    @InjectMocks
    private PersonQueryServiceImpl personQueryService;

    @Test
    @DisplayName("TC-PM-001 列表默认第 1 页 20 行，文案由后端生成")
    void shouldUseDefaultPaging() {
        PersonEntity row = person("1900000000000000001", "张伟", 1, 1, 1);
        row.setUpdatedAt(LocalDateTime.of(2026, 1, 5, 9, 0, 0));
        stubSelectPage(Arrays.asList(row), 1L);

        PageResult<PersonVO> result = personQueryService.list(new PersonListQueryDTO());

        assertEquals(1, result.getPageNo());
        assertEquals(20, result.getPageSize());
        assertEquals(1L, result.getTotal());
        assertEquals(1, result.getList().size());
        PersonVO vo = result.getList().get(0);
        assertEquals("张伟", vo.getPersonName());
        assertEquals("自有", vo.getPersonTypeDesc());
        assertEquals("在岗", vo.getStatusDesc());
        assertEquals("2026-01-05 09:00:00", vo.getUpdatedAt());
    }

    @Test
    @DisplayName("TC-PM-002 pageSize 超过 100 直接拒绝，不做静默截断")
    void shouldRejectPageSizeOverLimit() {
        PersonListQueryDTO query = new PersonListQueryDTO();
        query.setPageSize(101);

        BizException ex = assertThrows(BizException.class, () -> personQueryService.list(query));

        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("分页参数不合法", ex.getMessage());
    }

    @Test
    @DisplayName("TC-PM-003 pageNo 小于 1 拒绝，避免负数偏移")
    void shouldRejectNonPositivePageNo() {
        PersonListQueryDTO query = new PersonListQueryDTO();
        query.setPageNo(0);

        BizException ex = assertThrows(BizException.class, () -> personQueryService.list(query));

        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("TC-PM-004 排序字段不在白名单时拒绝，禁止拼接列名")
    void shouldRejectSortFieldOutsideWhitelist() {
        PersonListQueryDTO query = new PersonListQueryDTO();
        query.setSortBy("id; drop table team_person");

        BizException ex = assertThrows(BizException.class, () -> personQueryService.list(query));

        assertEquals("排序字段不合法", ex.getMessage());
    }

    @Test
    @DisplayName("TC-PM-005 排序方向非 asc/desc 时拒绝")
    void shouldRejectIllegalSortOrder() {
        PersonListQueryDTO query = new PersonListQueryDTO();
        query.setSortOrder("down");

        BizException ex = assertThrows(BizException.class, () -> personQueryService.list(query));

        assertEquals("排序方向不合法", ex.getMessage());
    }

    @Test
    @DisplayName("TC-PM-006 统计口径：离场不计、capacity_flag=0 不计")
    void shouldCountStatsByStatusAndCapacityFlag() {
        when(personMapper.selectList(any())).thenReturn(Arrays.asList(
                person("1", "张伟", 1, 1, 1),
                person("2", "李娜", 1, 1, 1),
                person("3", "王芳", 1, 1, 0),
                person("4", "赵敏", 1, 2, 1),
                person("5", "孙磊", 2, 1, 1),
                person("6", "周杰", 2, 1, 1)));

        PersonStatsVO stats = personQueryService.stats();

        assertEquals(3, stats.getActiveOwnCount(), "在岗自有：张伟、李娜、王芳（王芳只是在岗但不计产能）");
        assertEquals(2, stats.getActiveOutsourceCount(), "在岗外援：孙磊、周杰");
        assertEquals(4, stats.getCapacityCount(), "在岗且计产能：排除王芳与离场赵敏");
    }

    @Test
    @DisplayName("TC-PM-007 无人员时三项统计均为 0，不返回 null")
    void shouldReturnZeroWhenNoPerson() {
        when(personMapper.selectList(any())).thenReturn(new ArrayList<>());

        PersonStatsVO stats = personQueryService.stats();

        assertEquals(0, stats.getActiveOwnCount());
        assertEquals(0, stats.getActiveOutsourceCount());
        assertEquals(0, stats.getCapacityCount());
    }

    @Test
    @DisplayName("TC-PM-008 countCapacityPersons 复用统计口径，不另写 count")
    void shouldReuseStatsForCapacityCount() {
        when(personMapper.selectList(any())).thenReturn(Arrays.asList(
                person("1", "张伟", 1, 1, 1),
                person("2", "王芳", 1, 1, 0)));

        assertEquals(1, personQueryService.countCapacityPersons());
    }

    @Test
    @DisplayName("TC-PM-009 按 ID 取详情：不存在返回 null，不抛 1005")
    void shouldReturnNullWhenPersonMissing() {
        when(personMapper.selectById("404")).thenReturn(null);

        assertNull(personQueryService.getById("404"));
        assertNull(personQueryService.getById("  "));
    }

    @Test
    @DisplayName("TC-PM-010 批量取名按 500 一批分批，1200 个去重 ID 共 3 次查询")
    void shouldBatchIdsByFiveHundred() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 1200; i++) {
            ids.add("19" + String.format("%017d", i));
        }
        when(personMapper.selectBatchIds(any(Collection.class))).thenReturn(new ArrayList<>());

        personQueryService.mapByIds(ids);

        ArgumentCaptor<Collection> captor = ArgumentCaptor.forClass(Collection.class);
        verify(personMapper, times(3)).selectBatchIds(captor.capture());
        List<Collection> batches = captor.getAllValues();
        assertEquals(500, batches.get(0).size());
        assertEquals(500, batches.get(1).size());
        assertEquals(200, batches.get(2).size());
    }

    @Test
    @DisplayName("TC-PM-011 批量取名：空入参与全空 ID 均返回空 Map 且不查库")
    void shouldSkipQueryWhenIdsBlank() {
        assertTrue(personQueryService.mapByIds(null).isEmpty());
        assertTrue(personQueryService.mapByIds(new ArrayList<>()).isEmpty());
        assertTrue(personQueryService.mapByIds(Arrays.asList("", "  ", null)).isEmpty());

        verify(personMapper, times(0)).selectBatchIds(any(Collection.class));
    }

    @Test
    @DisplayName("TC-PM-012 批量取名结果以 personId 为键，重复 ID 只查一次")
    void shouldMapByIdAndDeduplicate() {
        PersonEntity row = person("1900000000000000001", "张伟", 1, 1, 1);
        when(personMapper.selectBatchIds(any(Collection.class))).thenReturn(Arrays.asList(row));

        Map<String, PersonBriefVO> map = personQueryService.mapByIds(
                Arrays.asList("1900000000000000001", "1900000000000000001"));

        assertEquals(1, map.size());
        assertEquals("张伟", map.get("1900000000000000001").getPersonName());
    }

    @Test
    @DisplayName("TC-PM-013 在岗下拉只回三个字段，供登录页与任务表单复用")
    void shouldListActiveBrief() {
        when(personMapper.selectList(any())).thenReturn(Arrays.asList(
                person("1900000000000000001", "张伟", 1, 1, 1),
                person("1900000000000000005", "孙磊", 2, 1, 1)));

        List<PersonBriefVO> list = personQueryService.listActiveBrief();

        assertEquals(2, list.size());
        assertEquals("张伟", list.get(0).getPersonName());
        assertEquals(1, list.get(0).getStatus());
        assertNotNull(list.get(0).getPersonId());
    }

    @Test
    @DisplayName("TC-PM-014 计产能人员列表带类型文案，供 M-03 负载表直接用")
    void shouldListCapacityPersonsWithTypeDesc() {
        when(personMapper.selectList(any())).thenReturn(Arrays.asList(
                person("1900000000000000001", "张伟", 1, 1, 1),
                person("1900000000000000005", "孙磊", 2, 1, 1)));

        List<CapacityPersonVO> list = personQueryService.listCapacityPersons();

        assertEquals(2, list.size());
        assertEquals("张伟", list.get(0).getPersonName());
        assertEquals("自有", list.get(0).getPersonTypeDesc());
        assertEquals("外援", list.get(1).getPersonTypeDesc());
    }

    @Test
    @DisplayName("TC-PM-015 计产能人员为空时返回空列表而非 null，调用方无需判空")
    void shouldReturnEmptyCapacityPersons() {
        when(personMapper.selectList(any())).thenReturn(new ArrayList<>());

        List<CapacityPersonVO> list = personQueryService.listCapacityPersons();

        assertNotNull(list);
        assertTrue(list.isEmpty());
    }

    @Test
    @DisplayName("TC-PM-016 在岗自有人员下拉在 SQL 层同时过滤在岗与自有类型")
    void shouldListActiveSelfBriefWithTypeFilter() {
        when(personMapper.selectList(any())).thenReturn(Arrays.asList(
                person("1900000000000000001", "张伟", 1, 1, 1)));

        List<PersonBriefVO> list = personQueryService.listActiveSelfBrief();

        assertEquals(1, list.size());
        assertEquals("张伟", list.get(0).getPersonName());
        ArgumentCaptor<LambdaQueryWrapper> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(personMapper).selectList(captor.capture());
        String sqlSegment = captor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("status ="), sqlSegment);
        assertTrue(sqlSegment.contains("person_type ="), sqlSegment);
        Map<String, Object> params = captor.getValue().getParamNameValuePairs();
        assertEquals(2, params.size());
        assertTrue(params.values().stream().allMatch(v -> Integer.valueOf(1).equals(v)), params.toString());
    }

    private void stubSelectPage(List<PersonEntity> rows, long total) {
        Page<PersonEntity> page = new Page<>(1, 20);
        page.setRecords(rows);
        page.setTotal(total);
        when(personMapper.selectPage(any(Page.class), any())).thenReturn(page);
    }

    private PersonEntity person(String id, String name, int type, int status, int capacityFlag) {
        PersonEntity entity = new PersonEntity();
        entity.setId(id);
        entity.setPersonName(name);
        entity.setPersonType(type);
        entity.setStatus(status);
        entity.setCapacityFlag(capacityFlag);
        entity.setCreatedAt(LocalDateTime.of(2026, 1, 5, 9, 0, 0));
        entity.setUpdatedAt(LocalDateTime.of(2026, 1, 5, 9, 0, 0));
        return entity;
    }
}
