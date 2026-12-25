package com.team.capacity.auth.support;

import com.alibaba.fastjson.JSON;
import com.team.capacity.common.api.Result;
import lombok.extern.slf4j.Slf4j;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 拦截器直接输出统一信封：不抛异常，避免返回 HTML 错误页。
 */
@Slf4j
public final class AuthResponseWriter {

    private static final String CONTENT_TYPE = "application/json;charset=UTF-8";

    private AuthResponseWriter() {
    }

    /**
     * 写出失败信封，HTTP 状态保持 200。
     *
     * @param response 响应
     * @param code     业务码
     * @param msg      提示信息
     * @return 固定返回 false，便于 preHandle 直接 return
     */
    public static boolean write(HttpServletResponse response, int code, String msg) {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(CONTENT_TYPE);
        try {
            response.getWriter().write(JSON.toJSONString(Result.fail(code, msg)));
        } catch (IOException e) {
            log.error("写出鉴权失败响应异常，code={}", code, e);
        }
        return false;
    }
}
