package com.team.capacity.auth.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 批量创建账号结果：每个账号的初始密码仅此响应返回一次。
 */
@Data
public class BatchCreateResultVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 创建数量 */
    private Integer created;

    /** 创建明细 */
    private List<AccountItem> accounts = new ArrayList<>();

    /**
     * 单个新建账号（账号名 + 人员姓名 + 初始密码）。
     */
    @Data
    public static class AccountItem implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 登录账号 */
        private String username;

        /** 人员姓名 */
        private String personName;

        /** 初始密码（一次性展示） */
        private String initialPassword;
    }
}
