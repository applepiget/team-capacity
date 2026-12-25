package com.team.capacity.person.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.common.api.BatchResultVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import com.team.capacity.person.dto.PersonBatchUpdateDTO;
import com.team.capacity.person.dto.PersonCreateDTO;
import com.team.capacity.person.dto.PersonUpdateDTO;
import com.team.capacity.person.entity.PersonEntity;
import com.team.capacity.person.enums.FlagEnum;
import com.team.capacity.person.enums.PersonStatusEnum;
import com.team.capacity.person.enums.PersonTypeEnum;
import com.team.capacity.person.mapper.PersonMapper;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.service.PersonWriteService;
import com.team.capacity.person.support.PersonReferenceChecker;
import com.team.capacity.person.vo.PersonVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 人员写实现：单表写入，唯一键兜底并发冲突，删除前经端口校验任务引用。
 */
@Slf4j
@Service
public class PersonWriteServiceImpl implements PersonWriteService {

    /** 姓名最大长度 */
    private static final int NAME_MAX_LENGTH = 50;

    /** 备注最大长度 */
    private static final int REMARK_MAX_LENGTH = 200;

    /** 唯一性预检查询只取一行 */
    private static final String LIMIT_ONE = "LIMIT 1";

    /** 批量操作单次 ID 数量上限 */
    private static final int BATCH_MAX_SIZE = 200;

    private final PersonMapper personMapper;

    private final PersonQueryService personQueryService;

    private final PersonReferenceChecker personReferenceChecker;

    public PersonWriteServiceImpl(PersonMapper personMapper,
                                  PersonQueryService personQueryService,
                                  PersonReferenceChecker personReferenceChecker) {
        this.personMapper = personMapper;
        this.personQueryService = personQueryService;
        this.personReferenceChecker = personReferenceChecker;
    }

    @Override
    public PersonVO create(PersonCreateDTO createDTO) {
        PersonTypeEnum type = PersonTypeEnum.fromValue(createDTO.getPersonType());
        PersonStatusEnum status = createDTO.getStatus() == null
                ? PersonStatusEnum.ON_DUTY : PersonStatusEnum.fromValue(createDTO.getStatus());
        FlagEnum capacityFlag = createDTO.getCapacityFlag() == null
                ? FlagEnum.YES : FlagEnum.fromValue(createDTO.getCapacityFlag());
        String personName = normalizeName(createDTO.getPersonName());
        String remark = normalizeRemark(createDTO.getRemark());
        ensureNameAvailable(personName, null);

        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        PersonEntity entity = new PersonEntity();
        entity.setId(IdGenerator.nextId());
        entity.setPersonName(personName);
        entity.setPersonType(type.getCode());
        entity.setStatus(status.getCode());
        entity.setCapacityFlag(capacityFlag.getCode());
        entity.setRemark(remark);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setCreatedBy(operator);
        entity.setUpdatedBy(operator);
        try {
            personMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            // 并发插入同名时由唯一键兜底
            throw new BizException(ErrorCode.DUPLICATE, "人员姓名已存在");
        }
        log.info("新增人员，operator={}, personId={}, personName={}, personType={}",
                operator, entity.getId(), personName, type.getCode());
        return personQueryService.getById(entity.getId());
    }

    @Override
    public PersonVO update(PersonUpdateDTO updateDTO) {
        PersonTypeEnum type = PersonTypeEnum.fromValue(updateDTO.getPersonType());
        PersonStatusEnum status = PersonStatusEnum.fromValue(updateDTO.getStatus());
        FlagEnum capacityFlag = FlagEnum.fromValue(updateDTO.getCapacityFlag());
        String personName = normalizeName(updateDTO.getPersonName());
        String remark = normalizeRemark(updateDTO.getRemark());

        PersonEntity existing = personMapper.selectById(updateDTO.getPersonId());
        if (existing == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "人员不存在，请刷新");
        }
        ensureNameAvailable(personName, existing.getId());

