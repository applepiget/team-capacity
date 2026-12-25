package com.team.capacity.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.auth.dto.UserBindPersonDTO;
import com.team.capacity.auth.dto.UserCreateDTO;
import com.team.capacity.auth.dto.UserListQueryDTO;
import com.team.capacity.auth.dto.UserUpdateRolesDTO;
import com.team.capacity.auth.entity.RoleEntity;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.entity.UserRoleEntity;
import com.team.capacity.auth.enums.RoleEnum;
import com.team.capacity.auth.mapper.RoleMapper;
import com.team.capacity.auth.mapper.UserAccountMapper;
import com.team.capacity.auth.mapper.UserRoleMapper;
import com.team.capacity.auth.service.ManageableAccountGuard;
import com.team.capacity.auth.service.UserAccountService;
import com.team.capacity.auth.support.PasswordHasher;
import com.team.capacity.auth.support.PinyinUsernameGenerator;
import com.team.capacity.auth.vo.BatchCreateResultVO;
import com.team.capacity.auth.vo.RoleBriefVO;
import com.team.capacity.auth.vo.UserAccountVO;
import com.team.capacity.auth.vo.UserCreateResultVO;
import com.team.capacity.auth.vo.UserResetPasswordVO;
import com.team.capacity.auth.vo.UserStatsVO;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import com.team.capacity.person.enums.PersonTypeEnum;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.person.vo.PersonVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 账号管理实现：多角色绑定、随机初始密码、自保护与「至少一个可管理账号」保护。
 *
 * <p>全部单表查询，应用层组装（遵守「禁止 JOIN」红线）。</p>
 */
@Slf4j
@Service
public class UserAccountServiceImpl implements UserAccountService {

    /** 默认页码 */
    private static final int DEFAULT_PAGE_NO = 1;

    /** 默认每页行数 */
    private static final int DEFAULT_PAGE_SIZE = 20;

