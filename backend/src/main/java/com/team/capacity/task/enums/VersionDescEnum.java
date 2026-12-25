package com.team.capacity.task.enums;

/**
 * 版本情况：仅两个选项，落库存文本值（team_task.version_desc）。
 *
 * <p>新建 / 编辑表单、任务列表筛选与导入模板共用这一份取值，禁止各处另写字面量。</p>
 */
public enum VersionDescEnum {

    /** 有版本 */
    HAS_VERSION("有版本"),

    /** 仅配合测试 */
    JOINT_TEST("仅配合测试");

    private final String desc;

    VersionDescEnum(String desc) {
        this.desc = desc;
    }

    public String getDesc() {
        return desc;
    }

    /**
     * 是否为「仅配合测试」。
     *
     * <p>业务规则：版本情况为「仅配合测试」时任务可没有负责人与参与人；
     * 「有版本」任务必须指定负责人与参与人（手工新建/编辑通道）。</p>
     *
     * @param value 版本情况文案（已 trim）
     * @return true 表示仅配合测试
     */
    public static boolean isJointTest(String value) {
        return JOINT_TEST.desc.equals(value);
    }

    /**
     * 判断文本是否为合法选项（按文案精确匹配）。
     *
     * @param value 待校验文本
     * @return true 合法
     */
    public static boolean isValid(String value) {
        if (value == null) {
            return false;
        }
        for (VersionDescEnum item : values()) {
            if (item.desc.equals(value)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 合法取值提示文案，用于校验错误信息与模板说明。
     *
     * @return 形如「有版本 / 仅配合测试」
     */
    public static String allowedText() {
        StringBuilder sb = new StringBuilder();
        for (VersionDescEnum item : values()) {
            if (sb.length() > 0) {
                sb.append(" / ");
            }
            sb.append(item.desc);
        }
        return sb.toString();
    }
}
