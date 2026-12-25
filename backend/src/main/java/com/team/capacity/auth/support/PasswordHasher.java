package com.team.capacity.auth.support;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.BCrypt;

import java.security.SecureRandom;

/**
 * 密码哈希与策略工具：BCrypt（cost=10，自带随机盐）,不落库明文、不保存可逆密文。
 *
 * <p>策略：8~32 位，仅允许 ASCII 可见字符（字母、数字、常见英文符号），
 * 必须同时包含大写字母、小写字母、数字和特殊字符，不得与账号名相同。</p>
 */
public final class PasswordHasher {

    /** BCrypt 计算强度：约 50~100ms/次，抵御离线暴力破解 */
    private static final int COST = 10;

    /** 密码最小长度 */
    public static final int MIN_LENGTH = 8;

    /** 密码最大长度 */
    public static final int MAX_LENGTH = 32;

    /** 随机密码默认长度 */
    private static final int DEFAULT_RANDOM_LENGTH = 16;

    /** 随机密码大写字母池（去掉易混淆的 I O） */
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";

    /** 随机密码小写字母池（去掉易混淆的 l） */
    private static final String LOWER = "abcdefghijkmnpqrstuvwxyz";

    /** 随机密码数字池（去掉易混淆的 0 1） */
    private static final String DIGITS = "23456789";

    /** 随机密码特殊字符池（避开引号、反斜杠、空格与 shell 敏感符号） */
    private static final String SYMBOLS = "@#%_-+";

    /** 随机密码综合字符池 */
    private static final String POOL = UPPER + LOWER + DIGITS + SYMBOLS;

    private static final SecureRandom RANDOM = new SecureRandom();

    /** 账号不存在时的假校验哈希，避免通过响应时间枚举账号 */
    private static final String DUMMY_HASH = BCrypt.hashpw("dummy-password-for-timing-check", BCrypt.gensalt(COST));

    private PasswordHasher() {
    }

    /**
     * 生成 BCrypt 哈希。
     *
     * @param raw 明文密码
     * @return BCrypt 哈希串（60 字符，含盐）
     */
    public static String hash(String raw) {
        return BCrypt.hashpw(raw, BCrypt.gensalt(COST));
    }

    /**
     * 校验明文与哈希是否匹配；哈希为空或格式异常一律返回 false。
     *
     * @param raw  明文密码
     * @param hash BCrypt 哈希
     * @return true 表示匹配
     */
    public static boolean matches(String raw, String hash) {
        if (raw == null || StrUtil.isBlank(hash)) {
            return false;
        }
        try {
            return BCrypt.checkpw(raw, hash);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * 账号不存在时执行一次同等耗时的假校验（结果忽略），防止响应时间泄露账号是否存在。
     *
     * @param raw 明文密码
     */
    public static void dummyCheck(String raw) {
        try {
            BCrypt.checkpw(raw == null ? "" : raw, DUMMY_HASH);
        } catch (RuntimeException ignored) {
            // 假校验结果不参与业务判断
        }
    }

    /**
     * 生成随机强口令：必含大写字母、小写字母、数字和特殊字符，随机打乱顺序。
     *
     * @param length 长度，小于 8 时按 8 处理
     * @return 满足 {@link #validate(String, String)} 的随机强口令
     */
    public static String randomPassword(int length) {
        int len = Math.max(length, MIN_LENGTH);
        char[] chars = new char[len];
        chars[0] = UPPER.charAt(RANDOM.nextInt(UPPER.length()));
        chars[1] = LOWER.charAt(RANDOM.nextInt(LOWER.length()));
        chars[2] = DIGITS.charAt(RANDOM.nextInt(DIGITS.length()));
        chars[3] = SYMBOLS.charAt(RANDOM.nextInt(SYMBOLS.length()));
        for (int i = 4; i < len; i++) {
            chars[i] = POOL.charAt(RANDOM.nextInt(POOL.length()));
        }
        for (int i = len - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char tmp = chars[i];
            chars[i] = chars[j];
            chars[j] = tmp;
        }
        return new String(chars);
    }

    /**
     * 生成默认长度的随机强口令（16 位）。
     *
     * @return 随机强口令
     */
    public static String randomPassword() {
        return randomPassword(DEFAULT_RANDOM_LENGTH);
    }

    /**
     * 校验密码是否符合策略。
     *
     * @param password 待校验密码
     * @param username 所属账号名（可空；用于禁止与账号名相同）
     * @return null 表示通过；否则为错误提示
     */
    public static String validate(String password, String username) {
        if (password == null || password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
            return "密码长度须为 8 ~ 32 位";
        }
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSymbol = false;
        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if (c < 0x21 || c > 0x7E) {
                return "密码只能包含字母、数字和常见英文符号，不能包含空格或中文";
            }
            if (c >= 'A' && c <= 'Z') {
                hasUpper = true;
            } else if (c >= 'a' && c <= 'z') {
                hasLower = true;
            } else if (c >= '0' && c <= '9') {
                hasDigit = true;
            } else {
                hasSymbol = true;
            }
        }
        if (!hasUpper || !hasLower || !hasDigit || !hasSymbol) {
            StringBuilder missing = new StringBuilder();
            if (!hasUpper) {
                missing.append("大写字母、");
            }
            if (!hasLower) {
                missing.append("小写字母、");
            }
            if (!hasDigit) {
                missing.append("数字、");
            }
            if (!hasSymbol) {
                missing.append("特殊字符、");
            }
            missing.setLength(missing.length() - 1);
            return "强口令须同时包含大写字母、小写字母、数字和特殊字符，缺少：" + missing;
        }
        if (StrUtil.isNotBlank(username) && password.equalsIgnoreCase(StrUtil.trim(username))) {
            return "密码不能与账号名相同";
        }
        return null;
    }
}
