package com.team.capacity.auth.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.dto.RoleSaveDTO;
import com.team.capacity.auth.dto.RoleStatusDTO;
import com.team.capacity.auth.entity.RoleEntity;
import com.team.capacity.auth.entity.RolePermissionEntity;
import com.team.capacity.auth.entity.UserRoleEntity;
import com.team.capacity.auth.enums.DataScopeEnum;
import com.team.capacity.auth.enums.PermissionEnum;
import com.team.capacity.auth.enums.RoleEnum;
import com.team.capacity.auth.mapper.RoleMapper;
import com.team.capacity.auth.mapper.RolePermissionMapper;
import com.team.capacity.auth.mapper.UserRoleMapper;
import com.team.capacity.auth.service.ManageableAccountGuard;
import com.team.capacity.auth.service.RoleService;
import com.team.capacity.auth.vo.PermissionGroupVO;
import com.team.capacity.auth.vo.RoleDetailVO;
import com.team.capacity.auth.vo.RoleOptionVO;
import com.team.capacity.auth.vo.RoleVO;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.common.id.IdGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 角色与权限配置实现：内置角色保护、manager 锁定全权、权限全量重建、管理能力保护。
 */
@Slf4j
@Service
public class RoleServiceImpl implements RoleService {

    /** 角色编码格式：小写字母开头，2~32 位小写字母/数字/下划线 */
    private static final Pattern ROLE_CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{1,31}$");

    /** 自定义角色默认排序号 */
    private static final int CUSTOM_SORT_NO = 100;

    private final RoleMapper roleMapper;

    private final RolePermissionMapper rolePermissionMapper;

    private final UserRoleMapper userRoleMapper;

    private final ManageableAccountGuard manageableAccountGuard;

    public RoleServiceImpl(RoleMapper roleMapper, RolePermissionMapper rolePermissionMapper,
                           UserRoleMapper userRoleMapper, ManageableAccountGuard manageableAccountGuard) {
        this.roleMapper = roleMapper;
        this.rolePermissionMapper = rolePermissionMapper;
        this.userRoleMapper = userRoleMapper;
        this.manageableAccountGuard = manageableAccountGuard;
    }

    @Override
    public List<RoleVO> list() {
        List<RoleEntity> roles = roleMapper.selectList(Wrappers.<RoleEntity>lambdaQuery()
                .orderByAsc(RoleEntity::getSortNo).orderByAsc(RoleEntity::getRoleCode));
        if (roles.isEmpty()) {
            return Collections.emptyList();
        }
        List<UserRoleEntity> links = userRoleMapper.selectList(Wrappers.<UserRoleEntity>lambdaQuery());
        Map<String, Integer> userCounts = new HashMap<>();
        for (UserRoleEntity link : links) {
            userCounts.merge(link.getRoleId(), 1, Integer::sum);
        }
        List<RolePermissionEntity> permRows = rolePermissionMapper.selectList(Wrappers.<RolePermissionEntity>lambdaQuery());
        Map<String, Set<String>> granted = new HashMap<>();
        for (RolePermissionEntity row : permRows) {
            if (PermissionEnum.isConfigurable(row.getPermCode())) {
                granted.computeIfAbsent(row.getRoleId(), k -> new HashSet<>()).add(row.getPermCode());
            }
        }
        List<RoleVO> list = new ArrayList<>(roles.size());
        for (RoleEntity role : roles) {
            RoleVO vo = new RoleVO();
            vo.setRoleId(role.getId());
            vo.setRoleCode(role.getRoleCode());
            vo.setRoleName(role.getRoleName());
            vo.setDescription(role.getDescription());
            vo.setIsSystem(role.getIsSystem());
            vo.setDataScope(role.getDataScope());
            vo.setDataScopeDesc(dataScopeDesc(role.getDataScope()));
            vo.setStatus(role.getStatus());
            vo.setSortNo(role.getSortNo());
            vo.setUserCount(userCounts.getOrDefault(role.getId(), 0));
            if (isManagerRole(role)) {
                vo.setPermCount(PermissionEnum.configurableCodes().size());
            } else {
                vo.setPermCount(granted.getOrDefault(role.getId(), Collections.emptySet()).size());
            }
            list.add(vo);
        }
        return list;
    }

