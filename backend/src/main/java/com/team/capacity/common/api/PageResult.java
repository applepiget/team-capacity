package com.team.capacity.common.api;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 分页响应结构：{list, total, pageNo, pageSize}。
 *
 * @param <T> 列表元素类型
 */
@Data
public class PageResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 当前页数据，空页返回空列表而非 null */
    private List<T> list = new ArrayList<>();

    /** 满足条件的总行数 */
    private Long total;

    /** 当前页码，从 1 开始 */
    private Integer pageNo;

    /** 每页行数 */
    private Integer pageSize;

    public PageResult() {
    }

    public PageResult(List<T> list, Long total, Integer pageNo, Integer pageSize) {
        this.list = list == null ? new ArrayList<>() : list;
        this.total = total;
        this.pageNo = pageNo;
        this.pageSize = pageSize;
    }
}
