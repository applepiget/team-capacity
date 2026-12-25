package com.team.capacity.line.support;

import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonBriefVO;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 条线记录查询公共支撑：分页参数、时间范围、姓名筛选与人员姓名映射。
 */
@Component
public class LineQuerySupport {

    /** 每页默认行数 */
    private static final int DEFAULT_PAGE_SIZE = 20;

    /** 单页上限 */
    private static final int MAX_PAGE_SIZE = 100;

    /** 时间格式 */
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern(LineConstants.TIME_PATTERN);

    private final PersonQueryService personQueryService;

    public LineQuerySupport(PersonQueryService personQueryService) {
        this.personQueryService = personQueryService;
    }

    /**
     * 解析页码与每页行数（pageNo ≥ 1、pageSize 1~100）。
     *
     * @param pageNo   入参页码
     * @param pageSize 入参每页条数
     * @return [pageNo, pageSize]
     */
    public int[] parsePage(Integer pageNo, Integer pageSize) {
        int no = pageNo == null ? 1 : pageNo;
        int size = pageSize == null ? DEFAULT_PAGE_SIZE : pageSize;
        if (no < 1) {
            throw new BizException(ErrorCode.PARAM_INVALID, "页码须大于 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(ErrorCode.PARAM_INVALID, "每页条数须为 1~100");
        }
        return new int[]{no, size};
    }

    /**
     * 解析时间筛选（闭区间）。
     *
     * @param text  时间文本
     * @param label 字段名（用于错误提示）
     * @return 时间；空白返回 null
     */
    public LocalDateTime parseTime(String text, String label) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(text.trim(), TIME_FMT);
        } catch (DateTimeParseException e) {
            throw new BizException(ErrorCode.PARAM_INVALID, label + "格式须为 yyyy-MM-dd HH:mm:ss");
        }
    }

    /**
     * 校验时间范围先后。
     *
     * @param start 开始时间
     * @param end   结束时间
     */
    public void checkRange(LocalDateTime start, LocalDateTime end) {
        if (start != null && end != null && start.isAfter(end)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "开始时间不能晚于结束时间");
        }
    }

    /**
     * 全部人员精简映射（含离场/请假），供记录姓名展示。
     *
     * @return 人员 ID → 精简信息
     */
    public Map<String, PersonBriefVO> personMap() {
        Map<String, PersonBriefVO> map = new LinkedHashMap<>();
        List<PersonBriefVO> persons = personQueryService.listAllBrief();
        if (persons != null) {
            for (PersonBriefVO p : persons) {
                if (p != null && p.getPersonId() != null) {
                    map.put(p.getPersonId(), p);
                }
            }
        }
        return map;
    }

    /**
     * 姓名模糊匹配的人员 ID 列表。
     *
     * @param name 姓名关键字（trim 后为空返回 null 表示不筛选）
     * @return 人员 ID 列表；无匹配返回空列表
     */
    public List<String> personIdsByName(String name) {
        String keyword = name == null ? null : name.trim();
        if (keyword == null || keyword.isEmpty()) {
            return null;
        }
        List<String> ids = new ArrayList<>();
        for (PersonBriefVO p : personQueryService.listAllBrief()) {
            if (p != null && p.getPersonName() != null && p.getPersonName().contains(keyword)) {
                ids.add(p.getPersonId());
            }
        }
        return ids;
    }

    /**
     * 姓名展示（找不到返回人员 ID 或空串）。
     *
     * @param map      人员映射
     * @param personId 人员 ID
     * @return 姓名或 ID
     */
    public String nameOf(Map<String, PersonBriefVO> map, String personId) {
        if (personId == null) {
            return "";
        }
        PersonBriefVO p = map.get(personId);
        return p == null || p.getPersonName() == null ? personId : p.getPersonName();
    }

    /**
     * 空分页结果（筛选无匹配人员时使用）。
     *
     * @param pageNo   页码
     * @param pageSize 每页行数
     * @param <T>      元素类型
     * @return 空分页
     */
    public <T> PageResult<T> emptyPage(int pageNo, int pageSize) {
        return new PageResult<>(new ArrayList<>(), 0L, pageNo, pageSize);
    }
}
