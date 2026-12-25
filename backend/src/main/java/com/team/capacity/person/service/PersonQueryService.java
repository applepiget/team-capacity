package com.team.capacity.person.service;

import com.team.capacity.common.api.PageResult;
import com.team.capacity.person.dto.PersonListQueryDTO;
import com.team.capacity.person.vo.CapacityPersonVO;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.person.vo.PersonStatsVO;
import com.team.capacity.person.vo.PersonVO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 人员查询服务：对 M-02/M-03/M-06 发布，其他模块不得直读 team_person。
 */
public interface PersonQueryService {

    /**
     * 人员列表分页查询。
     *
     * @param query 查询条件
     * @return 分页结果
     */
    PageResult<PersonVO> list(PersonListQueryDTO query);

    /**
     * 人员统计：在岗自有 / 在岗外援 / 计产能人数。
     *
     * @return 统计结果，无人员时三项均为 0
     */
    PersonStatsVO stats();

    /**
     * 按 ID 取人员详情，包含离场人员。
     *
     * @param personId 人员 ID
     * @return 不存在返回 null
     */
    PersonVO getById(String personId);

    /**
     * 批量取人员精简信息，单批不超过 500 个 ID。
     *
     * @param personIds 人员 ID 集合
     * @return 以 personId 为键的映射
     */
    Map<String, PersonBriefVO> mapByIds(Collection<String> personIds);

    /**
     * 按姓名批量取人员精简信息（M-06 导入用）。
     *
     * <p>返回<b>含离场人员</b>：导入需要区分「这个人不存在」与「这个人已离场」两种错误，
     * 只查在岗会把后者误报成前者，用户会以为自己名字写错了。</p>
     *
     * <p>姓名到人员的映射是唯一的，依据是 {@code uk_person_name}（姓名全局唯一，含离场）。
     * 正因为有这个唯一键，这里才能返回单值映射而不是 {@code List}。</p>
     *
     * @param personNames 姓名集合，内部 trim 后去重，单批 500 个
     * @return 以姓名为键的映射；不存在的姓名不出现在 map 中
     */
    Map<String, PersonBriefVO> mapByNames(Collection<String> personNames);

    /**
     * 在岗人员精简列表，供任务表单下拉。
     *
     * @return 按姓名升序的精简列表
     */
    List<PersonBriefVO> listActiveBrief();

    /**
     * 在岗自有人员精简列表，供 M-08 条线参评成员与负责人候选、M-05 账号建号与绑定候选使用（不含外援）。
     *
     * @return 按姓名升序的精简列表
     */
    List<PersonBriefVO> listActiveSelfBrief();

    /**
     * 全部人员精简列表（含离场 / 请假，按姓名升序），供 M-08 条线记录中心筛选与姓名展示。
     *
     * @return 全部人员精简列表
     */
    List<PersonBriefVO> listAllBrief();

    /**
     * 参与产能计算人数，产能公式的唯一取数口。
     *
     * @return 人数
     */
    int countCapacityPersons();

    /**
     * 计产能人员精简列表：在岗且计产能，按人员类型、姓名升序。
     *
     * <p>M-03 用它同时得到「计产能人数 P」与「负载表的人员集合」——
     * 两件事必须同源，否则会出现 P 与负载表行数不一致（见 {@code CapacityPersonVO} 说明）。</p>
     *
     * @return 人员列表，无人时返回空列表（不返回 null）
     */
    List<CapacityPersonVO> listCapacityPersons();
}
