package com.team.capacity.line.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import com.team.capacity.line.dto.LineCreateDTO;
import com.team.capacity.line.dto.LineIdDTO;
import com.team.capacity.line.dto.LineUpdateDTO;
import com.team.capacity.line.entity.LineEntity;
import com.team.capacity.line.mapper.LineMapper;
import com.team.capacity.line.service.LineManageService;
import com.team.capacity.line.support.LineAccessSupport;
import com.team.capacity.line.vo.LineCreateVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 条线维护实现（单表、无 JOIN、名称唯一约束兜底并发）。
 */
@Slf4j
@Service
public class LineManageServiceImpl implements LineManageService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 新建维度的排序号步长 */
    private static final int SORT_STEP = 10;

    private final LineMapper lineMapper;

    private final LineAccessSupport accessSupport;

    public LineManageServiceImpl(LineMapper lineMapper, LineAccessSupport accessSupport) {
        this.lineMapper = lineMapper;
        this.accessSupport = accessSupport;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LineCreateVO create(LineCreateDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        accessSupport.requireManager(user);
        String name = normalizeName(dto.getLineName());
        String description = normalizeDescription(dto.getDescription());
        String leaderId = accessSupport.normalizeLeader(dto.getLeaderPersonId());
        ensureNameFree(name, null);

        int maxSort = 0;
        List<LineEntity> lines = lineMapper.selectList(Wrappers.<LineEntity>lambdaQuery()
                .select(LineEntity::getSortNo));
        for (LineEntity row : lines) {
            if (row.getSortNo() != null && row.getSortNo() > maxSort) {
                maxSort = row.getSortNo();
            }
        }
        LocalDateTime now = LocalDateTime.now();
        LineEntity entity = new LineEntity();
        entity.setId(IdGenerator.nextId());
        entity.setLineName(name);
        entity.setActiveName(name);
        entity.setLeaderPersonId(leaderId);
        entity.setDescription(description);
        entity.setIsDeleted(0);
        entity.setDeletedAt(null);
        entity.setSortNo(maxSort + SORT_STEP);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setCreatedBy(user.getUserId());
        entity.setUpdatedBy(user.getUserId());
        try {
            lineMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.DUPLICATE, "条线名称已存在");
        }
        log.info("新建条线 lineId={} name={} leader={} operator={}", entity.getId(), name, leaderId, user.getUserId());
        LineCreateVO vo = new LineCreateVO();
        vo.setLineId(entity.getId());
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(LineUpdateDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        accessSupport.requireManager(user);
        String lineId = dto.getLineId() == null ? null : dto.getLineId().trim();
        if (lineId == null || lineId.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请选择要编辑的条线");
        }
        LineEntity line = lineMapper.selectById(lineId);
        if (line == null || Integer.valueOf(1).equals(line.getIsDeleted())) {
            throw new BizException(ErrorCode.NOT_FOUND, "条线不存在或已删除");
        }
        String name = normalizeName(dto.getLineName());
        String description = normalizeDescription(dto.getDescription());
        String leaderId = accessSupport.normalizeLeader(dto.getLeaderPersonId());
        if (!name.equals(line.getLineName())) {
            ensureNameFree(name, lineId);
        }
        try {
            lineMapper.update(null, Wrappers.<LineEntity>lambdaUpdate()
                    .eq(LineEntity::getId, lineId)
                    .eq(LineEntity::getIsDeleted, 0)
                    .set(LineEntity::getLineName, name)
                    .set(LineEntity::getActiveName, name)
                    .set(LineEntity::getLeaderPersonId, leaderId)
                    .set(LineEntity::getDescription, description)
                    .set(LineEntity::getUpdatedAt, LocalDateTime.now())
                    .set(LineEntity::getUpdatedBy, user.getUserId()));
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.DUPLICATE, "条线名称已存在");
        }
        log.info("编辑条线 lineId={} name={} leader={} operator={}", lineId, name, leaderId, user.getUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(LineIdDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        accessSupport.requireManager(user);
        String lineId = dto.getLineId() == null ? null : dto.getLineId().trim();
        if (lineId == null || lineId.isEmpty()) {
            // 幂等：空 ID 与不存在/已删除的维度一样不产生副作用
            return;
        }
        LineEntity line = lineMapper.selectById(lineId);
        if (line == null || Integer.valueOf(1).equals(line.getIsDeleted())) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        lineMapper.update(null, Wrappers.<LineEntity>lambdaUpdate()
                .eq(LineEntity::getId, lineId)
                .eq(LineEntity::getIsDeleted, 0)
                .set(LineEntity::getIsDeleted, 1)
                .set(LineEntity::getActiveName, null)
                .set(LineEntity::getDeletedAt, now)
                .set(LineEntity::getUpdatedAt, now)
                .set(LineEntity::getUpdatedBy, user.getUserId()));
        log.info("逻辑删除条线 lineId={} name={} deletedAt={} operator={}",
                lineId, line.getLineName(), TIME_FMT.format(now), user.getUserId());
    }

    // ------------------------------------------------------------------ 内部方法

    private String normalizeName(String raw) {
        String name = raw == null ? null : raw.trim();
        if (name == null || name.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请输入条线名称");
        }
        if (name.length() > 30) {
            throw new BizException(ErrorCode.PARAM_INVALID, "条线名称不能超过 30 个字符");
        }
        return name;
    }

    private String normalizeDescription(String raw) {
        String description = raw == null ? null : raw.trim();
        if (description != null && description.isEmpty()) {
            return null;
        }
        if (description != null && description.length() > 200) {
            throw new BizException(ErrorCode.PARAM_INVALID, "条线说明不能超过 200 个字符");
        }
        return description;
    }

    private void ensureNameFree(String name, String excludeId) {
        Integer count = lineMapper.selectCount(Wrappers.<LineEntity>lambdaQuery()
                .eq(LineEntity::getActiveName, name)
                .ne(excludeId != null, LineEntity::getId, excludeId == null ? "" : excludeId));
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.DUPLICATE, "条线名称已存在");
        }
    }
}
