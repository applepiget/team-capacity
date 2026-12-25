package com.team.capacity.config;

import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.config.domain.SettingSnapshot;
import com.team.capacity.config.dto.SettingSaveDTO;
import com.team.capacity.config.entity.SettingEntity;
import com.team.capacity.config.mapper.SettingMapper;
import com.team.capacity.config.service.impl.SettingWriteServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 配置写服务单测：对应方案 U-10~U-13 与 AC-1 / AC-2 / AC-3。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("M-04 配置写入")
class SettingWriteServiceImplTest {

    @Mock
    private SettingMapper settingMapper;

    @InjectMocks
    private SettingWriteServiceImpl settingWriteService;

    private static SettingEntity existingRow() {
        SettingEntity entity = new SettingEntity();
        entity.setId(1);
        entity.setSaturationFactor(new BigDecimal("1.20"));
        entity.setOnlineExcluded(1);
        entity.setNearDays(7);
        entity.setCreatedAt(LocalDateTime.of(2026, 12, 7, 10, 0));
        entity.setUpdatedAt(LocalDateTime.of(2026, 12, 7, 10, 0));
        entity.setCreatedBy("system");
        entity.setUpdatedBy("system");
        return entity;
    }

    private static SettingSaveDTO saveDTO(String factor, Integer onlineExcluded, Integer nearDays) {
        SettingSaveDTO dto = new SettingSaveDTO();
        dto.setSaturationFactor(factor == null ? null : new BigDecimal(factor));
        dto.setOnlineExcluded(onlineExcluded);
        dto.setNearDays(nearDays);
        return dto;
    }

    @Test
    @DisplayName("U-10 库中无配置行 → 按默认值 1.20 / 1 / 7 插入并返回（AC-1 懒初始化）")
    void shouldInitializeDefaultRowWhenAbsent() {
        when(settingMapper.selectById(1)).thenReturn(null);

        SettingSnapshot snapshot = settingWriteService.ensureInitialized();

        ArgumentCaptor<SettingEntity> captor = ArgumentCaptor.forClass(SettingEntity.class);
        verify(settingMapper).insert(captor.capture());
        SettingEntity inserted = captor.getValue();
        assertEquals(1, inserted.getId());
        assertEquals(new BigDecimal("1.20"), inserted.getSaturationFactor());
        assertEquals(1, inserted.getOnlineExcluded());
        assertEquals(7, inserted.getNearDays());
        assertNotNull(inserted.getCreatedBy());

        assertEquals(new BigDecimal("1.20"), snapshot.getSaturationFactor());
        assertEquals(1, snapshot.getOnlineExcluded());
        assertEquals(7, snapshot.getNearDays());
    }

    @Test
    @DisplayName("U-10b 库中已有配置行 → 不插不改，直接返回（避免覆盖系统管理员保存的值）")
    void shouldNotTouchExistingRow() {
        when(settingMapper.selectById(1)).thenReturn(existingRow());

        SettingSnapshot snapshot = settingWriteService.ensureInitialized();

        verify(settingMapper, never()).insert(any());
        verify(settingMapper, never()).updateById(any());
        assertEquals(new BigDecimal("1.20"), snapshot.getSaturationFactor());
    }

    @Test
    @DisplayName("U-11 并发初始化撞主键 → 吞掉后重查，不向外抛")
    void shouldSwallowDuplicateKeyAndReload() {
        SettingEntity row = existingRow();
        row.setSaturationFactor(new BigDecimal("1.50"));
        when(settingMapper.selectById(1)).thenReturn(null, row);
        when(settingMapper.insert(any())).thenThrow(new DuplicateKeyException("uk_setting_pk"));

        SettingSnapshot snapshot = settingWriteService.ensureInitialized();

        verify(settingMapper).insert(any());
        verify(settingMapper, times(2)).selectById(1);
        assertEquals(new BigDecimal("1.50"), snapshot.getSaturationFactor());
    }

