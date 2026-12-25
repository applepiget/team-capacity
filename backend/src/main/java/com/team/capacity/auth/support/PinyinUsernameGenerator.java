package com.team.capacity.auth.support;

import cn.hutool.core.util.StrUtil;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 批量创建账号时的用户名生成器：姓名全拼 + 重名两位序号。
 *
 * <p>零新增 jar 依赖：使用内置静态码表 {@code pinyin/char_pinyin.txt}
 * （来源于 mozillazg/pinyin-data v0.16.2，MIT 许可，U+4E00~U+9FFF 去声调首读音）。</p>
 *
 * <p>规则：王二 → wanger；重名依次 wanger01、wanger02…；
 * 多音姓氏按姓氏字典优先（曾→zeng、单→shan、解→xie 等）；
 * 未命中码表的生僻字、拼音不足 3 位或超长时回退 {@code u + personId}。</p>
 */
public final class PinyinUsernameGenerator {

    /** 用户名最小长度（与 UserAccountServiceImpl.USERNAME_PATTERN 一致） */
    private static final int MIN_LENGTH = 3;

    /** 用户名最大长度（与 team_user.username varchar(32) 一致） */
    private static final int MAX_LENGTH = 32;

    /** 字符 → 去声调小写全拼 */
    private static final Map<Character, String> CHAR_PINYIN = loadCharPinyin();

    /** 常见多音单姓优先读音（覆盖码表默认首读音） */
    private static final Map<Character, String> SURNAME_PINYIN = buildSurnameDict();

    /** 常见复姓优先读音（匹配姓名前两字） */
    private static final Map<String, String> COMPOUND_SURNAME_PINYIN = buildCompoundSurnameDict();

    private PinyinUsernameGenerator() {
    }

    /**
     * 姓名转小写全拼，仅处理汉字；首字按姓氏字典优先，前两字按复姓字典优先。
     *
     * @param personName 人员姓名
     * @return 小写全拼；无有效汉字时返回空串
     */
    public static String toPinyin(String personName) {
        String name = StrUtil.trim(personName);
        if (StrUtil.isBlank(name)) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        String compound = name.length() >= 2 ? name.substring(0, 2) : "";
        String compoundPinyin = COMPOUND_SURNAME_PINYIN.get(compound);
        if (compoundPinyin != null) {
            sb.append(compoundPinyin);
        }
        for (int i = 0; i < name.length(); i++) {
            if (compoundPinyin != null && i < 2) {
                continue;
            }
            char c = name.charAt(i);
            String pin = (i == 0 && compoundPinyin == null) ? SURNAME_PINYIN.get(c) : null;
            if (pin == null) {
                pin = CHAR_PINYIN.get(c);
            }
            if (pin != null) {
                sb.append(pin);
            }
        }
        return sb.toString();
    }

    /**
     * 生成未占用的用户名：姓名全拼优先，冲突追加 01/02…，不可用时回退 {@code u + personId}。
     *
     * @param personName    人员姓名
     * @param personId      人员ID（回退用）
     * @param usedUsernames 已占用账号名集合，方法会写入本次生成结果
     * @return 合法且唯一的账号名
     */
    public static String generate(String personName, String personId, Set<String> usedUsernames) {
        String base = toPinyin(personName);
        Set<String> occupied = usedUsernames == null ? new HashSet<>() : usedUsernames;
        if (base.length() >= MIN_LENGTH && base.length() <= MAX_LENGTH - 2) {
            String candidate = base;
            int seq = 0;
            while (occupied.contains(candidate)) {
                seq++;
                candidate = base + String.format("%02d", seq);
                if (candidate.length() > MAX_LENGTH) {
                    break;
                }
            }
            if (candidate.length() <= MAX_LENGTH && !occupied.contains(candidate)) {
                occupied.add(candidate);
                return candidate;
            }
        }
        return generateFallback(personId, occupied);
    }

    /**
     * 无法由姓名拼音生成合法账号名时，回退到人员ID规则（与原实现一致）。
     */
    private static String generateFallback(String personId, Set<String> occupied) {
        String safeId = StrUtil.trimToEmpty(personId).replaceAll("[^a-zA-Z0-9_.-]", "");
        String base = "u" + safeId;
        if (base.length() > 28) {
            base = base.substring(0, 28);
        }
        String candidate = base;
        int seq = 1;
        while (occupied.contains(candidate)) {
            seq++;
            candidate = base + "_" + seq;
        }
        occupied.add(candidate);
        return candidate;
    }

    /**
     * 加载静态拼音码表；文件缺失或格式错误直接 fail-fast，禁止静默退化为无拼音能力。
     */
    private static Map<Character, String> loadCharPinyin() {
        Map<Character, String> map = new HashMap<>(22000);
        String resource = "pinyin/char_pinyin.txt";
        try (InputStream in = PinyinUsernameGenerator.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("缺少内置拼音码表资源：" + resource);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isEmpty() || line.charAt(0) == '#') {
                        continue;
                    }
                    int idx = line.indexOf('=');
                    if (idx <= 0) {
                        throw new IllegalStateException("拼音码表格式错误：" + line);
                    }
                    String pin = line.substring(0, idx);
                    String chars = line.substring(idx + 1);
                    for (int i = 0; i < chars.length(); i++) {
                        map.put(chars.charAt(i), pin);
                    }
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("读取内置拼音码表失败：" + resource, e);
        }
        if (map.size() < 20000) {
            throw new IllegalStateException("内置拼音码表汉字数异常：" + map.size());
        }
        return map;
    }

    /**
     * 常见多音单姓优先读音（姓名首位生效）。
     */
    private static Map<Character, String> buildSurnameDict() {
        Map<Character, String> dict = new HashMap<>();
        dict.put('曾', "zeng");
        dict.put('单', "shan");
        dict.put('解', "xie");
        dict.put('查', "zha");
        dict.put('仇', "qiu");
        dict.put('区', "ou");
        dict.put('朴', "piao");
        dict.put('盖', "ge");
        dict.put('覃', "qin");
        dict.put('翟', "zhai");
        dict.put('乐', "yue");
        dict.put('任', "ren");
        dict.put('华', "hua");
        dict.put('缪', "miao");
        dict.put('繁', "po");
        dict.put('荀', "xun");
        dict.put('郇', "xun");
        dict.put('过', "guo");
        dict.put('纪', "ji");
        dict.put('舒', "shu");
        dict.put('那', "na");
        dict.put('藏', "zang");
        dict.put('佟', "tong");
        dict.put('冼', "xian");
        dict.put('折', "she");
        dict.put('种', "chong");
        dict.put('祭', "zhai");
        dict.put('尉', "wei");
        return dict;
    }

    /**
     * 常见复姓读音（姓名前两字生效）。
     */
    private static Map<String, String> buildCompoundSurnameDict() {
        Map<String, String> dict = new HashMap<>();
        dict.put("欧阳", "ouyang");
        dict.put("司马", "sima");
        dict.put("上官", "shangguan");
        dict.put("诸葛", "zhuge");
        dict.put("司徒", "situ");
        dict.put("司空", "sikong");
        dict.put("夏侯", "xiahou");
        dict.put("尉迟", "yuchi");
        dict.put("公孙", "gongsun");
        dict.put("慕容", "murong");
        dict.put("令狐", "linghu");
        dict.put("皇甫", "huangfu");
        dict.put("东方", "dongfang");
        dict.put("独孤", "dugu");
        dict.put("南宫", "nangong");
        dict.put("万俟", "moqi");
        return dict;
    }
}
