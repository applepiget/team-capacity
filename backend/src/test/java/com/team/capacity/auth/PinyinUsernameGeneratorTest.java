package com.team.capacity.auth;

import com.team.capacity.auth.support.PinyinUsernameGenerator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 批量建号用户名生成规则单测：姓名拼音、重名序号、多音姓氏与回退策略。
 */
@DisplayName("M-05 批量建号姓名拼音用户名")
class PinyinUsernameGeneratorTest {

    @Test
    @DisplayName("姓名转小写全拼：王二 → wanger，含非汉字字符自动忽略")
    void shouldConvertNameToPinyin() {
        assertEquals("wanger", PinyinUsernameGenerator.toPinyin("王二"));
        assertEquals("zhangsan", PinyinUsernameGenerator.toPinyin("张三"));
        assertEquals("wangerming", PinyinUsernameGenerator.toPinyin("王 二·明"));
        assertEquals("", PinyinUsernameGenerator.toPinyin("  "));
    }

    @Test
    @DisplayName("重名依次追加 01、02、03，并登记为已占用")
    void shouldAppendSequenceForDuplicateNames() {
        Set<String> used = new HashSet<>();
        assertEquals("wanger", PinyinUsernameGenerator.generate("王二", "p1", used));
        assertEquals("wanger01", PinyinUsernameGenerator.generate("王二", "p2", used));
        assertEquals("wanger02", PinyinUsernameGenerator.generate("王二", "p3", used));
        assertEquals(3, used.size());
        assertTrue(used.contains("wanger02"));
    }

    @Test
    @DisplayName("多音姓氏优先字典：曾/单/解/查/仇/区/朴")
    void shouldUseSurnameDictionary() {
        assertEquals("zengsan", PinyinUsernameGenerator.toPinyin("曾三"));
        assertEquals("shansan", PinyinUsernameGenerator.toPinyin("单三"));
        assertEquals("xiesan", PinyinUsernameGenerator.toPinyin("解三"));
        assertEquals("zhasan", PinyinUsernameGenerator.toPinyin("查三"));
        assertEquals("qiusan", PinyinUsernameGenerator.toPinyin("仇三"));
        assertEquals("ousan", PinyinUsernameGenerator.toPinyin("区三"));
        assertEquals("piaosan", PinyinUsernameGenerator.toPinyin("朴三"));
    }

    @Test
    @DisplayName("常见复姓优先：欧阳/司马/诸葛/尉迟")
    void shouldUseCompoundSurnameDictionary() {
        assertEquals("ouyangnana", PinyinUsernameGenerator.toPinyin("欧阳娜娜"));
        assertEquals("simayi", PinyinUsernameGenerator.toPinyin("司马懿"));
        assertEquals("zhugeliang", PinyinUsernameGenerator.toPinyin("诸葛亮"));
        assertEquals("yuchigong", PinyinUsernameGenerator.toPinyin("尉迟恭"));
    }

    @Test
    @DisplayName("拼音不足 3 位、无有效汉字或超长时回退 u+personId")
    void shouldFallbackWhenPinyinInvalid() {
        Set<String> used = new HashSet<>();
        assertEquals("up1", PinyinUsernameGenerator.generate("李", "p1", used));
        assertEquals("up2", PinyinUsernameGenerator.generate("?", "p2", used));
        assertEquals("up3", PinyinUsernameGenerator.generate("", "p3", used));
        String tooLong = "王二三四五六七八九十一二三四五六七八九十一二三四五六七八九十";
        assertEquals("up4", PinyinUsernameGenerator.generate(tooLong, "p4", used));
        assertEquals(4, used.size());
    }

    @Test
    @DisplayName("回退规则遇占用时追加 _2、_3")
    void shouldAppendSequenceOnFallback() {
        Set<String> used = new HashSet<>();
        assertEquals("up1", PinyinUsernameGenerator.generate("李", "p1", used));
        assertEquals("up1_2", PinyinUsernameGenerator.generate("李", "p1", used));
        assertEquals("up1_3", PinyinUsernameGenerator.generate("李", "p1", used));
    }
}