    @Override
    public RoleDetailVO detail(String roleId) {
        RoleEntity role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "角色不存在，请刷新");
        }
        RoleDetailVO vo = new RoleDetailVO();
        vo.setRoleId(role.getId());
        vo.setRoleCode(role.getRoleCode());
        vo.setRoleName(role.getRoleName());
        vo.setDescription(role.getDescription());
        vo.setIsSystem(role.getIsSystem());
        vo.setDataScope(role.getDataScope());
        vo.setStatus(role.getStatus());
        vo.setPermissionCodes(permissionCodesOf(role));
        return vo;
    }

    @Override
    public List<PermissionGroupVO> permissionTree() {
        Map<String, PermissionGroupVO> groups = new LinkedHashMap<>();
        for (PermissionEnum item : PermissionEnum.configurableList()) {
            PermissionGroupVO group = groups.computeIfAbsent(item.getGroupCode(), key -> {
                PermissionGroupVO created = new PermissionGroupVO();
                created.setGroupCode(item.getGroupCode());
                created.setGroupName(item.getGroupName());
                return created;
            });
            group.getPermissions().add(new PermissionGroupVO.PermissionItemVO(
                    item.getPermCode(), item.getPermName(), item.getDescription()));
        }
        return new ArrayList<>(groups.values());
    }

    @Override
    public List<RoleOptionVO> options() {
        List<RoleEntity> roles = roleMapper.selectList(Wrappers.<RoleEntity>lambdaQuery()
                .eq(RoleEntity::getStatus, 1)
                .orderByAsc(RoleEntity::getSortNo).orderByAsc(RoleEntity::getRoleCode));
        List<RoleOptionVO> list = new ArrayList<>(roles.size());
        for (RoleEntity role : roles) {
            list.add(new RoleOptionVO(role.getId(), role.getRoleCode(), role.getRoleName(), role.getIsSystem()));
        }
        return list;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoleDetailVO create(RoleSaveDTO dto) {
        String roleCode = StrUtil.trim(dto.getRoleCode());
        if (StrUtil.isBlank(roleCode) || !ROLE_CODE_PATTERN.matcher(roleCode).matches()) {
            throw new BizException(ErrorCode.PARAM_INVALID,
                    "角色编码须为小写字母开头，仅含小写字母、数字、下划线，长度 2~32 位");
        }
        List<RoleEntity> exists = roleMapper.selectList(Wrappers.<RoleEntity>lambdaQuery()
                .eq(RoleEntity::getRoleCode, roleCode));
        if (!exists.isEmpty()) {
            throw new BizException(ErrorCode.DUPLICATE, "角色编码已存在");
        }
        String roleName = validateRoleName(dto.getRoleName());
        String description = validateDescription(dto.getDescription());
        DataScopeEnum dataScope = DataScopeEnum.fromCode(dto.getDataScope());
        List<String> permissionCodes = validatePermissionCodes(dto.getPermissionCodes());

        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        RoleEntity role = new RoleEntity();
        role.setId(IdGenerator.nextId());
        role.setRoleCode(roleCode);
        role.setRoleName(roleName);
        role.setDescription(description);
        role.setIsSystem(0);
        role.setDataScope(dataScope.getCode());
        role.setStatus(1);
        role.setSortNo(CUSTOM_SORT_NO);
        role.setCreatedAt(now);
        role.setUpdatedAt(now);
        role.setCreatedBy(operator);
        role.setUpdatedBy(operator);
        roleMapper.insert(role);
        insertPermissions(role.getId(), permissionCodes, now, operator);
        log.info("新建角色 roleCode={} roleId={} permCount={} operator={}",
                roleCode, role.getId(), permissionCodes.size(), operator);
        return detail(role.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(RoleSaveDTO dto) {
        String roleId = StrUtil.trim(dto.getRoleId());
        if (StrUtil.isBlank(roleId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "角色 ID 不能为空");
        }
        RoleEntity role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "角色不存在，请刷新");
        }
        if (isManagerRole(role)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "系统管理员角色权限固定为全部，不可修改");
        }
        String roleName = validateRoleName(dto.getRoleName());
        String description = validateDescription(dto.getDescription());
        DataScopeEnum dataScope = DataScopeEnum.fromCode(dto.getDataScope());
        List<String> permissionCodes = validatePermissionCodes(dto.getPermissionCodes());

        LocalDateTime now = LocalDateTime.now();
        String operator = AuthContext.currentUserId();
        roleMapper.update(null, Wrappers.<RoleEntity>lambdaUpdate()
                .eq(RoleEntity::getId, role.getId())
                .set(RoleEntity::getRoleName, roleName)
                .set(RoleEntity::getDescription, description)
                .set(RoleEntity::getDataScope, dataScope.getCode())
                .set(RoleEntity::getUpdatedAt, now)
                .set(RoleEntity::getUpdatedBy, operator));
        rolePermissionMapper.delete(Wrappers.<RolePermissionEntity>lambdaQuery()
                .eq(RolePermissionEntity::getRoleId, role.getId()));
        insertPermissions(role.getId(), permissionCodes, now, operator);
        manageableAccountGuard.assertManageableExists();
        log.info("更新角色 roleCode={} roleId={} permCount={} operator={}",
                role.getRoleCode(), role.getId(), permissionCodes.size(), operator);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setStatus(RoleStatusDTO dto) {
        String roleId = StrUtil.trim(dto.getRoleId());
        if (StrUtil.isBlank(roleId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "角色 ID 不能为空");
        }
        Integer status = dto.getStatus();
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "角色状态只能为 1（启用）或 0（停用）");
        }
        RoleEntity role = roleMapper.selectById(roleId);
        if (role == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "角色不存在，请刷新");
        }
        if (Integer.valueOf(1).equals(role.getIsSystem())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "内置角色不可停用或启用");
        }
        if (status == 0) {
            long used = userRoleMapper.selectList(Wrappers.<UserRoleEntity>lambdaQuery()
                    .eq(UserRoleEntity::getRoleId, role.getId())).size();
            if (used > 0) {
                throw new BizException(ErrorCode.PARAM_INVALID,
                        "仍有 " + used + " 个账号使用该角色，请先调整账号角色");
            }
        }
        LocalDateTime now = LocalDateTime.now();
        roleMapper.update(null, Wrappers.<RoleEntity>lambdaUpdate()
                .eq(RoleEntity::getId, role.getId())
                .set(RoleEntity::getStatus, status)
                .set(RoleEntity::getUpdatedAt, now)
                .set(RoleEntity::getUpdatedBy, AuthContext.currentUserId()));
        manageableAccountGuard.assertManageableExists();
        log.info("角色{} roleCode={} operator={}", status == 1 ? "启用" : "停用", role.getRoleCode(),
                AuthContext.currentUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String roleId) {
        RoleEntity role = roleMapper.selectById(StrUtil.trim(roleId));
        if (role == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "角色不存在，请刷新");
        }
        if (Integer.valueOf(1).equals(role.getIsSystem())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "内置角色不可删除");
        }
        List<UserRoleEntity> links = userRoleMapper.selectList(Wrappers.<UserRoleEntity>lambdaQuery()
                .eq(UserRoleEntity::getRoleId, role.getId()));
        if (!links.isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID,
                    "仍有 " + links.size() + " 个账号使用该角色，请先调整账号角色");
        }
        rolePermissionMapper.delete(Wrappers.<RolePermissionEntity>lambdaQuery()
                .eq(RolePermissionEntity::getRoleId, role.getId()));
        roleMapper.deleteById(role.getId());
        log.info("删除自定义角色 roleCode={} roleId={} operator={}",
                role.getRoleCode(), role.getId(), AuthContext.currentUserId());
    }

    // ------------------------------------------------------------------ 内部方法

    private boolean isManagerRole(RoleEntity role) {
        return RoleEnum.MANAGER.getCode().equals(role.getRoleCode());
    }

    private String dataScopeDesc(String code) {
        for (DataScopeEnum item : DataScopeEnum.values()) {
            if (item.getCode().equals(code)) {
                return item.getDesc();
            }
        }
        return code;
    }

    private String validateRoleName(String raw) {
        String name = StrUtil.trim(raw);
        if (StrUtil.isBlank(name)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "角色名称不能为空");
        }
        if (name.length() > 50) {
            throw new BizException(ErrorCode.PARAM_INVALID, "角色名称不能超过 50 个字符");
        }
        return name;
    }

    private String validateDescription(String raw) {
        String description = StrUtil.trimToNull(raw);
        if (description != null && description.length() > 200) {
            throw new BizException(ErrorCode.PARAM_INVALID, "角色描述不能超过 200 个字符");
        }
        return description;
    }

    private List<String> validatePermissionCodes(List<String> raw) {
        Set<String> picked = new LinkedHashSet<>();
        if (raw != null) {
            for (String item : raw) {
                if (StrUtil.isBlank(item)) {
                    continue;
                }
                String code = item.trim();
                if (!PermissionEnum.isConfigurable(code)) {
                    throw new BizException(ErrorCode.PARAM_INVALID, "存在不合法的权限点：" + code);
                }
                picked.add(code);
            }
        }
        List<String> ordered = new ArrayList<>(picked.size());
        for (String code : PermissionEnum.configurableCodes()) {
            if (picked.contains(code)) {
                ordered.add(code);
            }
        }
        return ordered;
    }

    private List<String> permissionCodesOf(RoleEntity role) {
        if (isManagerRole(role)) {
            return new ArrayList<>(PermissionEnum.configurableCodes());
        }
        List<RolePermissionEntity> rows = rolePermissionMapper.selectList(Wrappers.<RolePermissionEntity>lambdaQuery()
                .eq(RolePermissionEntity::getRoleId, role.getId()));
        Set<String> granted = new HashSet<>();
        for (RolePermissionEntity row : rows) {
            if (PermissionEnum.isConfigurable(row.getPermCode())) {
                granted.add(row.getPermCode());
            }
        }
        List<String> ordered = new ArrayList<>(granted.size());
        for (String code : PermissionEnum.configurableCodes()) {
            if (granted.contains(code)) {
                ordered.add(code);
            }
        }
        return ordered;
    }

    private void insertPermissions(String roleId, List<String> codes, LocalDateTime now, String operator) {
        for (String code : codes) {
            RolePermissionEntity entity = new RolePermissionEntity();
            entity.setId(IdGenerator.nextId());
            entity.setRoleId(roleId);
            entity.setPermCode(code);
            entity.setCreatedAt(now);
            entity.setCreatedBy(operator);
            rolePermissionMapper.insert(entity);
        }
    }
}
