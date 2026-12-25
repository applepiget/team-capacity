package com.team.capacity.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.auth.config.TeamAuthProperties;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.auth.dto.LoginDTO;
import com.team.capacity.auth.dto.PasswordChangeDTO;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.mapper.UserAccountMapper;
import com.team.capacity.auth.service.AuthService;
import com.team.capacity.auth.service.AuthSnapshotLoader;
import com.team.capacity.auth.support.JwtTokenProvider;
import com.team.capacity.auth.support.PasswordHasher;
import com.team.capacity.auth.vo.LoginVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;

/**
 * 认证实现：账号密码登录 + 失败锁定 + 人员状态校验 + 加载权限快照签发令牌。
 *
 * <p>login 刻意不加 {@code @Transactional}：失败计数与成功清零为单条原子 UPDATE，
 * 避免抛 1010 时把计数一起回滚掉。</p>
 */
@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JwtTokenProvider jwtTokenProvider;

    private final TeamAuthProperties properties;

    private final UserAccountMapper userAccountMapper;

    private final PersonQueryService personQueryService;

    private final AuthSnapshotLoader snapshotLoader;

    public AuthServiceImpl(JwtTokenProvider jwtTokenProvider, TeamAuthProperties properties,
                           UserAccountMapper userAccountMapper, PersonQueryService personQueryService,
                           AuthSnapshotLoader snapshotLoader) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.properties = properties;
        this.userAccountMapper = userAccountMapper;
        this.personQueryService = personQueryService;
        this.snapshotLoader = snapshotLoader;
    }

    @Override
    public LoginVO login(LoginDTO loginDTO) {
        String rawUsername = StrUtil.trim(loginDTO.getUsername());
        String rawPassword = loginDTO.getPassword();
        if (StrUtil.isBlank(rawUsername) || StrUtil.isBlank(rawPassword)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "账号和密码不能为空");
        }
        String username = rawUsername.toLowerCase();
        UserAccountEntity account = userAccountMapper.selectOne(Wrappers.<UserAccountEntity>lambdaQuery()
                .eq(UserAccountEntity::getUsername, username));
        if (account == null) {
            // 账号不存在也做一次同耗时哈希校验，避免通过响应时间枚举账号
            PasswordHasher.dummyCheck(rawPassword);
            throw new BizException(ErrorCode.LOGIN_FAILED, "账号或密码错误");
        }
        LocalDateTime now = LocalDateTime.now();
        if (account.getLockedUntil() != null && account.getLockedUntil().isAfter(now)) {
            throw new BizException(ErrorCode.LOGIN_FAILED, "账号已锁定，请稍后重试");
        }
        if (!Integer.valueOf(1).equals(account.getStatus())) {
            throw new BizException(ErrorCode.LOGIN_FAILED, "账号已停用，请联系管理员");
        }
        if (!PasswordHasher.matches(rawPassword, account.getPasswordHash())) {
            userAccountMapper.incrementFailedCount(account.getId(), properties.getMaxFailed(),
                    now.plusMinutes(properties.getLockMinutes()), now);
            throw new BizException(ErrorCode.LOGIN_FAILED, "账号或密码错误");
        }

        String personName = null;
        if (StrUtil.isNotBlank(account.getPersonId())) {
            PersonVO person = personQueryService.getById(account.getPersonId());
            if (person == null || !Integer.valueOf(1).equals(person.getStatus())) {
                throw new BizException(ErrorCode.LOGIN_FAILED, "账号对应人员已离场或请假，无法登录");
            }
            personName = person.getPersonName();
        }

        AuthUser user = snapshotLoader.buildAuthUser(account, personName);
        if (user.getRoles() == null || user.getRoles().isEmpty()) {
            throw new BizException(ErrorCode.LOGIN_FAILED, "账号未分配可用角色，请联系管理员");
        }

        LocalDateTime issuedAt = LocalDateTime.now();
        String token = jwtTokenProvider.createToken(account.getId(), account.getTokenVersion());
        LocalDateTime expiresAt = jwtTokenProvider.expiresAt(issuedAt);
        userAccountMapper.resetFailedOnSuccess(account.getId(), issuedAt);
        log.info("登录成功 userId={} username={} roles={}", account.getId(), username, user.getRoles().size());
        return toLoginVO(user, token, TIME_FMT.format(expiresAt));
    }

    @Override
    public LoginVO me() {
        AuthUser user = AuthContext.get();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "缺少登录凭证，请先登录");
        }
        return toLoginVO(user, null, null);
    }

    @Override
    public void changePassword(PasswordChangeDTO dto) {
        AuthUser user = AuthContext.get();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "缺少登录凭证，请先登录");
        }
        UserAccountEntity account = userAccountMapper.selectById(user.getUserId());
        if (account == null || !Integer.valueOf(1).equals(account.getStatus())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录态已失效，请重新登录");
        }
        String oldPassword = dto.getOldPassword();
        String newPassword = dto.getNewPassword();
        if (!PasswordHasher.matches(oldPassword, account.getPasswordHash())) {
            throw new BizException(ErrorCode.LOGIN_FAILED, "原密码不正确");
        }
        String invalid = PasswordHasher.validate(newPassword, account.getUsername());
        if (invalid != null) {
            throw new BizException(ErrorCode.PARAM_INVALID, invalid);
        }
        if (PasswordHasher.matches(newPassword, account.getPasswordHash())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "新密码不能与原密码相同");
        }

        LocalDateTime now = LocalDateTime.now();
        UserAccountEntity update = new UserAccountEntity();
        update.setId(account.getId());
        update.setPasswordHash(PasswordHasher.hash(newPassword));
        update.setMustChangePwd(0);
        update.setTokenVersion((account.getTokenVersion() == null ? 0 : account.getTokenVersion()) + 1);
        update.setPwdUpdatedAt(now);
        update.setUpdatedAt(now);
        update.setUpdatedBy(account.getId());
        userAccountMapper.updateById(update);
        log.info("修改密码成功 userId={}", account.getId());
    }

    @Override
    public void logout() {
        AuthUser user = AuthContext.get();
        log.info("登出 userId={}", user == null ? null : user.getUserId());
    }

    private LoginVO toLoginVO(AuthUser user, String token, String expiresAt) {
        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setExpiresAt(expiresAt);
        vo.setUserId(user.getUserId());
        vo.setUsername(user.getUsername());
        vo.setPersonId(user.getPersonId());
        vo.setPersonName(user.getPersonName());
        vo.setRoles(user.getRoles());
        vo.setPermissions(new ArrayList<>(user.getPermissions()));
        vo.setDataScope(user.getDataScope().getCode());
        vo.setMustChangePwd(user.isMustChangePwd());
        return vo;
    }
}
