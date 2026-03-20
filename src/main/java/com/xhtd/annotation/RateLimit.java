package com.xhtd.annotation;

import java.lang.annotation.*;

@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RateLimit {

    /**
     * 限流 Key 前缀，用于区分不同业务场景
     */
    String key() default "";

    /**
     * 时间窗口大小 (秒)
     */
    long timeWindow() default 60;

    /**
     * 时间窗口内最大请求数
     */
    long maxRequests() default 100;

    /**
     * 限流维度：IP/USER_ID/INTERFACE
     */
    LimitDimension dimension() default LimitDimension.IP;

    /**
     * 限流提示信息
     */
    String message() default "请求过于频繁，请稍后再试";

    enum LimitDimension {
        IP,        // 按 IP 限流
        USER_ID,   // 按用户 ID 限流
        INTERFACE  // 按接口限流
    }
}
