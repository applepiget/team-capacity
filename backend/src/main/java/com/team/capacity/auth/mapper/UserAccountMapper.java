package com.team.capacity.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.team.capacity.auth.entity.UserAccountEntity;
import com.team.capacity.auth.vo.UserStatsVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

/**
 * 登录账号数据访问：单表 CRUD + 登录失败计数原子更新（禁止 JOIN）。
 */
@Mapper
public interface UserAccountMapper extends BaseMapper<UserAccountEntity> {

    /**
     * 登录失败计数 +1；达到阈值时写入锁定截止时间（次数与锁定在同一语句内完成，避免并发丢失）。
     *
     * @param id          账号 ID
     * @param maxFailed   连续失败上限
     * @param lockUntil   本次失败若达阈值时的锁定截止时间（未达阈值时不生效）
     * @param now         当前时间
     * @return 影响行数
     */
    @Update("UPDATE team_user SET failed_count = failed_count + 1, "
            + "locked_until = CASE WHEN failed_count + 1 >= #{maxFailed} THEN #{lockUntil} ELSE locked_until END, "
            + "updated_at = #{now} WHERE id = #{id}")
    int incrementFailedCount(@Param("id") String id, @Param("maxFailed") int maxFailed,
                             @Param("lockUntil") LocalDateTime lockUntil, @Param("now") LocalDateTime now);

    /**
     * 登录成功：失败计数清零、解除锁定、记录最近登录时间。
     *
     * @param id  账号 ID
     * @param now 当前时间
     * @return 影响行数
     */
    @Update("UPDATE team_user SET failed_count = 0, locked_until = NULL, last_login_at = #{now}, "
            + "updated_at = #{now} WHERE id = #{id}")
    int resetFailedOnSuccess(@Param("id") String id, @Param("now") LocalDateTime now);

    /**
     * 账号总数（初始化管理员前判断账号表是否为空）。
     *
     * @return 行数
     */
    @Select("SELECT COUNT(*) FROM team_user")
    long countAll();

    /**
     * 账号统计：总数 / 启用 / 停用 / 待改密（概览卡片）。
     *
     * @return 统计视图
     */
    @Select("SELECT COUNT(*) AS total, "
            + "COALESCE(SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END), 0) AS enabled_count, "
            + "COALESCE(SUM(CASE WHEN status = 0 THEN 1 ELSE 0 END), 0) AS disabled_count, "
            + "COALESCE(SUM(CASE WHEN must_change_pwd = 1 THEN 1 ELSE 0 END), 0) AS must_change_pwd_count "
            + "FROM team_user")
    UserStatsVO selectStats();
}
