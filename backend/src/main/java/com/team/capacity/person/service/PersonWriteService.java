package com.team.capacity.person.service;

import com.team.capacity.common.api.BatchResultVO;
import com.team.capacity.person.dto.PersonBatchUpdateDTO;
import com.team.capacity.person.dto.PersonCreateDTO;
import com.team.capacity.person.dto.PersonUpdateDTO;
import com.team.capacity.person.vo.PersonVO;

import java.util.List;

/**
 * 人员写服务：唯一写方，负责唯一性、引用校验与审计字段。
 */
public interface PersonWriteService {

    /**
     * 新增人员。
     *
     * @param createDTO 新增入参
     * @return 创建后的人员视图
     */
    PersonVO create(PersonCreateDTO createDTO);

    /**
     * 编辑人员，整体覆盖可编辑字段。
     *
     * @param updateDTO 编辑入参
     * @return 保存后的人员视图
     */
    PersonVO update(PersonUpdateDTO updateDTO);

    /**
     * 删除人员：无任务关联时物理删除，目标不存在视为成功。
     *
     * @param personId 人员 ID
     */
    void delete(String personId);

    /**
     * 批量删除人员：逐条校验引用，被任务引用的人员返回失败明细，其余继续删除（部分成功）。
     *
     * @param personIds 人员 ID 列表
     * @return 批量结果：成功条数与失败明细
     */
    BatchResultVO batchDelete(List<String> personIds);

    /**
     * 批量编辑人员：只修改传入的字段（类型 / 状态 / 计产能），未传字段保持不变。
     *
     * @param dto 人员 ID 集合与待修改字段
     * @return 批量结果：成功条数与不存在人员的失败明细
     */
    BatchResultVO batchUpdate(PersonBatchUpdateDTO dto);
}
