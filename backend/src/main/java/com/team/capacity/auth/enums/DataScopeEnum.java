package com.team.capacity.auth.enums;

import cn.hutool.core.util.StrUtil;
import com.team.capacity.common.exception.BizException;
import com.team.capacity.common.exception.ErrorCode;

/**
 * 角色数据范围：决定「仅本人相关」任务写操作是否受归属限制。
 *
 * <p>账号绑定多个角色时，数据范围取最宽：任一角色为 {@link #ALL} 即为 {@link #ALL}。</p>
 */
public enum DataScopeEnum {

    /** 全部数据：可操作任意任务 */
    ALL("ALL", "全部数据"),

    /** 仅本人相关：编辑限本人负责的任务，状态流转与调整工作量限本人参与的任务 */
    OWN("OWN", "仅本人相关");

    private final String code;

    private final String desc;

    DataScopeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public String getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 按编码解析数据范围，非法值抛 1001。
     *
     * @param code 编码
     * @return 枚举
     */
    public static DataScopeEnum fromCode(String code) {
        String normalized = StrUtil.trim(code);
        for (DataScopeEnum item : values()) {
            if (item.code.equals(normalized)) {
                return item;
            }
        }
        throw new BizException(ErrorCode.PARAM_INVALID, "数据范围只能为 ALL 或 OWN");
    }
}
