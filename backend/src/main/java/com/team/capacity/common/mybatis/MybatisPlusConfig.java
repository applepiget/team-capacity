package com.team.capacity.common.mybatis;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis-Plus 插件配置。
 *
 * <p>乐观锁只对带 {@code @Version} 注解的实体生效，目前仅任务主表使用；
 * {@code team_person} 没有该注解，因此 M-01「人员编辑后写胜出」的行为不受影响。</p>
 */
@Configuration
public class MybatisPlusConfig {

    /**
     * 乐观锁 + 分页插件。
     *
     * <p>乐观锁必须注册在分页之前：两个 InnerInterceptor 按顺序改写 SQL，
     * 顺序颠倒时「分页 + 版本号自增」叠加会算错影响行数。</p>
     *
     * @return 插件实例
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}
