package com.team.capacity.auth.service;

import com.team.capacity.auth.dto.UserBindPersonDTO;
import com.team.capacity.auth.dto.UserCreateDTO;
import com.team.capacity.auth.dto.UserListQueryDTO;
import com.team.capacity.auth.dto.UserUpdateRolesDTO;
import com.team.capacity.auth.vo.BatchCreateResultVO;
import com.team.capacity.auth.vo.RoleBriefVO;
import com.team.capacity.auth.vo.UserAccountVO;
import com.team.capacity.auth.vo.UserCreateResultVO;
import com.team.capacity.auth.vo.UserResetPasswordVO;
import com.team.capacity.auth.vo.UserStatsVO;
import com.team.capacity.common.api.PageResult;

import java.util.List;

/**
 * 账号管理服务（需 account:manage）。
 */
public interface UserAccountService {

    /**
     * 账号分页列表（多角色标签、绑定人员姓名）。
     *
     * @param query 查询条件
     * @return 分页结果
     */
    PageResult<UserAccountVO> list(UserListQueryDTO query);

    /**
     * 新建账号：账号唯一、可空初始密码（留空生成随机密码一次性返回）、可空绑定人员、至少一个角色。
     *
     * @param dto 入参
     * @return 账号 ID 与一次性初始密码
     */
    UserCreateResultVO create(UserCreateDTO dto);

    /**
     * 修改账号角色（多选全量替换，允许空数组清空角色）。
     *
     * @param dto 入参
     * @return 修改后的角色列表
     */
    List<RoleBriefVO> updateRoles(UserUpdateRolesDTO dto);

    /**
     * 物理删除账号：级联清理角色关联，释放账号名与人员绑定；禁删当前登录账号与最后可管理账号。
     *
     * @param userId 账号 ID
     */
    void delete(String userId);

    /**
     * 重置密码：生成随机临时密码一次性返回，强制改密，令牌版本 +1。
     *
     * @param userId 账号 ID
     * @return 临时密码
     */
    UserResetPasswordVO resetPassword(String userId);

    /**
     * 启用 / 停用账号：不能停用自己；停用后旧令牌立即失效。
     *
     * @param userId 账号 ID
     * @param status 1 启用 / 0 停用
     */
    void setStatus(String userId, Integer status);

    /**
     * 批量创建：为尚未绑定账号的在岗人员创建 member 账号，随机初始密码一次性返回。
     *
     * @return 创建结果
     */
    BatchCreateResultVO batchCreate();

    /**
     * 账号统计（概览卡片）：总数、启用、停用、待改密。
     *
     * @return 统计视图
     */
    UserStatsVO stats();

    /**
     * 修改账号绑定人员（personId 为空表示解绑）；人员须在岗且未被其他账号绑定。
     *
     * @param dto 入参
     */
    void updatePerson(UserBindPersonDTO dto);
}
