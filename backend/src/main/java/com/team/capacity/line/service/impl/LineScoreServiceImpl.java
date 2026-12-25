package com.team.capacity.line.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import com.team.capacity.line.dto.ScoreCreateDTO;
import com.team.capacity.line.dto.ScoreListQueryDTO;
import com.team.capacity.line.dto.ScoreRevokeDTO;
import com.team.capacity.line.entity.LineEntity;
import com.team.capacity.line.entity.LineProofFileEntity;
import com.team.capacity.line.entity.LineScoreRecordEntity;
import com.team.capacity.line.entity.LineSettingEntity;
import com.team.capacity.line.enums.LineDirectionEnum;
import com.team.capacity.line.enums.LineRecordStatusEnum;
import com.team.capacity.line.mapper.LineMapper;
import com.team.capacity.line.mapper.LineProofFileMapper;
import com.team.capacity.line.mapper.LineScoreRecordMapper;
import com.team.capacity.line.service.LineScoreService;
import com.team.capacity.line.service.LineSettingService;
import com.team.capacity.line.support.LineAccessSupport;
import com.team.capacity.line.support.LineCalculator;
import com.team.capacity.line.support.LineConstants;
import com.team.capacity.line.support.LineQuerySupport;
import com.team.capacity.line.vo.ProofFileVO;
import com.team.capacity.line.vo.ScoreRecordVO;
import com.team.capacity.person.vo.PersonBriefVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 加减分实现：管理员/团队负责人可就任意有效条线加减分与撤销，条线负责人仅限本人负责条线；服务端校验参评资格、方向/分值/证明。
 */