    /** 账号名格式：3~32 位小写字母、数字、下划线、点、连字符 */
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9_.-]{3,32}$");

    /** 时间展示格式 */
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final UserAccountMapper userAccountMapper;

    private final UserRoleMapper userRoleMapper;

    private final RoleMapper roleMapper;

    private final PersonQueryService personQueryService;

    private final ManageableAccountGuard manageableAccountGuard;

    public UserAccountServiceImpl(UserAccountMapper userAccountMapper, UserRoleMapper userRoleMapper,
                                  RoleMapper roleMapper, PersonQueryService personQueryService,
                                  ManageableAccountGuard manageableAccountGuard) {
        this.userAccountMapper = userAccountMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.personQueryService = personQueryService;
        this.manageableAccountGuard = manageableAccountGuard;
    }

    @Override
    public PageResult<UserAccountVO> list(UserListQueryDTO query) {
        int pageNo = query.getPageNo() == null ? DEFAULT_PAGE_NO : query.getPageNo();
        int pageSize = query.getPageSize() == null ? DEFAULT_PAGE_SIZE : query.getPageSize();
        LambdaQueryWrapper<UserAccountEntity> wrapper = Wrappers.lambdaQuery();
        String keyword = StrUtil.trim(query.getKeyword());
        if (StrUtil.isNotBlank(keyword)) {
            wrapper.like(UserAccountEntity::getUsername, keyword.toLowerCase());
        }
        if (query.getStatus() != null) {
            wrapper.eq(UserAccountEntity::getStatus, query.getStatus());
        }
        if (StrUtil.isNotBlank(query.getRoleId())) {
            List<UserRoleEntity> links = userRoleMapper.selectList(Wrappers.<UserRoleEntity>lambdaQuery()
                    .eq(UserRoleEntity::getRoleId, query.getRoleId()));
            if (links.isEmpty()) {
                return new PageResult<>(Collections.emptyList(), 0L, pageNo, pageSize);
            }
            Set<String> userIds = new LinkedHashSet<>();
            for (UserRoleEntity link : links) {
                userIds.add(link.getUserId());
            }
            wrapper.in(UserAccountEntity::getId, userIds);
        }
        wrapper.orderByDesc(UserAccountEntity::getCreatedAt).orderByDesc(UserAccountEntity::getId);
        Page<UserAccountEntity> page = new Page<>(pageNo, pageSize);
        IPage<UserAccountEntity> result = userAccountMapper.selectPage(page, wrapper);
        List<UserAccountVO> list = toVOList(result.getRecords());
        return new PageResult<>(list, result.getTotal(), pageNo, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserCreateResultVO create(UserCreateDTO dto) {
        String username = normalizeUsername(dto.getUsername());
        validateUsername(username);
        ensureUsernameFree(username);
        List<RoleEntity> roles = validateRoleIds(dto.getRoleIds(), false);
        String personId = StrUtil.trimToNull(dto.getPersonId());
        if (personId != null) {
            validatePersonForBinding(personId, null);
        }

        String rawPassword = StrUtil.trimToNull(dto.getPassword());
        String initialPassword = null;
        if (rawPassword == null) {
            initialPassword = PasswordHasher.randomPassword();
            rawPassword = initialPassword;
        } else {
            String invalid = PasswordHasher.validate(rawPassword, username);
            if (invalid != null) {
                throw new BizException(ErrorCode.PARAM_INVALID, invalid);
            }
        }

        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        UserAccountEntity entity = new UserAccountEntity();
        entity.setId(IdGenerator.nextId());
        entity.setUsername(username);
        entity.setPasswordHash(PasswordHasher.hash(rawPassword));
        entity.setPersonId(personId);
        entity.setStatus(1);
        entity.setMustChangePwd(1);
        entity.setTokenVersion(0);
        entity.setFailedCount(0);
        entity.setRemark(StrUtil.trimToNull(dto.getRemark()));
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setCreatedBy(operator);
        entity.setUpdatedBy(operator);
        try {
            userAccountMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.DUPLICATE, "账号名已存在，或该人员已绑定账号");
        }
        insertUserRoles(entity.getId(), roles, now, operator);
        log.info("新建账号 username={} userId={} roles={} operator={}", username, entity.getId(), roles.size(), operator);

        UserCreateResultVO vo = new UserCreateResultVO();
        vo.setUserId(entity.getId());
        vo.setUsername(username);
        vo.setInitialPassword(initialPassword);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<RoleBriefVO> updateRoles(UserUpdateRolesDTO dto) {
        UserAccountEntity account = userAccountMapper.selectById(dto.getUserId());
        if (account == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "账号不存在，请刷新");
        }
        List<RoleEntity> roles = validateRoleIds(dto.getRoleIds(), true);
        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        userRoleMapper.delete(Wrappers.<UserRoleEntity>lambdaQuery().eq(UserRoleEntity::getUserId, account.getId()));
        insertUserRoles(account.getId(), roles, now, operator);
        manageableAccountGuard.assertManageableExists();
        log.info("修改账号角色 userId={} username={} roles={} operator={}",
                account.getId(), account.getUsername(), roles.size(), operator);
        return toBriefs(roles);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String userId) {
        UserAccountEntity account = userAccountMapper.selectById(userId);
        if (account == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "账号不存在，请刷新");
        }
        AuthUser current = AuthContext.get();
        String operator = AuthContext.currentUserId();
        if (current != null && userId.equals(current.getUserId())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "不能删除当前登录账号");
        }
        userRoleMapper.delete(Wrappers.<UserRoleEntity>lambdaQuery().eq(UserRoleEntity::getUserId, account.getId()));
        userAccountMapper.deleteById(account.getId());
        manageableAccountGuard.assertManageableExists();
        log.info("删除账号 userId={} username={} operator={}", account.getId(), account.getUsername(), operator);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserResetPasswordVO resetPassword(String userId) {
        UserAccountEntity account = userAccountMapper.selectById(userId);
        if (account == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "账号不存在，请刷新");
        }
        String tempPassword = PasswordHasher.randomPassword();
        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        int newVersion = (account.getTokenVersion() == null ? 0 : account.getTokenVersion()) + 1;
        userAccountMapper.update(null, Wrappers.<UserAccountEntity>lambdaUpdate()
                .eq(UserAccountEntity::getId, account.getId())
                .set(UserAccountEntity::getPasswordHash, PasswordHasher.hash(tempPassword))
                .set(UserAccountEntity::getMustChangePwd, 1)
                .set(UserAccountEntity::getTokenVersion, newVersion)
                .set(UserAccountEntity::getPwdUpdatedAt, now)
                .set(UserAccountEntity::getFailedCount, 0)
                .set(UserAccountEntity::getLockedUntil, null)
                .set(UserAccountEntity::getUpdatedAt, now)
                .set(UserAccountEntity::getUpdatedBy, operator));
        log.info("重置账号密码 userId={} username={} operator={}", account.getId(), account.getUsername(), operator);
        return new UserResetPasswordVO(account.getId(), tempPassword);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setStatus(String userId, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "账号状态只能为 1（启用）或 0（停用）");
        }
        UserAccountEntity account = userAccountMapper.selectById(userId);
        if (account == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "账号不存在，请刷新");
        }
        AuthUser current = AuthContext.get();
        if (status == 0 && current != null && userId.equals(current.getUserId())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "不能停用当前登录账号");
        }
        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        UserAccountEntity update = new UserAccountEntity();
        update.setId(account.getId());
        update.setStatus(status);
        if (status == 0) {
            // 停用时令牌版本 +1：即便状态校验绕过，旧令牌也立即失效
            update.setTokenVersion((account.getTokenVersion() == null ? 0 : account.getTokenVersion()) + 1);
        }
        update.setUpdatedAt(now);
        update.setUpdatedBy(operator);
        userAccountMapper.updateById(update);
        manageableAccountGuard.assertManageableExists();
        log.info("账号{} userId={} username={} operator={}",
                status == 1 ? "启用" : "停用", account.getId(), account.getUsername(), operator);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BatchCreateResultVO batchCreate() {
        // 仅自有在岗人员持有系统账号；外援不建号（Q-M05-04）
        List<PersonBriefVO> activePersons = personQueryService.listActiveSelfBrief();
        BatchCreateResultVO result = new BatchCreateResultVO();
        result.setCreated(0);
        if (activePersons == null || activePersons.isEmpty()) {
            return result;
        }
        RoleEntity memberRole = roleMapper.selectOne(Wrappers.<RoleEntity>lambdaQuery()
                .eq(RoleEntity::getRoleCode, RoleEnum.MEMBER.getCode()));
        if (memberRole == null || !Integer.valueOf(1).equals(memberRole.getStatus())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "内置角色「团队成员」不存在或已停用，无法批量创建");
        }
        Set<String> usedUsernames = new HashSet<>();
        List<UserAccountEntity> existAccounts = userAccountMapper.selectList(Wrappers.<UserAccountEntity>lambdaQuery()
                .select(UserAccountEntity::getUsername, UserAccountEntity::getPersonId));
        Set<String> boundPersonIds = new HashSet<>();
        for (UserAccountEntity account : existAccounts) {
            usedUsernames.add(account.getUsername());
            if (StrUtil.isNotBlank(account.getPersonId())) {
                boundPersonIds.add(account.getPersonId());
            }
        }
        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        List<BatchCreateResultVO.AccountItem> created = new ArrayList<>();
        for (PersonBriefVO person : activePersons) {
            if (StrUtil.isBlank(person.getPersonId()) || boundPersonIds.contains(person.getPersonId())) {
                continue;
            }
            String username = nextBatchUsername(person.getPersonName(), person.getPersonId(), usedUsernames);
            String initialPassword = PasswordHasher.randomPassword();
            UserAccountEntity account = new UserAccountEntity();
            account.setId(IdGenerator.nextId());
            account.setUsername(username);
            account.setPasswordHash(PasswordHasher.hash(initialPassword));
            account.setPersonId(person.getPersonId());
            account.setStatus(1);
            account.setMustChangePwd(1);
            account.setTokenVersion(0);
            account.setFailedCount(0);
            account.setCreatedAt(now);
            account.setUpdatedAt(now);
            account.setCreatedBy(operator);
            account.setUpdatedBy(operator);
            userAccountMapper.insert(account);
            UserRoleEntity link = new UserRoleEntity();
            link.setId(IdGenerator.nextId());
            link.setUserId(account.getId());
            link.setRoleId(memberRole.getId());
            link.setCreatedAt(now);
            link.setCreatedBy(operator);
            userRoleMapper.insert(link);

            BatchCreateResultVO.AccountItem item = new BatchCreateResultVO.AccountItem();
            item.setUsername(username);
            item.setPersonName(person.getPersonName());
            item.setInitialPassword(initialPassword);
            created.add(item);
        }
        result.setCreated(created.size());
        result.setAccounts(created);
        log.info("批量创建账号 created={} operator={}", created.size(), operator);
        return result;
    }

    @Override
    public UserStatsVO stats() {
        UserStatsVO vo = userAccountMapper.selectStats();
        return vo == null ? new UserStatsVO() : vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePerson(UserBindPersonDTO dto) {
        UserAccountEntity account = userAccountMapper.selectById(dto.getUserId());
        if (account == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "账号不存在，请刷新");
        }
        String personId = StrUtil.trimToNull(dto.getPersonId());
        if (personId == null ? StrUtil.isBlank(account.getPersonId()) : personId.equals(account.getPersonId())) {
            // 绑定关系未变化，直接返回（幂等）
            return;
        }
        if (personId != null) {
            validatePersonForBinding(personId, account.getId());
        }
        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        try {
            userAccountMapper.update(null, Wrappers.<UserAccountEntity>lambdaUpdate()
                    .eq(UserAccountEntity::getId, account.getId())
                    .set(UserAccountEntity::getPersonId, personId)
                    .set(UserAccountEntity::getUpdatedAt, now)
                    .set(UserAccountEntity::getUpdatedBy, operator));
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.DUPLICATE, "该人员已绑定其他账号");
        }
        log.info("修改账号绑定人员 userId={} username={} personId={} operator={}",
                account.getId(), account.getUsername(), personId, operator);
    }

    // ------------------------------------------------------------------ 内部方法

    private List<UserAccountVO> toVOList(List<UserAccountEntity> rows) {
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> accountIds = new ArrayList<>(rows.size());
        Set<String> personIds = new LinkedHashSet<>();
        for (UserAccountEntity row : rows) {
            accountIds.add(row.getId());
            if (StrUtil.isNotBlank(row.getPersonId())) {
                personIds.add(row.getPersonId());
            }
        }
        List<UserRoleEntity> links = userRoleMapper.selectList(Wrappers.<UserRoleEntity>lambdaQuery()
                .in(UserRoleEntity::getUserId, accountIds));
        Map<String, Set<String>> accountRoleIds = new HashMap<>();
        Set<String> allRoleIds = new LinkedHashSet<>();
        for (UserRoleEntity link : links) {
            accountRoleIds.computeIfAbsent(link.getUserId(), k -> new LinkedHashSet<>()).add(link.getRoleId());
            allRoleIds.add(link.getRoleId());
        }
        Map<String, RoleBriefVO> briefMap = new HashMap<>();
        Map<String, Integer> sortMap = new HashMap<>();
        if (!allRoleIds.isEmpty()) {
            List<RoleEntity> roles = roleMapper.selectList(Wrappers.<RoleEntity>lambdaQuery()
                    .in(RoleEntity::getId, allRoleIds));
            for (RoleEntity role : roles) {
                briefMap.put(role.getId(), new RoleBriefVO(role.getId(), role.getRoleCode(), role.getRoleName()));
                sortMap.put(role.getId(), role.getSortNo() == null ? 0 : role.getSortNo());
            }
        }
        Map<String, PersonBriefVO> personMap = personIds.isEmpty()
                ? Collections.emptyMap() : personQueryService.mapByIds(personIds);

        List<UserAccountVO> list = new ArrayList<>(rows.size());
        for (UserAccountEntity account : rows) {
            UserAccountVO vo = new UserAccountVO();
            vo.setUserId(account.getId());
            vo.setUsername(account.getUsername());
            vo.setPersonId(account.getPersonId());
            if (StrUtil.isNotBlank(account.getPersonId())) {
                PersonBriefVO person = personMap.get(account.getPersonId());
                vo.setPersonName(person == null ? null : person.getPersonName());
                vo.setPersonDeleted(person == null);
            } else {
                vo.setPersonDeleted(false);
            }
            List<RoleBriefVO> roleBriefs = new ArrayList<>();
            Set<String> roleIds = accountRoleIds.get(account.getId());
            if (roleIds != null) {
                for (String roleId : roleIds) {
                    RoleBriefVO brief = briefMap.get(roleId);
                    if (brief != null) {
                        roleBriefs.add(brief);
                    }
                }
                roleBriefs.sort(Comparator.comparingInt(
                        (RoleBriefVO b) -> sortMap.getOrDefault(b.getRoleId(), 0)).thenComparing(RoleBriefVO::getRoleCode));
            }
            vo.setRoles(roleBriefs);
            vo.setStatus(account.getStatus());
            vo.setMustChangePwd(Integer.valueOf(1).equals(account.getMustChangePwd()));
            vo.setLastLoginAt(account.getLastLoginAt() == null ? null : TIME_FMT.format(account.getLastLoginAt()));
            vo.setCreatedAt(account.getCreatedAt() == null ? null : TIME_FMT.format(account.getCreatedAt()));
            list.add(vo);
        }
        return list;
    }

    private String normalizeUsername(String username) {
        return StrUtil.trim(username).toLowerCase();
    }

    private void validateUsername(String username) {
        if (!USERNAME_PATTERN.matcher(username).matches()) {
            throw new BizException(ErrorCode.PARAM_INVALID,
                    "账号名须为 3~32 位小写字母、数字、下划线、点或连字符");
        }
    }

    private void ensureUsernameFree(String username) {
        List<UserAccountEntity> exists = userAccountMapper.selectList(Wrappers.<UserAccountEntity>lambdaQuery()
                .eq(UserAccountEntity::getUsername, username));
        if (!exists.isEmpty()) {
            throw new BizException(ErrorCode.DUPLICATE, "账号名已存在");
        }
    }

    private PersonVO validatePersonForBinding(String personId, String excludeUserId) {
        PersonVO person = personQueryService.getById(personId);
        if (person == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "绑定人员不存在");
        }
        if (!Integer.valueOf(1).equals(person.getStatus())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "只能绑定在岗人员");
        }
        if (!PersonTypeEnum.SELF.getCode().equals(person.getPersonType())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "外援人员不能绑定账号，请选择自有在岗人员");
        }
        List<UserAccountEntity> bound = userAccountMapper.selectList(Wrappers.<UserAccountEntity>lambdaQuery()
                .eq(UserAccountEntity::getPersonId, personId));
        for (UserAccountEntity account : bound) {
            if (excludeUserId == null || !excludeUserId.equals(account.getId())) {
                throw new BizException(ErrorCode.DUPLICATE, "该人员已绑定账号");
            }
        }
        return person;
    }

    /**
     * 校验角色 ID 列表；仅修改角色场景允许空数组清空角色，新建场景仍要求至少一个。
     *
     * @param roleIds    角色 ID 列表
     * @param allowEmpty 是否允许空数组（null 始终非法）
     * @return 有效且启用、已排序的角色列表
     */
    private List<RoleEntity> validateRoleIds(List<String> roleIds, boolean allowEmpty) {
        if (roleIds == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "角色列表不能为空");
        }
        if (roleIds.isEmpty()) {
            if (allowEmpty) {
                return Collections.emptyList();
            }
            throw new BizException(ErrorCode.PARAM_INVALID, "请至少选择一个角色");
        }
        Set<String> distinct = new LinkedHashSet<>();
        for (String roleId : roleIds) {
            if (StrUtil.isNotBlank(roleId)) {
                distinct.add(roleId.trim());
            }
        }
        if (distinct.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请至少选择一个角色");
        }
        List<RoleEntity> roles = roleMapper.selectList(Wrappers.<RoleEntity>lambdaQuery()
                .in(RoleEntity::getId, distinct));
        if (roles.size() != distinct.size()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "存在无效的角色，请刷新后重试");
        }
        for (RoleEntity role : roles) {
            if (!Integer.valueOf(1).equals(role.getStatus())) {
                throw new BizException(ErrorCode.PARAM_INVALID,
                        "角色「" + role.getRoleName() + "」已停用，不能分配");
            }
        }
        roles.sort(Comparator.comparingInt((RoleEntity r) -> r.getSortNo() == null ? 0 : r.getSortNo())
                .thenComparing(RoleEntity::getRoleCode));
        return roles;
    }

    private void insertUserRoles(String userId, List<RoleEntity> roles, LocalDateTime now, String operator) {
        for (RoleEntity role : roles) {
            UserRoleEntity link = new UserRoleEntity();
            link.setId(IdGenerator.nextId());
            link.setUserId(userId);
            link.setRoleId(role.getId());
            link.setCreatedAt(now);
            link.setCreatedBy(operator);
            userRoleMapper.insert(link);
        }
    }

    private List<RoleBriefVO> toBriefs(List<RoleEntity> roles) {
        List<RoleBriefVO> briefs = new ArrayList<>(roles.size());
        for (RoleEntity role : roles) {
            briefs.add(new RoleBriefVO(role.getId(), role.getRoleCode(), role.getRoleName()));
        }
        return briefs;
    }

    /**
     * 批量建号用户名：{@code u + personId}（截断到 28 位，冲突时追加序号），保证唯一且不超过 32 位。
     *
     * @param personId       人员 ID
     * @param usedUsernames  已占用账号名集合（方法内会追加）
     * @return 可用账号名
     */
    /**
     * 批量建号用户名：姓名全拼，重名追加 01/02…，不可用汉字时回退人员ID规则。
     */
    private String nextBatchUsername(String personName, String personId, Set<String> usedUsernames) {
        return PinyinUsernameGenerator.generate(personName, personId, usedUsernames);
    }
}
