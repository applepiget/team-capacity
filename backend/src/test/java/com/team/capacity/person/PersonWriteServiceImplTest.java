package com.team.capacity.person;

import com.team.capacity.common.api.BatchFailureVO;
import com.team.capacity.common.api.BatchResultVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.dto.PersonBatchUpdateDTO;
import com.team.capacity.person.dto.PersonCreateDTO;
import com.team.capacity.person.dto.PersonUpdateDTO;
import com.team.capacity.person.entity.PersonEntity;
import com.team.capacity.person.mapper.PersonMapper;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.service.impl.PersonWriteServiceImpl;
import com.team.capacity.person.support.PersonReferenceChecker;
import com.team.capacity.person.vo.PersonVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 人员写服务单测：对应 TC-PM-014~025，覆盖唯一键、默认值、幂等删除与引用校验。
 */
@SuppressWarnings({"unchecked", "rawtypes"})
@ExtendWith(MockitoExtension.class)
@DisplayName("M-01 人员写入")
class PersonWriteServiceImplTest extends PersonTestSupport {

    @Mock
    private PersonMapper personMapper;

    @Mock
    private PersonQueryService personQueryService;

    @Mock
    private PersonReferenceChecker personReferenceChecker;

    @InjectMocks
    private PersonWriteServiceImpl personWriteService;

    @Test
    @DisplayName("TC-PM-014 新增成功：主键由应用层生成，姓名 trim，审计字段落库")
    void shouldCreatePerson() {
        PersonCreateDTO dto = createDTO("  张伟  ", 1);
        when(personMapper.selectOne(any())).thenReturn(null);
        when(personQueryService.getById(anyString())).thenReturn(new PersonVO());

        PersonVO vo = personWriteService.create(dto);

        assertNotNull(vo);
        ArgumentCaptor<PersonEntity> captor = ArgumentCaptor.forClass(PersonEntity.class);
        verify(personMapper).insert(captor.capture());
        PersonEntity saved = captor.getValue();
        assertEquals("张伟", saved.getPersonName());
        assertTrue(saved.getId().matches("\\d{15,19}"), "雪花主键应为 15–19 位数字串");
        assertEquals(1, saved.getStatus(), "未传状态默认在岗");
        assertEquals(1, saved.getCapacityFlag(), "未传计产能默认开启");
        assertNull(saved.getRemark(), "空白备注归一为 null");
        assertEquals("system", saved.getCreatedBy(), "无登录上下文时审计兜底 system");
        assertNotNull(saved.getCreatedAt());
        assertEquals(saved.getCreatedAt(), saved.getUpdatedAt());
    }

    @Test
    @DisplayName("TC-PM-015 新增重名返回 1004，msg 直接可用")
    void shouldRejectDuplicateNameOnCreate() {
        PersonCreateDTO dto = createDTO("张伟", 1);
        when(personMapper.selectOne(any())).thenReturn(person("1900000000000000001", "张伟"));

        BizException ex = assertThrows(BizException.class, () -> personWriteService.create(dto));

        assertEquals(ErrorCode.DUPLICATE.getCode(), ex.getCode());
        assertEquals("人员姓名已存在", ex.getMessage());
        verify(personMapper, never()).insert(any());
    }

