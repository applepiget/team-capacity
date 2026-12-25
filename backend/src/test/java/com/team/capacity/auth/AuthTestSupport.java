package com.team.capacity.auth;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.team.capacity.auth.config.TeamAuthProperties;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.auth.entity.RoleEntity;
import com.team.capacity.auth.entity.RolePermissionEntity;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.entity.UserRoleEntity;
import com.team.capacity.auth.enums.DataScopeEnum;
import com.team.capacity.auth.enums.RoleEnum;
import com.team.capacity.auth.vo.RoleBriefVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;

/**
 * 认证模块测试支撑：配置工厂、实体元数据缓存、登录身份构造。
 */
public final class AuthTestSupport {

    /** 合法的 32 位以上测试密钥，仅用于单测 */
    public static final String VALID_SECRET = "unit-test-secret-key-for-team-capacity-0001";

    private static volatile boolean cacheReady = false;

    private AuthTestSupport() {
    }

    /**
     * 构造已通过启动期校验的登录配置。
     *
     * @return 配置对象
     */
    public static TeamAuthProperties validProperties() {
        TeamAuthProperties properties = new TeamAuthProperties();
        properties.setSecret(VALID_SECRET);
        properties.setExpireHours(12);
        properties.setMaxFailed(5);
        properties.setLockMinutes(15);
        properties.validate();
        return properties;
    }

    /**
     * 初始化 MyBatis-Plus 实体元数据缓存（Lambda 条件构造依赖，纯 Mockito 单测不会启动 MyBatis）。
     * 幂等，可在多个测试类的 @BeforeAll 中重复调用。
     */
    public static synchronized void initEntityCaches() {
        if (cacheReady) {
            return;
        }
        register(UserAccountEntity.class, "com.team.capacity.auth.mapper.UserAccountMapper");
        register(RoleEntity.class, "com.team.capacity.auth.mapper.RoleMapper");
        register(RolePermissionEntity.class, "com.team.capacity.auth.mapper.RolePermissionMapper");
        register(UserRoleEntity.class, "com.team.capacity.auth.mapper.UserRoleMapper");
        cacheReady = true;
    }

    private static void register(Class<?> entityClass, String namespace) {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        assistant.setCurrentNamespace(namespace);
        TableInfoHelper.initTableInfo(assistant, entityClass);
    }

    /**
     * 构造数据范围 ALL 的账号身份（如系统管理员）。
     *
     * @param permissions 权限点
     * @return 登录身份
     */
    public static AuthUser allScopeUser(String... permissions) {
        return userBar(DataScopeEnum.ALL, null, permissions);
    }

    /**
     * 构造数据范围 OWN 的成员身份（绑定 personId）。
     *
     * @param personId    人员 ID
     * @param permissions 权限点
     * @return 登录身份
     */
    public static AuthUser ownScopeMember(String personId, String... permissions) {
        return userBar(DataScopeEnum.OWN, personId, permissions);
    }

    private static AuthUser userBar(DataScopeEnum scope, String personId, String... permissions) {
        AuthUser user = new AuthUser();
        user.setUserId("uid-" + (personId == null ? "admin" : personId));
        user.setUsername("test-user");
        user.setPersonId(personId);
        user.setPersonName(personId == null ? null : "测试人员");
        user.setDataScope(scope);
        user.setPermissions(new LinkedHashSet<>(Arrays.asList(permissions)));
        user.setRoles(new ArrayList<>(Arrays.asList(new RoleBriefVO("role_manager", RoleEnum.MANAGER.getCode(), "系统管理员"))));
        return user;
    }
}
