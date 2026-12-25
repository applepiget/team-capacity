package com.team.capacity.person.controller;

import com.team.capacity.auth.annotation.RequirePermission;
import com.team.capacity.auth.constant.PermissionCodes;
import com.team.capacity.common.api.BatchResultVO;
import com.team.capacity.common.api.PageResult;
import com.team.capacity.common.api.Result;
import com.team.capacity.person.dto.PersonBatchDeleteDTO;
import com.team.capacity.person.dto.PersonBatchUpdateDTO;
import com.team.capacity.person.dto.PersonCreateDTO;
import com.team.capacity.person.dto.PersonDeleteDTO;
import com.team.capacity.person.dto.PersonListQueryDTO;
import com.team.capacity.person.dto.PersonUpdateDTO;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.service.PersonWriteService;
import com.team.capacity.person.vo.PersonStatsVO;
import com.team.capacity.person.vo.PersonVO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 人员档案入口：全部 POST，主键以字符串传递。
 *
 * <p>权限分三档：{@code list} 免鉴权（登录页下拉）、{@code stats} 登录即可、
 * 三个写接口仅系统管理员。角色校验由 {@code RoleInterceptor} 统一拦截，
 * 本类只声明 RequirePermission 不写 if 判断。</p>
 */
@RestController
@RequestMapping("/udp-aplt/team/person")
public class PersonController {

    private final PersonQueryService personQueryService;

    private final PersonWriteService personWriteService;

    public PersonController(PersonQueryService personQueryService,
                            PersonWriteService personWriteService) {
        this.personQueryService = personQueryService;
        this.personWriteService = personWriteService;
    }

    /**
     * 人员列表分页查询，登录页与管理页共用同一形状。
     *
     * @param query 查询条件，全部可缺省
     * @return 分页结果，空页返回空列表
     */
    @RequirePermission(PermissionCodes.PERSON_VIEW)
    @PostMapping("/list")
    public Result<PageResult<PersonVO>> list(@Valid @RequestBody(required = false) PersonListQueryDTO query) {
        return Result.ok(personQueryService.list(query == null ? new PersonListQueryDTO() : query));
    }

    /**
     * 人员统计：在岗自有 / 在岗外援 / 计产能人数。
     *
     * @return 三项统计，无人员时均为 0
     */
    @RequirePermission(PermissionCodes.PERSON_VIEW)
    @PostMapping("/stats")
    public Result<PersonStatsVO> stats() {
        return Result.ok(personQueryService.stats());
    }

    /**
     * 新增人员。
     *
     * @param createDTO 新增入参
     * @return 创建后的人员视图
     */
    @RequirePermission(PermissionCodes.PERSON_MANAGE)
    @PostMapping("/create")
    public Result<PersonVO> create(@Valid @RequestBody PersonCreateDTO createDTO) {
        return Result.ok(personWriteService.create(createDTO));
    }

    /**
     * 编辑人员，整体覆盖可编辑字段（含置离场 / 返聘）。
     *
     * @param updateDTO 编辑入参
     * @return 保存后的人员视图
     */
    @RequirePermission(PermissionCodes.PERSON_MANAGE)
    @PostMapping("/update")
    public Result<PersonVO> update(@Valid @RequestBody PersonUpdateDTO updateDTO) {
        return Result.ok(personWriteService.update(updateDTO));
    }

    /**
     * 删除人员：幂等，目标不存在返回成功；存在任务关联返回 1006。
     *
     * @param deleteDTO 目标人员
     * @return 无数据成功信封
     */
    @RequirePermission(PermissionCodes.PERSON_MANAGE)
    @PostMapping("/delete")
    public Result<Void> delete(@Valid @RequestBody PersonDeleteDTO deleteDTO) {
        personWriteService.delete(deleteDTO.getPersonId());
        return Result.ok();
    }

    /**
     * 批量删除人员：被任务引用的人员记入失败明细，其余继续删除（部分成功）。
     *
     * @param dto 人员 ID 集合
     * @return 批量结果
     */
    @RequirePermission(PermissionCodes.PERSON_MANAGE)
    @PostMapping("/batchDelete")
    public Result<BatchResultVO> batchDelete(@Valid @RequestBody PersonBatchDeleteDTO dto) {
        return Result.ok(personWriteService.batchDelete(dto.getPersonIds()));
    }

    /**
     * 批量编辑人员：只修改传入字段（类型 / 状态 / 计产能）。
     *
     * @param dto 人员 ID 集合与待修改字段
     * @return 批量结果
     */
    @RequirePermission(PermissionCodes.PERSON_MANAGE)
    @PostMapping("/batchUpdate")
    public Result<BatchResultVO> batchUpdate(@Valid @RequestBody PersonBatchUpdateDTO dto) {
        return Result.ok(personWriteService.batchUpdate(dto));
    }
}
