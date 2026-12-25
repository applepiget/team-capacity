package com.team.capacity.line.support;

import com.team.capacity.line.entity.LineSettingEntity;
import com.team.capacity.line.enums.LineRankingModeEnum;
import com.team.capacity.line.enums.TieBreakerEnum;
import com.team.capacity.line.enums.TieModeEnum;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 条线规则文本生成：公式文案与规则摘要的唯一实现（由年度配置生成）。
 */
public final class LineTexts {

    private LineTexts() {
    }

    /**
     * 贡献度公式文案。
     *
     * @param setting 年度配置
     * @return 例如「2026 年度：贡献度 = 主观评价分 × 50% + 客观得分 × 50%；客观得分 = 0.00 + 条线积分合计，限制在 0.00–100.00」
     */
    public static String formulaText(LineSettingEntity setting) {
        if (LineRankingModeEnum.fromCode(setting.getRankingMode()) == LineRankingModeEnum.POINT) {
            return setting.getStatYear() + " 年度：综合得分 = 主观得分 × " + setting.getSubjectiveWeight() + "%"
                    + " + 条线平均得分 × " + setting.getObjectiveWeight() + "%"
                    + "；得分 = 参评人数 − 名次 + 1（第 1 名 n 分、第 2 名 n−1 分），数值越大综合名次越靠前";
        }
        return setting.getStatYear() + " 年度：综合指数 = 主观评价名次 × " + setting.getSubjectiveWeight() + "%"
                + " + 条线平均名次 × " + setting.getObjectiveWeight() + "%；数值越小综合名次越靠前";
    }

    /**
     * 综合排名规则摘要（按年度配置的计算方式自动选择升序/降序文案）。
     *
     * @param setting 年度配置
     * @return 规则摘要
     */
    public static String ruleSummaryComprehensive(LineSettingEntity setting) {
        if (LineRankingModeEnum.fromCode(setting.getRankingMode()) == LineRankingModeEnum.POINT) {
            return ruleSummaryDesc(setting, "综合得分");
        }
        return ruleSummaryAsc(setting);
    }

    /**
     * 综合排名规则摘要（综合得分降序 + 同分辅助排序 + 并列名次方式）。
     *
     * @param setting 年度配置
     * @return 例如「按综合得分降序（越大越靠前）；同分依次按…；占位（1、2、2、4）」
     */
    public static String ruleSummaryDesc(LineSettingEntity setting, String label) {
        StringBuilder sb = new StringBuilder("按").append(label).append("降序（越大越靠前）；");
        List<TieBreakerEnum> breakers = parseBreakers(setting.getTieBreakers());
        if (breakers.isEmpty()) {
            sb.append("无同分辅助排序项，").append(label).append("相同并列；");
        } else {
            sb.append(label).append("相同依次按");
            for (int i = 0; i < breakers.size(); i++) {
                if (i > 0) {
                    sb.append("、");
                }
                sb.append(breakers.get(i).getDesc());
            }
            sb.append("；");
        }
        TieModeEnum mode = TieModeEnum.fromCode(setting.getTieMode());
        sb.append(mode == null ? TieModeEnum.COMPETITION.getDesc() : mode.getDesc());
        return sb.toString();
    }

    /**
     * 综合排名规则摘要（综合指数升序 + 同指数辅助排序 + 并列名次方式）。
     *
     * @param setting 年度配置
     * @return 例如「按综合指数升序（越小越靠前）；同分依次按…；占位（1、2、2、4）」
     */
    public static String ruleSummaryAsc(LineSettingEntity setting) {
        StringBuilder sb = new StringBuilder("按综合指数升序（越小越靠前）；");
        List<TieBreakerEnum> breakers = parseBreakers(setting.getTieBreakers());
        if (breakers.isEmpty()) {
            sb.append("无同分辅助排序项，综合指数相同并列；");
        } else {
            sb.append("综合指数相同依次按");
            for (int i = 0; i < breakers.size(); i++) {
                if (i > 0) {
                    sb.append("、");
                }
                sb.append(breakers.get(i).getDesc());
            }
            sb.append("；");
        }
        TieModeEnum mode = TieModeEnum.fromCode(setting.getTieMode());
        sb.append(mode == null ? TieModeEnum.COMPETITION.getDesc() : mode.getDesc());
        return sb.toString();
    }

    /**
     * 排名规则摘要（主排序 + 同分辅助排序 + 并列名次方式）。
     *
     * @param primaryLabel 主分数名称（如「条线积分」「贡献度」）
     * @param setting      年度配置
     * @return 规则摘要文案
     */
    public static String ruleSummary(String primaryLabel, LineSettingEntity setting) {
        StringBuilder sb = new StringBuilder("按").append(primaryLabel).append("降序；");
        List<TieBreakerEnum> breakers = parseBreakers(setting.getTieBreakers());
        if (breakers.isEmpty()) {
            sb.append("无同分辅助排序项，同分并列；");
        } else {
            sb.append("同分依次按");
            for (int i = 0; i < breakers.size(); i++) {
                if (i > 0) {
                    sb.append("、");
                }
                sb.append(breakers.get(i).getDesc());
            }
            sb.append("；");
        }
        TieModeEnum mode = TieModeEnum.fromCode(setting.getTieMode());
        sb.append(mode == null ? TieModeEnum.COMPETITION.getDesc() : mode.getDesc());
        return sb.toString();
    }

    /**
     * 解析辅助排序项编码串（逗号分隔）；非法项忽略。
     *
     * @param codes 编码串
     * @return 有序枚举列表
     */
    public static List<TieBreakerEnum> parseBreakers(String codes) {
        List<TieBreakerEnum> list = new ArrayList<>();
        if (codes == null || codes.trim().isEmpty()) {
            return list;
        }
        for (String part : codes.split(",")) {
            TieBreakerEnum item = TieBreakerEnum.fromCode(part.trim());
            if (item != null && !list.contains(item)) {
                list.add(item);
            }
        }
        return list;
    }

    /**
     * 拼接辅助排序项编码串（有序）。
     *
     * @param breakers 枚举列表
     * @return 逗号分隔串（可为空串）
     */
    public static String joinBreakers(List<TieBreakerEnum> breakers) {
        if (breakers == null || breakers.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (TieBreakerEnum item : breakers) {
            if (sb.length() > 0) {
                sb.append(",");
            }
            sb.append(item.name());
        }
        return sb.toString();
    }

    /**
     * 两位小数文本（null 按 0.00）。
     *
     * @param value 数值
     * @return 文本
     */
    public static String fixed2(BigDecimal value) {
        BigDecimal v = value == null ? BigDecimal.ZERO : value;
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
