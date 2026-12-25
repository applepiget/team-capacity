package com.team.capacity.task.enums;

/**
 * 里程碑类型。码值对外输出，与 PRD §7.1 的「里程碑 1 / 2 / 3」一一对应。
 *
 * <p>码值顺序即业务先后顺序（功能测试版 → 正式版 → 投产），排序时可直接按码值升序，
 * 不需要另建顺序表。</p>
 */
public enum MilestoneTypeEnum {

    /** 里程碑 1：功能测试版本交付 */
    FT(1, "功能测试版"),

    /** 里程碑 2：正式版本交付 */
    RELEASE(2, "正式版"),

    /** 里程碑 3：投产 */
    PROD(3, "投产");

    private final Integer code;

    private final String desc;

    MilestoneTypeEnum(Integer code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public Integer getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 码值转文案，未知值返回空串而非抛异常，供展示兜底。
     *
     * @param code 类型码
     * @return 文案
     */
    public static String descOf(Integer code) {
        for (MilestoneTypeEnum type : values()) {
            if (type.code.equals(code)) {
                return type.desc;
            }
        }
        return "";
    }
}
