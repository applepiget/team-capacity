package com.team.capacity.task;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.team.capacity.task.entity.TaskEntity;
import com.team.capacity.task.entity.TaskItemEntity;
import com.team.capacity.task.entity.TaskMemberEntity;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;

/**
 * 任务单测基类：初始化 MyBatis-Plus 的实体元数据缓存。
 *
 * <p>服务层用 Lambda 条件构造器（{@code TaskEntity::getPlanStartDate}），列名解析依赖
 * {@code TableInfo} 缓存；该缓存由 MyBatis 启动时写入，纯 Mockito 单测不会启动 MyBatis，
 * 因此手工注册一次，否则条件构造会抛「can not find lambda cache for this entity」。</p>
 */
abstract class TaskTestSupport {

    @BeforeAll
    static void initTableInfoCache() {
        register(TaskEntity.class, "com.team.capacity.task.mapper.TaskMapper");
        register(TaskMemberEntity.class, "com.team.capacity.task.mapper.TaskMemberMapper");
        register(TaskItemEntity.class, "com.team.capacity.task.mapper.TaskItemMapper");
    }

    private static void register(Class<?> entityClass, String namespace) {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        assistant.setCurrentNamespace(namespace);
        TableInfoHelper.initTableInfo(assistant, entityClass);
    }
}
