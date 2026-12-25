package com.team.capacity.auth.config;

import com.alibaba.fastjson.support.config.FastJsonConfig;
import com.alibaba.fastjson.support.spring.FastJsonHttpMessageConverter;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.team.capacity.auth.interceptor.AuthInterceptor;
import com.team.capacity.auth.interceptor.PermissionInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

/**
 * Web 配置：注册认证/权限拦截器，统一使用 FastJSON 序列化响应。
 */
@Configuration
public class AuthWebConfig implements WebMvcConfigurer {

    /** 认证拦截器顺序：必须先于授权 */
    private static final int AUTH_ORDER = 10;

    /** 权限拦截器顺序 */
    private static final int PERMISSION_ORDER = 20;

    private final AuthInterceptor authInterceptor;

    private final PermissionInterceptor permissionInterceptor;

    public AuthWebConfig(AuthInterceptor authInterceptor, PermissionInterceptor permissionInterceptor) {
        this.authInterceptor = authInterceptor;
        this.permissionInterceptor = permissionInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/udp-aplt/**")
                .order(AUTH_ORDER);
        registry.addInterceptor(permissionInterceptor)
                .addPathPatterns("/udp-aplt/**")
                .order(PERMISSION_ORDER);
    }

    @Override
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        FastJsonHttpMessageConverter converter = new FastJsonHttpMessageConverter();
        FastJsonConfig config = new FastJsonConfig();
        config.setCharset(StandardCharsets.UTF_8);
        // 保留 null 字段，保证失败信封中 data 显式输出为 null
        config.setSerializerFeatures(SerializerFeature.WriteMapNullValue,
                SerializerFeature.DisableCircularReferenceDetect);
        converter.setFastJsonConfig(config);
        converter.setSupportedMediaTypes(Collections.singletonList(MediaType.APPLICATION_JSON));
        converters.add(0, converter);
    }
}