        existing.setPersonName(personName);
        existing.setPersonType(type.getCode());
        existing.setStatus(status.getCode());
        existing.setCapacityFlag(capacityFlag.getCode());
        existing.setRemark(remark);
        existing.setUpdatedAt(LocalDateTime.now());
        existing.setUpdatedBy(AuthContext.currentUserId());
        try {
            personMapper.updateById(existing);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.DUPLICATE, "人员姓名已存在");
        }
        log.info("编辑人员，operator={}, personId={}, status={}, capacityFlag={}",
                AuthContext.currentUserId(), existing.getId(), status.getCode(), capacityFlag.getCode());
        return personQueryService.getById(existing.getId());
    }

    @Override
    public void delete(String personId) {
        PersonEntity existing = personMapper.selectById(personId);
        if (existing == null) {
            // 幂等：目标已不存在视为删除成功，不返回 1005
            log.info("删除人员幂等命中，personId={}", personId);
            return;
        }
        if (personReferenceChecker.hasTaskReference(personId)) {
            log.warn("删除人员被拒（存在任务关联），personId={}", personId);
            throw new BizException(ErrorCode.REFERENCED, "该人员存在关联任务，不可删除，请置为「离场」");
        }
        personMapper.deleteById(personId);
        log.info("删除人员，operator={}, personId={}, personName={}",
                AuthContext.currentUserId(), personId, existing.getPersonName());
    }

    @Override
    public BatchResultVO batchDelete(List<String> personIds) {
        List<String> ids = normalizeIds(personIds, "人员ID不能为空");
        BatchResultVO result = new BatchResultVO();
        for (String personId : ids) {
            PersonEntity existing = personMapper.selectById(personId);
            if (existing == null) {
                // 幂等：目标已不存在视为删除成功
                result.addSuccess();
                continue;
            }
            if (personReferenceChecker.hasTaskReference(personId)) {
                result.addFailure(personId, existing.getPersonName(), ErrorCode.REFERENCED.getCode(),
                        "该人员存在关联任务，不可删除，请置为「离场」");
                continue;
            }
            personMapper.deleteById(personId);
            log.info("批量删除人员，operator={}, personId={}, personName={}",
                    AuthContext.currentUserId(), personId, existing.getPersonName());
            result.addSuccess();
        }
        return result;
    }

    @Override
    public BatchResultVO batchUpdate(PersonBatchUpdateDTO dto) {
        List<String> ids = normalizeIds(dto.getPersonIds(), "人员ID不能为空");
        if (dto.getPersonType() == null && dto.getStatus() == null && dto.getCapacityFlag() == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请至少选择一个要修改的字段");
        }
        Integer personType = dto.getPersonType() == null
                ? null : PersonTypeEnum.fromValue(dto.getPersonType()).getCode();
        Integer status = dto.getStatus() == null
                ? null : PersonStatusEnum.fromValue(dto.getStatus()).getCode();
        Integer capacityFlag = dto.getCapacityFlag() == null
                ? null : FlagEnum.fromValue(dto.getCapacityFlag()).getCode();

        List<PersonEntity> existing = personMapper.selectList(Wrappers.<PersonEntity>lambdaQuery()
                .select(PersonEntity::getId, PersonEntity::getPersonName)
                .in(PersonEntity::getId, ids));
        Set<String> existingIds = existing.stream().map(PersonEntity::getId).collect(Collectors.toSet());

        BatchResultVO result = new BatchResultVO();
        for (String id : ids) {
            if (!existingIds.contains(id)) {
                result.addFailure(id, null, ErrorCode.NOT_FOUND.getCode(), "人员不存在，请刷新");
            }
        }
        if (existingIds.isEmpty()) {
            return result;
        }

        LambdaUpdateWrapper<PersonEntity> update = Wrappers.lambdaUpdate();
        update.in(PersonEntity::getId, existingIds);
        if (personType != null) {
            update.set(PersonEntity::getPersonType, personType);
        }
        if (status != null) {
            update.set(PersonEntity::getStatus, status);
        }
        if (capacityFlag != null) {
            update.set(PersonEntity::getCapacityFlag, capacityFlag);
        }
        update.set(PersonEntity::getUpdatedAt, LocalDateTime.now())
                .set(PersonEntity::getUpdatedBy, AuthContext.currentUserId());
        personMapper.update(null, update);
        result.addSuccess(existingIds.size());
        log.info("批量编辑人员：请求 {} 人，成功 {} 人，跳过不存在 {} 人，operator={}",
                ids.size(), existingIds.size(), result.getFailedCount(), AuthContext.currentUserId());
        return result;
    }

    /**
     * 批量入参 ID 去重、去空白与数量校验。
     *
     * @param rawIds   原始 ID 列表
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

    private void ensureNameAvailable(String personName, String excludePersonId) {
        LambdaQueryWrapper<PersonEntity> wrapper = Wrappers.<PersonEntity>lambdaQuery()
                .eq(PersonEntity::getPersonName, personName)
                .last(LIMIT_ONE);
        if (StrUtil.isNotBlank(excludePersonId)) {
            wrapper.ne(PersonEntity::getId, excludePersonId);
        }
        PersonEntity other = personMapper.selectOne(wrapper);
        if (other != null) {
            throw new BizException(ErrorCode.DUPLICATE, "人员姓名已存在");
        }
    }

    private String normalizeName(String rawName) {
        String personName = StrUtil.trim(rawName);
        if (StrUtil.isBlank(personName)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "人员姓名不能为空");
        }
        if (personName.length() > NAME_MAX_LENGTH) {
            throw new BizException(ErrorCode.PARAM_INVALID, "人员姓名不能超过50个字符");
        }
        return personName;
    }

    private String normalizeRemark(String rawRemark) {
        String remark = StrUtil.trim(rawRemark);
        if (StrUtil.isBlank(remark)) {
            return null;
        }
        if (remark.length() > REMARK_MAX_LENGTH) {
            throw new BizException(ErrorCode.PARAM_INVALID, "备注不能超过200个字符");
        }
        return remark;
    }
}
