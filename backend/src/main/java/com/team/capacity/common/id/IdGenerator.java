package com.team.capacity.common.id;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.lang.Snowflake;

/**
 * 主键生成器：雪花算法，字符串输出，规避 JS 精度问题。
 */
public final class IdGenerator {

    /** 单实例，workerId 与 datacenterId 固定为 1（单机部署） */
    private static final Snowflake SNOWFLAKE = IdUtil.getSnowflake(1L, 1L);

    private IdGenerator() {
    }

    /**
     * 生成下一个主键。
     *
     * @return 19 位以内数字串
     */
    public static String nextId() {
        return SNOWFLAKE.nextIdStr();
    }
}
