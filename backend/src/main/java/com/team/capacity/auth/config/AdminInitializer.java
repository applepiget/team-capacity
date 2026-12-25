package com.team.capacity.auth.config;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.team.capacity.auth.entity.RoleEntity;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.entity.UserRoleEntity;
import com.team.capacity.auth.enums.RoleEnum;
import com.team.capacity.auth.mapper.RoleMapper;
import com.team.capacity.auth.mapper.UserAccountMapper;
import com.team.capacity.auth.mapper.UserRoleMapper;
import com.team.capacity.auth.support.PasswordHasher;
import com.team.capacity.common.id.IdGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 启动初始化：校验 4 个内置角色存在；账号表为空时按环境变量创建初始系统管理员（绑定 manager 角色）。
 *
 * <p>fail-fast：迁移未执行或缺 TEAM_ADMIN_PASSWORD 时拒绝启动，禁止默认口令。</p>
 */
@Slf4j
@Component
public class AdminInitializer implements ApplicationRunner {

    /** 必须存在的内置角色编码 */
    private static final List<String> BUILTIN_CODES = Arrays.asList(
            RoleEnum.MANAGER.getCode(), RoleEnum.TEAM_LEADER.getCode(),
            RoleEnum.MEMBER.getCode(), RoleEnum.VIEWER.getCode());

    private final UserAccountMapper userAccountMapper;

    private final UserRoleMapper userRoleMapper;

    private final RoleMapper roleMapper;

    private final TeamAuthProperties properties;

    public AdminInitializer(UserAccountMapper userAccountMapper, UserRoleMapper userRoleMapper,
                            RoleMapper roleMapper, TeamAuthProperties properties) {
        this.userAccountMapper = userAccountMapper;
        this.userRoleMapper = userRoleMapper;
        this.roleMapper = roleMapper;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<RoleEntity> builtinRoles;
        long accountCount;
        try {
            builtinRoles = roleMapper.selectList(Wrappers.<RoleEntity>lambdaQuery()
                    .in(RoleEntity::getRoleCode, BUILTIN_CODES));
            accountCount = userAccountMapper.countAll();
        } catch (Exception e) {
            throw new IllegalStateException(
                    "账号权限相关表不可读，请先执行迁移脚本 database/migrations/20261222100000_create_team_auth.sql", e);
        }
        if (builtinRoles.size() < BUILTIN_CODES.size()) {
            throw new IllegalStateException(
                    "内置角色缺失（需 manager / team_leader / member / viewer），请先执行迁移脚本 20261222100000_create_team_auth.sql");
        }
        if (accountCount > 0) {
            return;
        }
        String password = StrUtil.trim(properties.getAdminPassword());
        if (StrUtil.isBlank(password)) {
            throw new IllegalStateException(
                    "账号表为空：请通过环境变量 TEAM_ADMIN_PASSWORD 配置初始管理员密码（首次登录后强制改密）");
        }
        String username = properties.getAdminUsername();
        String invalid = PasswordHasher.validate(password, username);
        if (invalid != null) {
            throw new IllegalStateException("TEAM_ADMIN_PASSWORD 不符合密码策略：" + invalid);
        }
        RoleEntity managerRole = null;
        for (RoleEntity role : builtinRoles) {
            if (RoleEnum.MANAGER.getCode().equals(role.getRoleCode())) {
                managerRole = role;
                break;
            }
        }
        if (managerRole == null) {
            throw new IllegalStateException("内置角色 manager 缺失，请先执行迁移脚本 20261222100000_create_team_auth.sql");
        }
        LocalDateTime now = LocalDateTime.now();
        UserAccountEntity admin = new UserAccountEntity();
        admin.setId(IdGenerator.nextId());
        admin.setUsername(username);
        admin.setPasswordHash(PasswordHasher.hash(password));
        admin.setStatus(1);
        admin.setMustChangePwd(1);
        admin.setTokenVersion(0);
        admin.setFailedCount(0);
        admin.setRemark("启动初始化管理员");
        admin.setCreatedAt(now);
        admin.setUpdatedAt(now);
        admin.setCreatedBy("system");
        admin.setUpdatedBy("system");
        userAccountMapper.insert(admin);

        UserRoleEntity link = new UserRoleEntity();
        link.setId(IdGenerator.nextId());
        link.setUserId(admin.getId());
        link.setRoleId(managerRole.getId());
        link.setCreatedAt(now);
        link.setCreatedBy("system");
        userRoleMapper.insert(link);
        log.info("已创建初始系统管理员账号 username={}（首次登录需修改密码）", username);
    }
}
