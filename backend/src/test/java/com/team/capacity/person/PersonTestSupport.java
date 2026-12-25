package com.team.capacity.person;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.team.capacity.person.entity.PersonEntity;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;

/**
 * 单测基类：初始化 MyBatis-Plus 的实体元数据缓存。
 *
 * <p>Service 层用 Lambda 条件构造器（{@code PersonEntity::getPersonName}），列名解析依赖
 * {@code TableInfo} 缓存。该缓存平时由 MyBatis 启动时写入，纯 Mockito 单测不会启动 MyBatis，
 * 因此这里手工注册一次，否则条件构造会抛
 * 「can not find lambda cache for this entity」。</p>
 */
abstract class PersonTestSupport {

    @BeforeAll
    static void initTableInfoCache() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        assistant.setCurrentNamespace("com.team.capacity.person.mapper.PersonMapper");
        TableInfoHelper.initTableInfo(assistant, PersonEntity.class);
    }
}
