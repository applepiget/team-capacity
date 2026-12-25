package com.team.capacity.line.service;

import com.team.capacity.line.dto.ComprehensiveQueryDTO;
import com.team.capacity.line.dto.LineOverviewQueryDTO;
import com.team.capacity.line.vo.ComprehensiveRankingVO;
import com.team.capacity.line.vo.LineOverviewVO;

/**
 * 条线排名查询服务（维度总览与综合排名；全部登录角色可查看）。
 */
public interface LineRankingService {

    /**
     * 维度总览：年度维度列表 + 所选维度全部参评成员排名。
     *
     * @param dto 年度与选中维度
     * @return 总览视图
     */
    LineOverviewVO overview(LineOverviewQueryDTO dto);

    /**
     * 综合排名：贡献度、构成、待评价成员与年度公式（支持年度/季度/月度周期）。
     *
     * @param dto 年度与周期入参
     * @return 综合排名视图
     */
    ComprehensiveRankingVO comprehensive(ComprehensiveQueryDTO dto);
}
