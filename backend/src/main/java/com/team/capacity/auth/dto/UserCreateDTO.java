package com.team.capacity.auth.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.Size;
import java.io.Serializable;
import java.util.List;

/**
 * 新建账号入参：账号、可空初始密码、可空绑定人员、至少一个角色。
 */
@Data
public class UserCreateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 登录账号：3~32 位小写字母/数字/下划线/点/连字符 */
    @NotBlank(message = "请输入账号")
    @Size(max = 32, message = "账号不能超过 32 个字符")
    private String username;

    /** 初始密码：留空由系统生成随机密码并一次性返回；填写须符合密码策略 */
    @Size(max = 64, message = "密码过长")
    private String password;

    /** 绑定人员 ID（可空；系统管理员可不绑） */
    private String personId;

    /** 角色 ID 列表，至少 1 个 */
    @NotEmpty(message = "请至少选择一个角色")
    private List<String> roleIds;

    /** 备注 */
    @Size(max = 200, message = "备注不能超过 200 个字符")
    private String remark;
}
