package com.team.capacity.config.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.config.entity.SettingEntity;
import org.apache.ibatis.annotations.Mapper;

/**
 * 全局配置数据访问：单行表，只有按主键读改，无自定义 SQL。
 */
@Mapper
public interface SettingMapper extends BaseMapper<SettingEntity> {
}
