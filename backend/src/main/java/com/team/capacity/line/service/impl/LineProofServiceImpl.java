package com.team.capacity.line.service.impl;

import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import com.team.capacity.line.entity.LineEntity;
import com.team.capacity.line.entity.LineProofFileEntity;
import com.team.capacity.line.entity.LineScoreRecordEntity;
import com.team.capacity.line.mapper.LineMapper;
import com.team.capacity.line.mapper.LineProofFileMapper;
import com.team.capacity.line.mapper.LineScoreRecordMapper;
import com.team.capacity.line.service.LineProofService;
import com.team.capacity.line.support.LineAccessSupport;
import com.team.capacity.line.support.LineCalculator;
import com.team.capacity.line.support.LineConstants;
import com.team.capacity.line.support.ProofFileData;
import com.team.capacity.line.vo.ProofUploadVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 证明图片存储实现：随机文件名 + 白名单扩展名；读取时按记录数据范围鉴权。
 */
@Slf4j
@Service
public class LineProofServiceImpl implements LineProofService {

    /** 白名单扩展名 → MIME */
    private static final Map<String, String> MIME_BY_EXT;

    static {
        MIME_BY_EXT = new LinkedHashMap<>();
        MIME_BY_EXT.put("jpg", "image/jpeg");
        MIME_BY_EXT.put("jpeg", "image/jpeg");
        MIME_BY_EXT.put("png", "image/png");
        MIME_BY_EXT.put("webp", "image/webp");
    }

    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyyMM");

    private final LineProofFileMapper proofFileMapper;

    private final LineScoreRecordMapper scoreRecordMapper;

    private final LineMapper lineMapper;

    private final LineAccessSupport accessSupport;

    /** 证明根目录，相对路径按应用工作目录解析 */
    @Value("${team.line.proof-dir:./uploads/line-proof}")
    private String proofDir;

    public LineProofServiceImpl(LineProofFileMapper proofFileMapper, LineScoreRecordMapper scoreRecordMapper,
                                LineMapper lineMapper, LineAccessSupport accessSupport) {
        this.proofFileMapper = proofFileMapper;
        this.scoreRecordMapper = scoreRecordMapper;
        this.lineMapper = lineMapper;
        this.accessSupport = accessSupport;
    }

    @Override
    public ProofUploadVO upload(MultipartFile file) {
        AuthUser user = accessSupport.requireLogin();
        String personId = accessSupport.personIdOf(user);
        if (personId == null) {
            throw new BizException(ErrorCode.NO_PERMISSION, "当前账号未绑定人员，无法上传证明图片");
        }
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请选择证明图片");
        }
        if (file.getSize() > LineConstants.MAX_PROOF_FILE_SIZE) {
            throw new BizException(ErrorCode.PARAM_INVALID, "证明图片不能超过 5MB");
        }
        String original = StringUtils.hasText(file.getOriginalFilename())
                ? file.getOriginalFilename() : "proof";
        String ext = original.contains(".") ? original.substring(original.lastIndexOf('.') + 1).toLowerCase() : "";
        String mime = MIME_BY_EXT.get(ext);
        if (mime == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "仅支持 jpg / jpeg / png / webp 图片");
        }
        String safeName = original.replaceAll("[\\\\/:*?\"<>|\\r\\n]", "_");
        if (safeName.length() > 200) {
            safeName = safeName.substring(safeName.length() - 200);
        }
        String relative = LocalDateTime.now().format(MONTH_FMT) + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path root = Paths.get(proofDir).toAbsolutePath().normalize();
        Path target = root.resolve(relative).normalize();
        if (!target.startsWith(root)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "证明图片路径不合法");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.copy(file.getInputStream(), target);
        } catch (IOException e) {
            log.error("保存证明图片失败 path={} operator={}", target, user.getUserId(), e);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "证明图片保存失败，请稍后重试");
        }
        LineProofFileEntity entity = new LineProofFileEntity();
        entity.setId(IdGenerator.nextId());
        entity.setRecordId(null);
        entity.setUploaderPersonId(personId);
        entity.setFileName(safeName);
        entity.setContentType(mime);
        entity.setFileSize((int) file.getSize());
        entity.setStoragePath(relative);
        entity.setCreatedAt(LocalDateTime.now());
        proofFileMapper.insert(entity);
        log.info("上传条线证明图片 fileId={} name={} size={} operator={}",
                entity.getId(), safeName, entity.getFileSize(), user.getUserId());
        ProofUploadVO vo = new ProofUploadVO();
        vo.setFileId(entity.getId());
        vo.setFileName(entity.getFileName());
        vo.setContentType(entity.getContentType());
        vo.setSize(entity.getFileSize());
        return vo;
    }

    @Override
    public ProofFileData load(String fileId) {
        AuthUser user = accessSupport.requireLogin();
        String id = fileId == null ? null : fileId.trim();
        if (id == null || id.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请选择证明图片");
        }
        LineProofFileEntity file = proofFileMapper.selectById(id);
        if (file == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "证明图片不存在");
        }
        String myPersonId = accessSupport.personIdOf(user);
        if (file.getRecordId() == null) {
            // 未绑定记录：仅上传者本人可预览
            if (myPersonId == null || !myPersonId.equals(file.getUploaderPersonId())) {
                throw new BizException(ErrorCode.NO_PERMISSION, "无权查看该证明图片");
            }
        } else if (!canViewBoundRecord(file.getRecordId(), user, myPersonId)) {
            throw new BizException(ErrorCode.NO_PERMISSION, "无权查看该证明图片");
        }
        Path root = Paths.get(proofDir).toAbsolutePath().normalize();
        Path target = root.resolve(file.getStoragePath() == null ? "" : file.getStoragePath()).normalize();
        if (!target.startsWith(root) || !Files.exists(target)) {
            throw new BizException(ErrorCode.NOT_FOUND, "证明图片文件不存在");
        }
        try {
            return new ProofFileData(Files.readAllBytes(target), file.getContentType(), file.getFileName());
        } catch (IOException e) {
            log.error("读取证明图片失败 fileId={} path={}", id, target, e);
            throw new BizException(ErrorCode.SYSTEM_ERROR, "证明图片读取失败，请稍后重试");
        }
    }

    private boolean canViewBoundRecord(String recordId, AuthUser user, String myPersonId) {
        if (accessSupport.isManager(user) || accessSupport.isTeamLeader(user)) {
            return true;
        }
        if (myPersonId == null) {
            return false;
        }
        LineScoreRecordEntity record = scoreRecordMapper.selectById(recordId);
        if (record == null) {
            return false;
        }
        if (myPersonId.equals(record.getMemberPersonId())) {
            return true;
        }
        LineEntity line = lineMapper.selectById(record.getLineId());
        return line != null && LineCalculator.isEffective(line) && myPersonId.equals(line.getLeaderPersonId());
    }
}
