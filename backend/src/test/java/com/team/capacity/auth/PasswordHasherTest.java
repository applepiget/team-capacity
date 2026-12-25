package com.team.capacity.auth;

import com.team.capacity.auth.support.PasswordHasher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 密码哈希与强口令策略单测：BCrypt 加盐、不可逆、随机强口令满足四类必含策略。
 */
@DisplayName("M-05 密码哈希与强口令策略")
class PasswordHasherTest {

    /** 满足四类必含策略的测试口令 */
    private static final String VALID = "Abcd1234@";

    @Test
    @DisplayName("哈希不等于明文，同明文两次哈希不同（随机盐）")
    void shouldHashWithRandomSalt() {
        String hash1 = PasswordHasher.hash(VALID);
        String hash2 = PasswordHasher.hash(VALID);

        assertNotNull(hash1);
        assertNotEquals(VALID, hash1);
        assertTrue(hash1.startsWith("$2"), "应为 BCrypt 哈希串");
        assertNotEquals(hash1, hash2);
        assertTrue(PasswordHasher.matches(VALID, hash1));
        assertTrue(PasswordHasher.matches(VALID, hash2));
    }

    @Test
    @DisplayName("密码错误、哈希为空或异常返回 false")
    void shouldRejectWrongPassword() {
        String hash = PasswordHasher.hash(VALID);

        assertFalse(PasswordHasher.matches("Abcd1234", hash));
        assertFalse(PasswordHasher.matches(VALID, null));
        assertFalse(PasswordHasher.matches(VALID, ""));
        assertFalse(PasswordHasher.matches(VALID, "not-a-bcrypt-hash"));
    }

    @Test
    @DisplayName("系统生成的随机强口令为 16 位，四类必含，且两次不同")
    void shouldGenerateValidRandomPassword() {
        String p1 = PasswordHasher.randomPassword();
        String p2 = PasswordHasher.randomPassword();

        assertEquals(16, p1.length());
        assertNull(PasswordHasher.validate(p1, "someuser"), "系统生成口令须通过强口令策略");
        assertTrue(p1.matches(".*[A-Z].*"), "须含大写字母");
        assertTrue(p1.matches(".*[a-z].*"), "须含小写字母");
        assertTrue(p1.matches(".*[0-9].*"), "须含数字");
        assertTrue(p1.matches(".*[^A-Za-z0-9].*"), "须含特殊字符");
        assertNotEquals(p1, p2);
    }

    @Test
    @DisplayName("指定长度随机口令（>=8）同样满足强口令策略")
    void shouldGenerateValidRandomPasswordWithLength() {
        String p = PasswordHasher.randomPassword(10);
        assertEquals(10, p.length());
        assertNull(PasswordHasher.validate(p, "someuser"));
        assertEquals(8, PasswordHasher.randomPassword(4).length());
    }

    @Test
    @DisplayName("策略：8~32 位、ASCII 可见、大写/小写/数字/特殊字符四类必含、不能与账号名相同")
    void shouldValidatePolicy() {
        assertNull(PasswordHasher.validate(VALID, "admin"));
        assertNotNull(PasswordHasher.validate(null, "admin"));
        assertNotNull(PasswordHasher.validate("Ab1@", "admin"), "少于 8 位");
        assertNotNull(PasswordHasher.validate("Aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa1@", "admin"), "超过 32 位");
        assertNotNull(PasswordHasher.validate("gdrf3310@", "admin"), "缺少大写字母");
        assertNotNull(PasswordHasher.validate("GDRF3310@", "admin"), "缺少小写字母");
        assertNotNull(PasswordHasher.validate("Gdrfaaaa@", "admin"), "缺少数字");
        assertNotNull(PasswordHasher.validate("Abcd1234", "admin"), "缺少特殊字符");
        assertNotNull(PasswordHasher.validate("Gdrf 3310@", "admin"), "不允许空格");
        assertNotNull(PasswordHasher.validate("密码Abcd1234@", "admin"), "不允许中文");
        assertNotNull(PasswordHasher.validate("Admin123@", "Admin123@"), "不能与账号名相同（忽略大小写）");
    }

    @Test
    @DisplayName("账号不存在时的假校验不抛异常")
    void dummyCheckShouldNotThrow() {
        PasswordHasher.dummyCheck("whatever123");
        PasswordHasher.dummyCheck(null);
        assertTrue(true);
    }
}