@Slf4j
@Service
public class LineScoreServiceImpl implements LineScoreService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern(LineConstants.TIME_PATTERN);

    private final LineScoreRecordMapper scoreMapper;

    private final LineMapper lineMapper;

    private final LineProofFileMapper proofFileMapper;

    private final LineSettingService settingService;

    private final LineAccessSupport accessSupport;

    private final LineQuerySupport querySupport;

    public LineScoreServiceImpl(LineScoreRecordMapper scoreMapper, LineMapper lineMapper,
                                LineProofFileMapper proofFileMapper, LineSettingService settingService,
                                LineAccessSupport accessSupport, LineQuerySupport querySupport) {
        this.scoreMapper = scoreMapper;
        this.lineMapper = lineMapper;
        this.proofFileMapper = proofFileMapper;
        this.settingService = settingService;
        this.accessSupport = accessSupport;
        this.querySupport = querySupport;
    }

    @Override
    public PageResult<ScoreRecordVO> list(ScoreListQueryDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        ScoreListQueryDTO query = dto == null ? new ScoreListQueryDTO() : dto;
        int year = settingService.parseYear(query.getYear());
        int[] page = querySupport.parsePage(query.getPageNo(), query.getPageSize());
        LocalDateTime start = querySupport.parseTime(query.getStartTime(), "开始时间");
        LocalDateTime end = querySupport.parseTime(query.getEndTime(), "结束时间");
        querySupport.checkRange(start, end);
        if (query.getStatus() != null && query.getStatus() != LineRecordStatusEnum.VALID.getCode()
                && query.getStatus() != LineRecordStatusEnum.REVOKED.getCode()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "状态不合法");
        }
        boolean full = accessSupport.isManager(user) || accessSupport.isTeamLeader(user);
        boolean includeDeleted = Boolean.TRUE.equals(query.getIncludeDeletedLine());
        if (includeDeleted && !full) {
            throw new BizException(ErrorCode.NO_PERMISSION, "无权查看已删除条线记录");
        }
        String myPersonId = accessSupport.personIdOf(user);
        if (!full && myPersonId == null) {
            throw new BizException(ErrorCode.NO_PERMISSION, "当前账号未绑定人员，无法查看记录");
        }

        List<LineEntity> allLines = lineMapper.selectList(Wrappers.<LineEntity>lambdaQuery());
        Map<String, LineEntity> lineMap = new HashMap<>();
        List<String> activeLineIds = new ArrayList<>();
        List<String> myLeaderLineIds = new ArrayList<>();
        for (LineEntity line : allLines) {
            lineMap.put(line.getId(), line);
            if (LineCalculator.isEffective(line)) {
                activeLineIds.add(line.getId());
                if (myPersonId != null && myPersonId.equals(line.getLeaderPersonId())) {
                    myLeaderLineIds.add(line.getId());
                }
            }
        }
        List<String> memberIds = querySupport.personIdsByName(query.getMemberName());
        if (memberIds != null && memberIds.isEmpty()) {
            return querySupport.emptyPage(page[0], page[1]);
        }
        String lineId = query.getLineId() == null ? null : query.getLineId().trim();
        if (lineId != null && lineId.isEmpty()) {
            lineId = null;
        }
        // 有效维度范围：管理员/团队负责人可选含已删除；普通成员本人记录始终可见（含已删除历史），负责人追加仅有效维度
        String finalLineId = lineId;
        if (full && !includeDeleted && activeLineIds.isEmpty()) {
            return querySupport.emptyPage(page[0], page[1]);
        }

        Page<LineScoreRecordEntity> pager = new Page<>(page[0], page[1]);
        IPage<LineScoreRecordEntity> result = scoreMapper.selectPage(pager, Wrappers.<LineScoreRecordEntity>lambdaQuery()
                .eq(LineScoreRecordEntity::getStatYear, year)
                .in(full && !includeDeleted, LineScoreRecordEntity::getLineId, activeLineIds)
                .and(!full, w -> w.eq(LineScoreRecordEntity::getMemberPersonId, myPersonId)
                        .or(!myLeaderLineIds.isEmpty(), i -> i.in(LineScoreRecordEntity::getLineId, myLeaderLineIds)))
                .eq(lineId != null, LineScoreRecordEntity::getLineId, finalLineId)
                .in(memberIds != null, LineScoreRecordEntity::getMemberPersonId, memberIds)
                .eq(query.getStatus() != null, LineScoreRecordEntity::getStatus, query.getStatus())
                .eq(Boolean.TRUE.equals(query.getSelfAddOnly()), LineScoreRecordEntity::getSelfAdd, 1)
                .ge(start != null, LineScoreRecordEntity::getOccurredAt, start)
                .le(end != null, LineScoreRecordEntity::getOccurredAt, end)
                .orderByDesc(LineScoreRecordEntity::getOccurredAt)
                .orderByDesc(LineScoreRecordEntity::getCreatedAt)
                .orderByDesc(LineScoreRecordEntity::getId));

        Map<String, PersonBriefVO> persons = querySupport.personMap();
        Map<String, List<ProofFileVO>> files = proofFilesOf(result.getRecords());
        Set<String> participantIds = accessSupport.participants().stream()
                .map(PersonBriefVO::getPersonId).collect(Collectors.toSet());
        List<ScoreRecordVO> rows = new ArrayList<>(result.getRecords().size());
        for (LineScoreRecordEntity record : result.getRecords()) {
            ScoreRecordVO vo = toVO(record, lineMap, persons, files.getOrDefault(record.getId(), new ArrayList<>()));
            vo.setRevocable(canRevoke(record, lineMap.get(record.getLineId()), user, myPersonId, participantIds));
            rows.add(vo);
        }
        return new PageResult<>(rows, result.getTotal(), page[0], page[1]);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ScoreRecordVO create(ScoreCreateDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        String operatorId = accessSupport.personIdOf(user);
        boolean full = accessSupport.isManager(user) || accessSupport.isTeamLeader(user);
        if (!full && operatorId == null) {
            throw new BizException(ErrorCode.NO_PERMISSION, "当前账号未绑定人员，无法提交加减分");
        }
        // 管理员/团队负责人未绑定人员时，以登录账号记录操作人，保证 operator_person_id 非空且可追溯
        String operatorRecordId = operatorId != null ? operatorId : user.getUsername();
        String lineId = dto.getLineId() == null ? null : dto.getLineId().trim();
        if (lineId == null || lineId.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请选择条线");
        }
        LineEntity line = lineMapper.selectById(lineId);
        if (line == null || !LineCalculator.isEffective(line)) {
            throw new BizException(ErrorCode.NOT_FOUND, "条线不存在或已删除");
        }
        Set<String> participantIds = accessSupport.participants().stream()
                .map(PersonBriefVO::getPersonId).collect(Collectors.toSet());
        if (!full) {
            String myLeaderId = line.getLeaderPersonId();
            if (myLeaderId == null || !myLeaderId.equals(operatorId)) {
                throw new BizException(ErrorCode.NO_PERMISSION, "仅该条线负责人可在本条线加减分");
            }
            if (!participantIds.contains(operatorId)) {
                throw new BizException(ErrorCode.NO_PERMISSION, "当前负责人已不具备参评资格，无法操作");
            }
        }
        String memberId = dto.getMemberPersonId() == null ? null : dto.getMemberPersonId().trim();
        if (memberId == null || memberId.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请选择成员");
        }
        if (!participantIds.contains(memberId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "该成员当前不参评");
        }
        LineDirectionEnum direction = LineDirectionEnum.fromValue(dto.getDirection());
        if (direction == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请选择加分或减分");
        }
        boolean selfAdd = operatorId != null && memberId.equals(operatorId);
        if (selfAdd && direction != LineDirectionEnum.ADD) {
            throw new BizException(ErrorCode.PARAM_INVALID, "本人仅可加分，不能减分");
        }
        BigDecimal amount = dto.getAmount();
        if (amount == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请输入分值");
        }
        if (amount.scale() > 2) {
            throw new BizException(ErrorCode.PARAM_INVALID, "单次分值最多保留 2 位小数");
        }
        if (amount.compareTo(new BigDecimal("0.01")) < 0 || amount.compareTo(new BigDecimal("20.00")) > 0) {
            throw new BizException(ErrorCode.PARAM_INVALID, "单次分值须为 0.01–20.00");
        }
        amount = amount.setScale(2, RoundingMode.HALF_UP);
        BigDecimal signed = direction == LineDirectionEnum.ADD ? amount : amount.negate();
        String reason = dto.getReason() == null ? null : dto.getReason().trim();
        if (reason == null || reason.length() < 2 || reason.length() > 200) {
            throw new BizException(ErrorCode.PARAM_INVALID, "原因须为 2–200 个字符");
        }
        String proofText = dto.getProofText() == null ? null : dto.getProofText().trim();
        if (proofText != null) {
            if (proofText.isEmpty()) {
                proofText = null;
            } else if (proofText.length() > LineConstants.MAX_PROOF_TEXT_LENGTH) {
                throw new BizException(ErrorCode.PARAM_INVALID, "证明文字不能超过 500 个字符");
            }
        }
        List<String> fileIds = normalizeProofFileIds(dto.getProofFileIds(), operatorId);
        String requestId = normalizeRequestId(dto.getRequestId());
        LocalDateTime now = LocalDateTime.now();

        LineScoreRecordEntity entity = new LineScoreRecordEntity();
        entity.setId(IdGenerator.nextId());
        entity.setStatYear(now.getYear());
        entity.setLineId(lineId);
        entity.setMemberPersonId(memberId);
        entity.setDirection(direction.getCode());
        entity.setAmount(amount);
        entity.setSignedScore(signed.setScale(2, RoundingMode.HALF_UP));
        entity.setReason(reason);
        entity.setProofText(proofText);
        entity.setSelfAdd(selfAdd ? 1 : 0);
        entity.setOperatorPersonId(operatorRecordId);
        entity.setOccurredAt(now);
        entity.setStatus(LineRecordStatusEnum.VALID.getCode());
        entity.setRequestId(requestId);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            scoreMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请勿重复提交");
        }
        for (String fileId : fileIds) {
            int updated = proofFileMapper.update(null, Wrappers.<LineProofFileEntity>lambdaUpdate()
                    .eq(LineProofFileEntity::getId, fileId)
                    .isNull(LineProofFileEntity::getRecordId)
                    .set(LineProofFileEntity::getRecordId, entity.getId()));
            if (updated == 0) {
                throw new BizException(ErrorCode.PARAM_INVALID, "证明图片已被使用，请重新上传");
            }
        }
        log.info("新增加减分 id={} line={} member={} direction={} amount={} selfAdd={} year={} operator={}",
                entity.getId(), lineId, memberId, direction.getDesc(), amount, selfAdd, entity.getStatYear(), user.getUserId());
        Map<String, LineEntity> lineMap = new HashMap<>();
        lineMap.put(lineId, line);
        ScoreRecordVO created = toVO(entity, lineMap, querySupport.personMap(), proofFilesOf(java.util.Collections.singletonList(entity))
                .getOrDefault(entity.getId(), new ArrayList<>()));
        // 刚由合格负责人在当前年度创建，创建者本人可撤销
        created.setRevocable(Boolean.TRUE);
        return created;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revoke(ScoreRevokeDTO dto) {
        AuthUser user = accessSupport.requireLogin();
        String recordId = dto.getRecordId() == null ? null : dto.getRecordId().trim();
        if (recordId == null || recordId.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请选择要撤销的记录");
        }
        String reason = dto.getReason() == null ? null : dto.getReason().trim();
        if (reason == null || reason.length() < 2 || reason.length() > 200) {
            throw new BizException(ErrorCode.PARAM_INVALID, "撤销原因须为 2–200 个字符");
        }
        LineScoreRecordEntity record = scoreMapper.selectById(recordId);
        if (record == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "记录不存在");
        }
        if (!Integer.valueOf(LineRecordStatusEnum.VALID.getCode()).equals(record.getStatus())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "记录已撤销，请勿重复操作");
        }
        int currentYear = LocalDate.now().getYear();
        if (record.getStatYear() == null || record.getStatYear() != currentYear) {
            throw new BizException(ErrorCode.NO_PERMISSION, "历史年度记录只读，不可撤销");
        }
        LineEntity line = lineMapper.selectById(record.getLineId());
        if (line == null || !LineCalculator.isEffective(line)) {
            throw new BizException(ErrorCode.NO_PERMISSION, "条线已删除，记录只读");
        }
        String myPersonId = accessSupport.personIdOf(user);
        Set<String> participantIds = accessSupport.participants().stream()
                .map(PersonBriefVO::getPersonId).collect(Collectors.toSet());
        if (!canRevoke(record, line, user, myPersonId, participantIds)) {
            throw new BizException(ErrorCode.NO_PERMISSION, "无权撤销该记录");
        }
        LocalDateTime now = LocalDateTime.now();
        String revokedBy = myPersonId != null ? myPersonId : user.getUsername();
        int updated = scoreMapper.update(null, Wrappers.<LineScoreRecordEntity>lambdaUpdate()
                .eq(LineScoreRecordEntity::getId, recordId)
                .eq(LineScoreRecordEntity::getStatus, LineRecordStatusEnum.VALID.getCode())
                .set(LineScoreRecordEntity::getStatus, LineRecordStatusEnum.REVOKED.getCode())
                .set(LineScoreRecordEntity::getRevokedBy, revokedBy)
                .set(LineScoreRecordEntity::getRevokedAt, now)
                .set(LineScoreRecordEntity::getRevokedReason, reason)
                .set(LineScoreRecordEntity::getUpdatedAt, now));
        if (updated == 0) {
            throw new BizException(ErrorCode.PARAM_INVALID, "记录已撤销，请勿重复操作");
        }
        log.info("撤销加减分记录 id={} line={} member={} reason={} operator={}",
                recordId, record.getLineId(), record.getMemberPersonId(), reason, user.getUserId());
    }

    // ------------------------------------------------------------------ 内部方法

    private boolean canRevoke(LineScoreRecordEntity record, LineEntity line, AuthUser user,
                              String myPersonId, Set<String> participantIds) {
        if (accessSupport.isManager(user) || accessSupport.isTeamLeader(user)) {
            return true;
        }
        if (myPersonId == null || line == null || !LineCalculator.isEffective(line)) {
            return false;
        }
        return myPersonId.equals(line.getLeaderPersonId()) && participantIds.contains(myPersonId);
    }

    private List<String> normalizeProofFileIds(List<String> rawIds, String operatorId) {
        if (rawIds == null || rawIds.isEmpty()) {
            return new ArrayList<>();
        }
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (String raw : rawIds) {
            if (raw == null || raw.trim().isEmpty()) {
                continue;
            }
            ids.add(raw.trim());
        }
        if (ids.size() > LineConstants.MAX_PROOF_FILES) {
            throw new BizException(ErrorCode.PARAM_INVALID, "证明图片最多 3 张");
        }
        for (String fileId : ids) {
            LineProofFileEntity file = proofFileMapper.selectById(fileId);
            if (file == null || file.getRecordId() != null) {
                throw new BizException(ErrorCode.PARAM_INVALID, "证明图片不存在或已被使用");
            }
            if (operatorId == null) {
                throw new BizException(ErrorCode.NO_PERMISSION, "当前账号未绑定人员，无法上传证明图片，请改用文字证明");
            }
            if (!operatorId.equals(file.getUploaderPersonId())) {
                throw new BizException(ErrorCode.NO_PERMISSION, "不能使用他人上传的证明图片");
            }
        }
        return new ArrayList<>(ids);
    }

    private String normalizeRequestId(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return java.util.UUID.randomUUID().toString().replace("-", "");
        }
        String value = raw.trim();
        if (value.length() > 64) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请求号过长");
        }
        return value;
    }

    private Map<String, List<ProofFileVO>> proofFilesOf(List<LineScoreRecordEntity> records) {
        Map<String, List<ProofFileVO>> map = new HashMap<>();
        if (records == null || records.isEmpty()) {
            return map;
        }
        List<String> recordIds = records.stream().map(LineScoreRecordEntity::getId)
                .filter(id -> id != null && !id.isEmpty()).collect(Collectors.toList());
        if (recordIds.isEmpty()) {
            return map;
        }
        List<LineProofFileEntity> files = proofFileMapper.selectList(Wrappers.<LineProofFileEntity>lambdaQuery()
                .in(LineProofFileEntity::getRecordId, recordIds)
                .orderByAsc(LineProofFileEntity::getCreatedAt));
        for (LineProofFileEntity file : files) {
            ProofFileVO vo = new ProofFileVO();
            vo.setFileId(file.getId());
            vo.setFileName(file.getFileName());
            vo.setContentType(file.getContentType());
            vo.setSize(file.getFileSize());
            map.computeIfAbsent(file.getRecordId(), k -> new ArrayList<>()).add(vo);
        }
        return map;
    }

    private ScoreRecordVO toVO(LineScoreRecordEntity e, Map<String, LineEntity> lines,
                               Map<String, PersonBriefVO> persons, List<ProofFileVO> files) {
        ScoreRecordVO vo = new ScoreRecordVO();
        vo.setId(e.getId());
        vo.setStatYear(e.getStatYear());
        vo.setLineId(e.getLineId());
        LineEntity line = lines.get(e.getLineId());
        vo.setLineName(line == null ? "" : line.getLineName());
        vo.setLineDeleted(line != null && Integer.valueOf(1).equals(line.getIsDeleted()));
        vo.setMemberPersonId(e.getMemberPersonId());
        vo.setMemberName(querySupport.nameOf(persons, e.getMemberPersonId()));
        vo.setDirection(e.getDirection());
        vo.setDirectionDesc(LineDirectionEnum.descOf(e.getDirection()));
        vo.setAmount(e.getAmount() == null ? null : e.getAmount().setScale(2, RoundingMode.HALF_UP));
        vo.setSignedScore(e.getSignedScore() == null ? null : e.getSignedScore().setScale(2, RoundingMode.HALF_UP));
        vo.setReason(e.getReason());
        vo.setProofText(e.getProofText());
        vo.setSelfAdd(Integer.valueOf(1).equals(e.getSelfAdd()));
        vo.setOperatorPersonId(e.getOperatorPersonId());
        vo.setOperatorName(querySupport.nameOf(persons, e.getOperatorPersonId()));
        vo.setOccurredAt(e.getOccurredAt() == null ? null : TIME_FMT.format(e.getOccurredAt()));
        vo.setStatus(e.getStatus());
        vo.setStatusDesc(LineRecordStatusEnum.descOf(e.getStatus()));
        vo.setRevokedBy(e.getRevokedBy());
        PersonBriefVO revokedPerson = e.getRevokedBy() == null ? null : persons.get(e.getRevokedBy());
        vo.setRevokedByName(revokedPerson == null ? e.getRevokedBy() : revokedPerson.getPersonName());
        vo.setRevokedAt(e.getRevokedAt() == null ? null : TIME_FMT.format(e.getRevokedAt()));
        vo.setRevokedReason(e.getRevokedReason());
        vo.setProofFiles(files);
        return vo;
    }
}
