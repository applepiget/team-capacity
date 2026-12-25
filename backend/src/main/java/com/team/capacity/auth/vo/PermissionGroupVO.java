package com.team.capacity.auth.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 权限点分组视图：供角色权限页的权限树展示。
 */
@Data
public class PermissionGroupVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 分组编码 */
    private String groupCode;

    /** 分组名称 */
    private String groupName;

    /** 分组下的权限点 */
    private List<PermissionItemVO> permissions = new ArrayList<>();

    /**
     * 单个权限点（名称 + 编码 + 说明）。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PermissionItemVO implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 权限点编码 */
        private String permCode;

        /** 权限点名称 */
        private String permName;

        /** 权限点说明 */
        private String description;
    }
}
