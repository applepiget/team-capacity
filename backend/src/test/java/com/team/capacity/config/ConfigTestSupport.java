package com.team.capacity.config;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.team.capacity.config.entity.CalendarDayEntity;
import com.team.capacity.config.entity.SettingEntity;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;

/**
 * 单测基类：初始化 MyBatis-Plus 的实体元数据缓存。
 *
 * <p>服务层用 Lambda 条件构造器（{@code CalendarDayEntity::getCalendarDate}），列名解析依赖
 * {@code TableInfo} 缓存。该缓存平时由 MyBatis 启动时写入，纯 Mockito 单测不会启动 MyBatis，
 * 因此这里手工注册，否则条件构造会抛「can not find lambda cache for this entity」。</p>
 *
 * <p>两个实体各用一个 namespace 注册：{@code TableInfo} 以实体类为键，但共享 assistant 会让
 * 后注册的实体覆盖前一个的配置，分开注册能避免这类串味。</p>
 */
abstract class ConfigTestSupport {

    @BeforeAll
    static void initTableInfoCache() {
        register(CalendarDayEntity.class, "com.team.capacity.config.mapper.CalendarDayMapper");
        register(SettingEntity.class, "com.team.capacity.config.mapper.SettingMapper");
    }

    private static void register(Class<?> entityClass, String namespace) {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        assistant.setCurrentNamespace(namespace);
        TableInfoHelper.initTableInfo(assistant, entityClass);
    }
}
