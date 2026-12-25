package com.team.capacity.exchange.domain;

import lombok.extern.slf4j.Slf4j;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;

/**
 * 下载响应写出：统一设响应头 + 写流。
 *
 * <p>{@code Content-Disposition} 用 RFC 5987 的 {@code filename*=UTF-8''}：
 * 中文文件名若直接写 {@code filename=任务导入模板.xlsx}，浏览器按 ISO-8859-1 解会变乱码。
 * 同时保留 ASCII 回退名，给不认 {@code filename*} 的老客户端。</p>
 *
 * <p>为什么要单独一个类：模板下载、任务导出、备份导出三条接口共用这段逻辑，
 * 各写一遍迟早出现「一条接口忘了设 Content-Type，浏览器把它当文本打开」。</p>
 */
@Slf4j
public final class DownloadWriter {

    /** xlsx 的 MIME 类型 */
    public static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** 百分号编码用的字符集 */
    private static final String UTF_8 = "UTF-8";

    /**
     * 写出 xlsx 二进制响应。
     *
     * @param response  HTTP 响应
     * @param fileName  下载显示的文件名（含扩展名），支持中文
     * @param content   文件内容
     * @param asciiName ASCII 回退名，如 {@code task-template.xlsx}
     * @throws IOException 写流失败（客户端断开等），由调用方决定是否记录
     */
    public void writeXlsx(HttpServletResponse response, String fileName, String asciiName, byte[] content)
            throws IOException {
        response.reset();
        response.setContentType(XLSX_CONTENT_TYPE);
        response.setCharacterEncoding(UTF_8);
        response.setHeader("Content-Disposition",
                "attachment; filename=\"" + asciiName + "\"; filename*=UTF-8''" + encode(fileName));
        response.setContentLength(content.length);
        try (OutputStream out = response.getOutputStream()) {
            out.write(content);
            out.flush();
        }
        log.info("文件下载完成：{}，{} 字节", fileName, content.length);
    }

    /**
     * RFC 5987 百分号编码。
     *
     * <p>{@code URLEncoder} 把空格编成 {@code +}，那是
     * {@code application/x-www-form-urlencoded} 的约定，放进 {@code filename*} 会被当成字面加号，
     * 所以要把 {@code +} 换回 {@code %20}。</p>
     *
     * @param text 原文
     * @return 编码结果
     */
    private String encode(String text) {
        try {
            return URLEncoder.encode(text, UTF_8).replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            // UTF-8 一定存在，这里不可达；真到了也宁可给个不带文件名的响应
            log.error("文件名编码失败：{}", text, e);
            return "download.xlsx";
        }
    }
}
