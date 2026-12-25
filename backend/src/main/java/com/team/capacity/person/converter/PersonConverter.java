package com.team.capacity.person.converter;

import com.team.capacity.person.entity.PersonEntity;
import com.team.capacity.person.enums.PersonStatusEnum;
import com.team.capacity.person.enums.PersonTypeEnum;
import com.team.capacity.person.vo.CapacityPersonVO;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.person.vo.PersonVO;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 人员实体与视图的转换：文案在此单点生成，前端不重算。
 */
public final class PersonConverter {

    /** 接口时间格式，全项目统一 */
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private PersonConverter() {
    }

    /**
     * 实体转完整视图。
     *
     * @param entity 人员实体，不能为 null
     * @return 视图对象
     */
    public static PersonVO toVO(PersonEntity entity) {
        PersonVO vo = new PersonVO();
        vo.setPersonId(entity.getId());
        vo.setPersonName(entity.getPersonName());
        vo.setPersonType(entity.getPersonType());
        vo.setPersonTypeDesc(PersonTypeEnum.descOf(entity.getPersonType()));
        vo.setStatus(entity.getStatus());
        vo.setStatusDesc(PersonStatusEnum.descOf(entity.getStatus()));
        vo.setCapacityFlag(entity.getCapacityFlag());
        vo.setRemark(entity.getRemark());
        vo.setUpdatedAt(formatTime(entity.getUpdatedAt()));
        return vo;
    }

    /**
     * 实体转精简视图。
     *
     * @param entity 人员实体
     * @return 精简视图
     */
    public static PersonBriefVO toBrief(PersonEntity entity) {
        return new PersonBriefVO(entity.getId(), entity.getPersonName(), entity.getStatus());
    }

    /**
     * 实体转计产能人员视图，供 M-03 负载表使用。
     *
     * @param entity 人员实体
     * @return 精简视图
     */
    public static CapacityPersonVO toCapacityPerson(PersonEntity entity) {
        return new CapacityPersonVO(
                entity.getId(),
                entity.getPersonName(),
                entity.getPersonType(),
                PersonTypeEnum.descOf(entity.getPersonType()));
    }

    /**
     * 时间格式化，null 原样返回 null。
     *
     * @param time 时间
     * @return yyyy-MM-dd HH:mm:ss
     */
    public static String formatTime(LocalDateTime time) {
        return time == null ? null : DATE_TIME_FORMATTER.format(time);
    }
}
