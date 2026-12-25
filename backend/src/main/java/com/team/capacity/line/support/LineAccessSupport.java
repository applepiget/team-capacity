package com.team.capacity.line.support;

import com.team.capacity.auth.context.AuthContext;
import com.team.capacity.auth.context.AuthUser;
import com.team.capacity.auth.enums.RoleEnum;
import com.team.capacity.auth.service.AccountRoleQueryService;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;
import com.team.capacity.line.entity.LineEntity;
import com.team.capacity.person.enums.PersonStatusEnum;
import com.team.capacity.person.enums.PersonTypeEnum;
import com.team.capacity.person.service.PersonQueryService;
import com.team.capacity.person.vo.PersonBriefVO;
import com.team.capacity.person.vo.PersonVO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 条线身份与参评口径公共支撑：登录人、管理员/团队负责人判定、参评成员集合、负责人资格校验。
 *
 * <p>参评成员 = 在岗(1) ∩ 自有人员(1) ∩ 非团队负责人（由 auth 角色实时判定），外援不参与条线评价与加减分。</p>
 */
@Component
public class LineAccessSupport {

    /** 负责人状态：正常 */
    public static final String LEADER_OK = "OK";

    /** 负责人状态：待分配 */
    public static final String LEADER_UNASSIGNED = "UNASSIGNED";

    /** 负责人状态：不可用 */
    public static final String LEADER_UNAVAILABLE = "UNAVAILABLE";

    private final AccountRoleQueryService accountRoleQueryService;

    private final PersonQueryService personQueryService;

    public LineAccessSupport(AccountRoleQueryService accountRoleQueryService, PersonQueryService personQueryService) {
        this.accountRoleQueryService = accountRoleQueryService;
        this.personQueryService = personQueryService;
    }

    /**
     * 取当前登录人；未登录抛 1009。
     *
     * @return 登录身份
     */
    public AuthUser requireLogin() {
        AuthUser user = AuthContext.get();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录态失效，请重新登录");
        }
        return user;
    }

    /**
     * 是否系统管理员（manager 内置角色）。
     *
     * @param user 登录身份
     * @return true 表示管理员
     */
    public boolean isManager(AuthUser user) {
        return user != null && user.hasRole(RoleEnum.MANAGER.getCode());
    }

    /**
     * 是否团队负责人（auth 角色 team_leader）。
     *
     * @param user 登录身份
     * @return true 表示团队负责人
     */
    public boolean isTeamLeader(AuthUser user) {
        return user != null && user.hasRole(RoleEnum.TEAM_LEADER.getCode());
    }

    /**
     * 是否只读用户（auth 角色 viewer）。
     *
     * @param user 登录身份
     * @return true 表示只读用户
     */
    public boolean isViewer(AuthUser user) {
        return user != null && user.hasRole(RoleEnum.VIEWER.getCode());
    }

    /**
     * 仅系统管理员可执行，否则 1003。
     *
     * @param user 登录身份
     */
    public void requireManager(AuthUser user) {
        if (!isManager(user)) {
            throw new BizException(ErrorCode.NO_PERMISSION, "仅系统管理员可执行该操作");
        }
    }

    /**
     * 综合排名查看权限：系统管理员 / 团队负责人 / 只读用户可查看，团队成员不可见。
     *
     * @param user 登录身份
     */
    public void requireComprehensiveAccess(AuthUser user) {
        if (!isManager(user) && !isTeamLeader(user) && !isViewer(user)) {
            throw new BizException(ErrorCode.NO_PERMISSION, "综合排名仅系统管理员、团队负责人与只读用户可查看");
        }
    }

    /**
     * 当前账号绑定的人员 ID（trim 后为空返回 null）。
     *
     * @param user 登录身份
     * @return 人员 ID 或 null
     */
    public String personIdOf(AuthUser user) {
        if (user == null || user.getPersonId() == null) {
            return null;
        }
        String trimmed = user.getPersonId().trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 当前参评成员（在岗、自有、非团队负责人），按姓名稳定排序。
     *
     * @return 参评成员列表（无则空列表）
     */
    public List<PersonBriefVO> participants() {
        List<PersonBriefVO> active = personQueryService.listActiveSelfBrief();
        List<PersonBriefVO> list = new ArrayList<>();
        if (active == null || active.isEmpty()) {
            return list;
        }
        Set<String> leaders = new HashSet<>(accountRoleQueryService.listPersonIdsByRole(RoleEnum.TEAM_LEADER.getCode()));
        for (PersonBriefVO p : active) {
            if (p == null || p.getPersonId() == null) {
                continue;
            }
            if (leaders.contains(p.getPersonId())) {
                continue;
            }
            list.add(p);
        }
        list.sort(Comparator.comparing(PersonBriefVO::getPersonName, Comparator.nullsLast(String::compareTo))
                .thenComparing(PersonBriefVO::getPersonId, Comparator.nullsLast(String::compareTo)));
        return list;
    }

    /**
     * 规范化负责人 ID：空白视为未分配（返回 null）；非空时校验必须是当前参评成员。
     *
     * @param leaderPersonId 负责人人员 ID 入参
     * @return 规范化后的人员 ID 或 null（待分配）
     */
    public String normalizeLeader(String leaderPersonId) {
        if (leaderPersonId == null) {
            return null;
        }
        String pid = leaderPersonId.trim();
        if (pid.isEmpty()) {
            return null;
        }
        PersonVO person = personQueryService.getById(pid);
        if (person == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "负责人不存在");
        }
        if (PersonStatusEnum.LEAVE.getCode().equals(person.getStatus())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "请假人员不能担任条线负责人");
        }
        if (!PersonStatusEnum.ON_DUTY.getCode().equals(person.getStatus())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "离场人员不能担任条线负责人");
        }
        if (!PersonTypeEnum.SELF.getCode().equals(person.getPersonType())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "外援人员不能担任条线负责人");
        }
        if (accountRoleQueryService.isTeamLeader(pid)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "团队负责人不能担任条线负责人");
        }
        return pid;
    }

    /**
     * 取负责人状态与文案。
     *
     * @param line         维度
     * @param participants 当前参评成员（personId 集合）
     * @return [state, stateText]
     */
    public String[] leaderState(LineEntity line, Map<String, PersonBriefVO> participants) {
        String leaderId = line.getLeaderPersonId();
        if (leaderId == null || leaderId.trim().isEmpty()) {
            return new String[]{LEADER_UNASSIGNED, "待分配负责人"};
        }
        PersonBriefVO participant = participants.get(leaderId);
        if (participant == null) {
            return new String[]{LEADER_UNAVAILABLE, "负责人不可用，请重新分配"};
        }
        return new String[]{LEADER_OK, "负责人：" + participant.getPersonName()};
    }
}