    @Test
    @DisplayName("TC-PM-016 并发下唯一键兜底：DuplicateKeyException 转 1004 而非 5001")
    void shouldTranslateDuplicateKeyException() {
        PersonCreateDTO dto = createDTO("李娜", 1);
        when(personMapper.selectOne(any())).thenReturn(null);
        when(personMapper.insert(any())).thenThrow(new DuplicateKeyException("uk_person_name"));

        BizException ex = assertThrows(BizException.class, () -> personWriteService.create(dto));

        assertEquals(ErrorCode.DUPLICATE.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("TC-PM-017 人员类型非法返回 1001")
    void shouldRejectIllegalPersonType() {
        PersonCreateDTO dto = createDTO("张三", 9);

        BizException ex = assertThrows(BizException.class, () -> personWriteService.create(dto));

        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("人员类型不合法", ex.getMessage());
    }

    @Test
    @DisplayName("TC-PM-018 姓名超长与纯空格返回 1001")
    void shouldRejectBlankOrTooLongName() {
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 51; i++) {
            longName.append("测");
        }
        PersonCreateDTO tooLong = createDTO(longName.toString(), 1);
        assertEquals(ErrorCode.PARAM_INVALID.getCode(),
                assertThrows(BizException.class, () -> personWriteService.create(tooLong)).getCode());

        PersonCreateDTO blank = createDTO("   ", 1);
        assertEquals("人员姓名不能为空",
                assertThrows(BizException.class, () -> personWriteService.create(blank)).getMessage());
    }

    @Test
    @DisplayName("TC-PM-019 编辑整体覆盖：改名通过唯一性校验，留空备注被清空")
    void shouldOverwriteOnUpdate() {
        PersonEntity existing = person("1900000000000000001", "张伟");
        when(personMapper.selectById("1900000000000000001")).thenReturn(existing);
        when(personMapper.selectOne(any())).thenReturn(null);
        when(personQueryService.getById("1900000000000000001")).thenReturn(new PersonVO());

        PersonUpdateDTO dto = new PersonUpdateDTO();
        dto.setPersonId("1900000000000000001");
        dto.setPersonName("张伟-改名");
        dto.setPersonType(2);
        dto.setStatus(2);
        dto.setCapacityFlag(1);
        dto.setRemark("  ");
        personWriteService.update(dto);

        ArgumentCaptor<PersonEntity> captor = ArgumentCaptor.forClass(PersonEntity.class);
        verify(personMapper).updateById(captor.capture());
        PersonEntity saved = captor.getValue();
        assertEquals("张伟-改名", saved.getPersonName());
        assertEquals(2, saved.getPersonType());
        assertEquals(2, saved.getStatus(), "置离场");
        assertNull(saved.getRemark(), "不传备注即清空");
    }

    @Test
    @DisplayName("TC-PM-020 编辑不存在的人员返回 1005，msg 提示刷新")
    void shouldRejectUpdateWhenMissing() {
        when(personMapper.selectById("404")).thenReturn(null);

        PersonUpdateDTO dto = new PersonUpdateDTO();
        dto.setPersonId("404");
        dto.setPersonName("张伟");
        dto.setPersonType(1);
        dto.setStatus(1);
        dto.setCapacityFlag(1);

        BizException ex = assertThrows(BizException.class, () -> personWriteService.update(dto));

        assertEquals(ErrorCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("人员不存在，请刷新", ex.getMessage());
        verify(personMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("TC-PM-021 改成他人已用姓名返回 1004")
    void shouldRejectDuplicateNameOnUpdate() {
        when(personMapper.selectById("1900000000000000001")).thenReturn(person("1900000000000000001", "张伟"));
        when(personMapper.selectOne(any())).thenReturn(person("1900000000000000002", "李娜"));

        PersonUpdateDTO dto = new PersonUpdateDTO();
        dto.setPersonId("1900000000000000001");
        dto.setPersonName("李娜");
        dto.setPersonType(1);
        dto.setStatus(1);
        dto.setCapacityFlag(1);

        BizException ex = assertThrows(BizException.class, () -> personWriteService.update(dto));

        assertEquals(ErrorCode.DUPLICATE.getCode(), ex.getCode());
    }

    @Test
    @DisplayName("TC-PM-022 删除不存在的人员按幂等成功处理，不返回 1005")
    void shouldBeIdempotentOnDelete() {
        when(personMapper.selectById("404")).thenReturn(null);

        personWriteService.delete("404");

        verify(personMapper, never()).deleteById(anyString());
        verify(personReferenceChecker, never()).hasTaskReference(anyString());
    }

    @Test
    @DisplayName("TC-PM-023 有任务关联的人员删除被拒 1006，并给出改置离场的引导")
    void shouldRejectDeleteWhenReferenced() {
        when(personMapper.selectById("1900000000000000001")).thenReturn(person("1900000000000000001", "张伟"));
        when(personReferenceChecker.hasTaskReference("1900000000000000001")).thenReturn(true);

        BizException ex = assertThrows(BizException.class,
                () -> personWriteService.delete("1900000000000000001"));

        assertEquals(ErrorCode.REFERENCED.getCode(), ex.getCode());
        assertEquals("该人员存在关联任务，不可删除，请置为「离场」", ex.getMessage());
        verify(personMapper, never()).deleteById(anyString());
    }

    @Test
    @DisplayName("TC-PM-024 无任务关联的人员物理删除")
    void shouldDeleteWhenNoReference() {
        when(personMapper.selectById("1900000000000000005")).thenReturn(person("1900000000000000005", "孙磊"));
        when(personReferenceChecker.hasTaskReference("1900000000000000005")).thenReturn(false);

        personWriteService.delete("1900000000000000005");

        verify(personMapper, times(1)).deleteById("1900000000000000005");
    }

    @Test
    @DisplayName("TC-PM-025 备注超长返回 1001，长度按字符数而非字节数")
    void shouldRejectTooLongRemark() {
        StringBuilder remark = new StringBuilder();
        for (int i = 0; i < 201; i++) {
            remark.append("备");
        }
        PersonCreateDTO dto = createDTO("张三", 1);
        dto.setRemark(remark.toString());

        BizException ex = assertThrows(BizException.class, () -> personWriteService.create(dto));

        assertEquals("备注不能超过200个字符", ex.getMessage());
    }

    // ---------------------------------------------------------------- 批量删除 / 批量编辑

    @Test
    @DisplayName("TC-PM-026 批量删除：被任务引用的人员记 1006 失败，其余继续删除，不存在按幂等成功")
    void shouldBatchDeletePersonsWithPartialFailure() {
        when(personMapper.selectById("p1")).thenReturn(person("p1", "张伟"));
        when(personMapper.selectById("p2")).thenReturn(person("p2", "李娜"));
        when(personMapper.selectById("p3")).thenReturn(null);
        when(personReferenceChecker.hasTaskReference("p1")).thenReturn(true);
        when(personReferenceChecker.hasTaskReference("p2")).thenReturn(false);

        BatchResultVO result = personWriteService.batchDelete(Arrays.asList("p1", "p2", "p3"));

        assertEquals(Integer.valueOf(2), result.getSuccessCount());
        assertEquals(Integer.valueOf(1), result.getFailedCount());
        BatchFailureVO failure = result.getFailed().get(0);
        assertEquals("p1", failure.getId());
        assertEquals("张伟", failure.getName());
        assertEquals(ErrorCode.REFERENCED.getCode(), failure.getCode());
        assertTrue(failure.getMsg().contains("离场"), failure.getMsg());
        verify(personMapper, never()).deleteById("p1");
        verify(personMapper, times(1)).deleteById("p2");
    }

    @Test
    @DisplayName("TC-PM-027 批量删除：空 ID 列表 → 1001")
    void shouldRejectEmptyBatchDelete() {
        BizException ex = assertThrows(BizException.class,
                () -> personWriteService.batchDelete(Collections.emptyList()));

        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("人员ID不能为空", ex.getMessage());
    }

    @Test
    @DisplayName("TC-PM-028 批量编辑：只改传入字段，不存在的 ID 记 1005 失败明细")
    void shouldBatchUpdatePersonsWithPartialFailure() {
        when(personMapper.selectList(any())).thenReturn(Collections.singletonList(person("p1", "张伟")));

        PersonBatchUpdateDTO dto = new PersonBatchUpdateDTO();
        dto.setPersonIds(Arrays.asList("p1", "p2"));
        dto.setStatus(1);

        BatchResultVO result = personWriteService.batchUpdate(dto);

        assertEquals(Integer.valueOf(1), result.getSuccessCount());
        assertEquals(Integer.valueOf(1), result.getFailedCount());
        assertEquals("p2", result.getFailed().get(0).getId());
        assertEquals(ErrorCode.NOT_FOUND.getCode(), result.getFailed().get(0).getCode());
        verify(personMapper, times(1)).update(isNull(), any());
    }

    @Test
    @DisplayName("TC-PM-029 批量编辑：未选择任何字段 → 1001")
    void shouldRejectBatchUpdateWithoutFields() {
        PersonBatchUpdateDTO dto = new PersonBatchUpdateDTO();
        dto.setPersonIds(Collections.singletonList("p1"));

        BizException ex = assertThrows(BizException.class, () -> personWriteService.batchUpdate(dto));

        assertEquals(ErrorCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("请至少选择一个要修改的字段", ex.getMessage());
    }

    private PersonCreateDTO createDTO(String name, int type) {
        PersonCreateDTO dto = new PersonCreateDTO();
        dto.setPersonName(name);
        dto.setPersonType(type);
        return dto;
    }

    private PersonEntity person(String id, String name) {
        PersonEntity entity = new PersonEntity();
        entity.setId(id);
        entity.setPersonName(name);
        entity.setPersonType(1);
        entity.setStatus(1);
        entity.setCapacityFlag(1);
        entity.setCreatedAt(LocalDateTime.of(2026, 1, 5, 9, 0, 0));
        entity.setUpdatedAt(LocalDateTime.of(2026, 1, 5, 9, 0, 0));
        return entity;
    }
}