    @Test
    @DisplayName("U-12 保存系数 1.234 → 1001「最多两位小数」，不写库")
    void shouldRejectFactorWithTooManyScales() {
        BizException e = assertThrows(BizException.class,
                () -> settingWriteService.save(saveDTO("1.234", 1, 7)));
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), e.getCode());
        verify(settingMapper, never()).updateById(any());
        verify(settingMapper, never()).insert(any());
    }

    @Test
    @DisplayName("U-12b 保存系数 0.49 / 3.01 → 1001，不写库（AC-3）")
    void shouldRejectFactorOutOfRange() {
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> settingWriteService.save(saveDTO("0.49", 1, 7))).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> settingWriteService.save(saveDTO("3.01", 1, 7))).getCode());
        verify(settingMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("U-13 临近天数 0 / 31、开关值 2 → 1001")
    void shouldRejectInvalidNearDaysAndFlag() {
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> settingWriteService.save(saveDTO("1.20", 1, 0))).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> settingWriteService.save(saveDTO("1.20", 1, 31))).getCode());
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> settingWriteService.save(saveDTO("1.20", 2, 7))).getCode());
        verify(settingMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("U-13b 缺字段（null）→ 1001，不用默认值悄悄补上")
    void shouldRejectMissingField() {
        assertEquals(ErrorCode.PARAM_INVALID.getCode(), assertThrows(BizException.class,
                () -> settingWriteService.save(saveDTO(null, 1, 7))).getCode());
        verify(settingMapper, never()).updateById(any());
    }

    @Test
    @DisplayName("AC-2 保存系数 1.50 → 落库两位小数、返回最新值、保留 createdBy")
    void shouldSaveFactorAndReturnLatest() {
        when(settingMapper.selectById(1)).thenReturn(existingRow());

        SettingSnapshot snapshot = settingWriteService.save(saveDTO("1.5", 0, 3));

        ArgumentCaptor<SettingEntity> captor = ArgumentCaptor.forClass(SettingEntity.class);
        verify(settingMapper).updateById(captor.capture());
        SettingEntity updated = captor.getValue();
        assertEquals(new BigDecimal("1.50"), updated.getSaturationFactor());
        assertEquals(0, updated.getOnlineExcluded());
        assertEquals(3, updated.getNearDays());
        // 未登录时审计人兜底为 system
        assertEquals("system", updated.getUpdatedBy());
        assertNotNull(updated.getUpdatedAt());
        // 创建信息不被保存动作改写
        assertEquals("system", updated.getCreatedBy());

        assertEquals(new BigDecimal("1.50"), snapshot.getSaturationFactor());
        assertEquals("system", snapshot.getUpdatedBy());
    }

    @Test
    @DisplayName("U-13c 首次保存（库中无行）→ 先懒初始化再写入，不报 1005")
    void shouldInitializeBeforeFirstSave() {
        // 第一次 selectById 由 ensureInitialized 发起（无行 → 插默认行），
        // 第二次是 save 读回该行再覆盖成 1.50。
        when(settingMapper.selectById(1)).thenReturn(null, existingRow());

        SettingSnapshot snapshot = settingWriteService.save(saveDTO("1.50", 0, 5));

        verify(settingMapper).insert(any());
        ArgumentCaptor<SettingEntity> captor = ArgumentCaptor.forClass(SettingEntity.class);
        verify(settingMapper).updateById(captor.capture());
        assertEquals(new BigDecimal("1.50"), captor.getValue().getSaturationFactor());
        assertEquals(new BigDecimal("1.50"), snapshot.getSaturationFactor());
    }

    @Test
    @DisplayName("U-13d 初始化后仍读不到行（极端并发删除）→ 5001，不返回伪造默认值")
    void shouldFailWhenRowStillMissingAfterInit() {
        when(settingMapper.selectById(1)).thenReturn(null, null);

        BizException e = assertThrows(BizException.class,
                () -> settingWriteService.save(saveDTO("1.50", 1, 7)));
        assertEquals(ErrorCode.SYSTEM_ERROR.getCode(), e.getCode());
        verify(settingMapper, never()).updateById(any());
    }
}
