package com.team.capacity.person.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.converter.PersonConverter;
import com.team.capacity.person.dto.PersonListQueryDTO;
import com.team.capacity.person.entity.PersonEntity;
import com.team.capacity.person.enums.FlagEnum;
import com.team.capacity.person.enums.PersonStatusEnum;
import com.team.capacity.person.enums.PersonTypeEnum;
import com.team.capacity.person.mapper.PersonMapper;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.CapacityPersonVO;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.person.vo.PersonStatsVO;
import com.team.capacity.person.vo.PersonVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 人员查询实现：全部单表查询，跨表需求由调用方批量组装。
 */
@Slf4j
@Service
public class PersonQueryServiceImpl implements PersonQueryService {

    /** 默认页码 */
    private static final int DEFAULT_PAGE_NO = 1;

    /** 默认每页行数 */
    private static final int DEFAULT_PAGE_SIZE = 20;

    /** 单页上限，与接口契约一致 */
    private static final int MAX_PAGE_SIZE = 100;

    /** 批量 IN 的批大小，符合 00 §4.6 */
    private static final int BATCH_SIZE = 500;

    /** 单语句返回行数参考上限 */
    private static final int ROW_LIMIT = 1000;

    /** 排序白名单，禁止前端直传列名 */
    private static final Set<String> SORT_FIELDS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList("createdAt", "personName", "personType", "status")));

    /** 默认排序字段 */
    private static final String DEFAULT_SORT_FIELD = "createdAt";

    /** 升序标识 */
    private static final String ORDER_ASC = "asc";

    /** 降序标识 */
    private static final String ORDER_DESC = "desc";

    private final PersonMapper personMapper;

    public PersonQueryServiceImpl(PersonMapper personMapper) {
        this.personMapper = personMapper;
    }

    @Override
    public PageResult<PersonVO> list(PersonListQueryDTO query) {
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

        LambdaQueryWrapper<PersonEntity> wrapper = Wrappers.lambdaQuery();
        if (query.getPersonType() != null) {
            wrapper.eq(PersonEntity::getPersonType, PersonTypeEnum.fromValue(query.getPersonType()).getCode());
        }
        if (query.getStatus() != null) {
            wrapper.eq(PersonEntity::getStatus, PersonStatusEnum.fromValue(query.getStatus()).getCode());
        }
        String keyword = StrUtil.trim(query.getKeyword());
        if (StrUtil.isNotBlank(keyword)) {
            wrapper.like(PersonEntity::getPersonName, keyword);
        }
        switch (sortBy) {
            case "personName":
                applyOrder(wrapper, asc, PersonEntity::getPersonName);
                break;
            case "personType":
                applyOrder(wrapper, asc, PersonEntity::getPersonType);
                break;
            case "status":
                applyOrder(wrapper, asc, PersonEntity::getStatus);
                break;
            default:
                applyOrder(wrapper, asc, PersonEntity::getCreatedAt);
                break;
        }
        // 主键兜底排序，保证翻页稳定
        wrapper.orderByAsc(PersonEntity::getId);

        Page<PersonEntity> page = new Page<>(pageNo, pageSize);
        IPage<PersonEntity> pageResult = personMapper.selectPage(page, wrapper);
        List<PersonVO> list = pageResult.getRecords().stream()
                .map(PersonConverter::toVO)
                .collect(Collectors.toList());
        return new PageResult<>(list, pageResult.getTotal(), pageNo, pageSize);
    }

    @Override
    public PersonStatsVO stats() {
        // 只取三列，避免 count 聚合；人员表 3 年 ≤200 行，全量内存计数成本可忽略
        List<PersonEntity> rows = personMapper.selectList(Wrappers.<PersonEntity>lambdaQuery()
                .select(PersonEntity::getPersonType, PersonEntity::getStatus, PersonEntity::getCapacityFlag));
        if (rows.size() > ROW_LIMIT) {
            log.warn("人员统计单次取数超过 {} 行，当前 {} 行，需评估改为汇总表", ROW_LIMIT, rows.size());
        }
        int ownCount = 0;
        int outsourceCount = 0;
        int capacityCount = 0;
        for (PersonEntity row : rows) {
            if (!PersonStatusEnum.ON_DUTY.getCode().equals(row.getStatus())) {
                continue;
            }
            if (PersonTypeEnum.SELF.getCode().equals(row.getPersonType())) {
                ownCount++;
            } else if (PersonTypeEnum.OUTSOURCE.getCode().equals(row.getPersonType())) {
                outsourceCount++;
            }
            if (Integer.valueOf(1).equals(row.getCapacityFlag())) {
                capacityCount++;
            }
        }
        return new PersonStatsVO(ownCount, outsourceCount, capacityCount);
    }

    @Override
    public PersonVO getById(String personId) {
        if (StrUtil.isBlank(personId)) {
            return null;
        }
        PersonEntity entity = personMapper.selectById(personId);
        return entity == null ? null : PersonConverter.toVO(entity);
    }

    @Override
    public Map<String, PersonBriefVO> mapByIds(Collection<String> personIds) {
        if (CollUtil.isEmpty(personIds)) {
            return Collections.emptyMap();
        }
        Set<String> distinctIds = new LinkedHashSet<>();
        for (String personId : personIds) {
            if (StrUtil.isNotBlank(personId)) {
                distinctIds.add(personId);
            }
        }
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, PersonBriefVO> result = new HashMap<>(distinctIds.size());
        List<String> batch = new ArrayList<>(BATCH_SIZE);
        for (String personId : distinctIds) {
            batch.add(personId);
            if (batch.size() >= BATCH_SIZE) {
                loadBatch(batch, result);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            loadBatch(batch, result);
        }
        return result;
    }

    @Override
    public Map<String, PersonBriefVO> mapByNames(Collection<String> personNames) {
        if (CollUtil.isEmpty(personNames)) {
            return Collections.emptyMap();
        }
        Set<String> distinctNames = new LinkedHashSet<>();
        for (String name : personNames) {
            String trimmed = StrUtil.trim(name);
            if (StrUtil.isNotBlank(trimmed)) {
                distinctNames.add(trimmed);
            }
        }
        if (distinctNames.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, PersonBriefVO> result = new HashMap<>(distinctNames.size());
        List<String> batch = new ArrayList<>(BATCH_SIZE);
        for (String name : distinctNames) {
            batch.add(name);
            if (batch.size() >= BATCH_SIZE) {
                loadBatchByName(batch, result);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            loadBatchByName(batch, result);
        }
        return result;
    }

    @Override
    public List<PersonBriefVO> listActiveBrief() {
        List<PersonEntity> rows = personMapper.selectList(Wrappers.<PersonEntity>lambdaQuery()
                .select(PersonEntity::getId, PersonEntity::getPersonName, PersonEntity::getStatus)
                .eq(PersonEntity::getStatus, PersonStatusEnum.ON_DUTY.getCode())
                .orderByAsc(PersonEntity::getPersonName));
        if (rows.size() > ROW_LIMIT) {
            log.warn("在岗人员下拉取数超过 {} 行，当前 {} 行，需改为分页或检索", ROW_LIMIT, rows.size());
        }
        return rows.stream().map(PersonConverter::toBrief).collect(Collectors.toList());
    }

    @Override
    public List<PersonBriefVO> listActiveSelfBrief() {
        List<PersonEntity> rows = personMapper.selectList(Wrappers.<PersonEntity>lambdaQuery()
                .select(PersonEntity::getId, PersonEntity::getPersonName, PersonEntity::getStatus)
                .eq(PersonEntity::getStatus, PersonStatusEnum.ON_DUTY.getCode())
                .eq(PersonEntity::getPersonType, PersonTypeEnum.SELF.getCode())
                .orderByAsc(PersonEntity::getPersonName));
        if (rows.size() > ROW_LIMIT) {
            log.warn("在岗自有人员下拉取数超过 {} 行，当前 {} 行，需改为分页或检索", ROW_LIMIT, rows.size());
        }
        return rows.stream().map(PersonConverter::toBrief).collect(Collectors.toList());
    }

    @Override
    public List<PersonBriefVO> listAllBrief() {
        List<PersonEntity> rows = personMapper.selectList(Wrappers.<PersonEntity>lambdaQuery()
                .select(PersonEntity::getId, PersonEntity::getPersonName, PersonEntity::getStatus)
                .orderByAsc(PersonEntity::getPersonName));
        if (rows.size() > ROW_LIMIT) {
            log.warn("人员精简列表取数超过 {} 行，当前 {} 行，需评估分页", ROW_LIMIT, rows.size());
        }
        return rows.stream().map(PersonConverter::toBrief).collect(Collectors.toList());
    }

    @Override
    public int countCapacityPersons() {
        // 口径单点：复用统计结果，禁止其他模块自行 count
        return stats().getCapacityCount();
    }

    @Override
    public List<CapacityPersonVO> listCapacityPersons() {
        // 与 stats() 的 capacityCount 同口径（在岗 + 计产能），只多取了 id 与姓名
        List<PersonEntity> rows = personMapper.selectList(Wrappers.<PersonEntity>lambdaQuery()
                .select(PersonEntity::getId, PersonEntity::getPersonName, PersonEntity::getPersonType,
                        PersonEntity::getStatus, PersonEntity::getCapacityFlag)
                .eq(PersonEntity::getStatus, PersonStatusEnum.ON_DUTY.getCode())
                .eq(PersonEntity::getCapacityFlag, FlagEnum.YES.getCode())
                .orderByAsc(PersonEntity::getPersonType)
                .orderByAsc(PersonEntity::getPersonName));
        if (rows.size() > ROW_LIMIT) {
            log.warn("计产能人员取数超过 {} 行，当前 {} 行，负载表需评估分页", ROW_LIMIT, rows.size());
        }
        return rows.stream().map(PersonConverter::toCapacityPerson).collect(Collectors.toList());
    }

    private void loadBatch(List<String> batch, Map<String, PersonBriefVO> target) {
        // 传副本：复用同一 List 分批时，避免底层持有可变引用导致后续 clear 影响已发出的查询
        List<PersonEntity> rows = personMapper.selectBatchIds(new ArrayList<>(batch));
        for (PersonEntity row : rows) {
            target.put(row.getId(), PersonConverter.toBrief(row));
        }
    }

    /**
     * 按姓名分批装载，键为姓名。
     *
     * @param batch  姓名批次
     * @param target 结果映射
     */
    private void loadBatchByName(List<String> batch, Map<String, PersonBriefVO> target) {
        List<PersonEntity> rows = personMapper.selectList(Wrappers.<PersonEntity>lambdaQuery()
                .select(PersonEntity::getId, PersonEntity::getPersonName, PersonEntity::getStatus)
                .in(PersonEntity::getPersonName, new ArrayList<>(batch)));
        for (PersonEntity row : rows) {
            target.put(row.getPersonName(), PersonConverter.toBrief(row));
        }
    }

    /**
     * 单列排序：用单参重载，避免 MP 变长参数带来的泛型数组告警。
     *
     * @param wrapper 查询条件
     * @param asc     是否升序
     * @param column  排序列，已过白名单
     */
    private void applyOrder(LambdaQueryWrapper<PersonEntity> wrapper,
                            boolean asc,
                            SFunction<PersonEntity, ?> column) {
        if (asc) {
            wrapper.orderByAsc(column);
        } else {
            wrapper.orderByDesc(column);
        }
    }
}
