package com.team.capacity.common.datasource;

import com.alibaba.druid.pool.DruidDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 数据源配置：Druid 1.2.28，连接参数走环境变量。
 */
@Configuration
public class DataSourceConfig {

    /** 初始连接数 */
    private static final int INITIAL_SIZE = 2;

    /** 最小空闲连接数 */
    private static final int MIN_IDLE = 2;

    /** 最大活跃连接数 */
    private static final int MAX_ACTIVE = 10;

    /**
     * 构建 Druid 数据源。
     *
     * @param url      连接串
     * @param username 用户名
     * @param password 密码
     * @return 数据源
     */
    @Bean(initMethod = "init", destroyMethod = "close")
    public DruidDataSource dataSource(@Value("${spring.datasource.url}") String url,
                                      @Value("${spring.datasource.username}") String username,
                                      @Value("${spring.datasource.password:}") String password) {
        DruidDataSource dataSource = new DruidDataSource();
        dataSource.setUrl(url);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        dataSource.setDriverClassName("com.mysql.cj.jdbc.Driver");
        dataSource.setInitialSize(INITIAL_SIZE);
        dataSource.setMinIdle(MIN_IDLE);
        dataSource.setMaxActive(MAX_ACTIVE);
        dataSource.setValidationQuery("SELECT 1");
        dataSource.setTestWhileIdle(true);
        return dataSource;
    }
}
