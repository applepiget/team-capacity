package com.team.capacity.common.health;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 健康检查专用 Mapper：只执行不依赖任何业务表的轻量探测 SQL。
 */
@Mapper
public interface HealthMapper {

    /**
     * 数据源连通性探测。
     *
     * @return 固定为 1
     */
    @Select("SELECT 1")
    int ping();
}
