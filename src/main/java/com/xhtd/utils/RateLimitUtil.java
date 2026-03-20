package com.xhtd.utils;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Collections;

@Slf4j
public class RateLimitUtil {

    private static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT;

    static {
        RATE_LIMIT_SCRIPT = new DefaultRedisScript<>();
        RATE_LIMIT_SCRIPT.setLocation(new ClassPathResource("ratelimit.lua"));
        RATE_LIMIT_SCRIPT.setResultType(Long.class);
    }

    /**
     * 执行滑动窗口限流
     *
     * @param redisTemplate Redis 模板
     * @param key Redis Key
     * @param timeWindow 时间窗口 (秒)
     * @param maxRequests 最大请求数
     * @return true-限流，false-放行
     */
    public static boolean isRateLimited(StringRedisTemplate redisTemplate,
                                       String key,
                                       long timeWindow,
                                       long maxRequests) {
        try {
            Long result = redisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                Collections.singletonList(key),
                String.valueOf(System.currentTimeMillis()),
                String.valueOf(timeWindow),
                String.valueOf(maxRequests)
            );

            return result != null && result == 1;
        } catch (Exception e) {
            log.error("执行限流脚本异常，key={}", key, e);
            return false; // 异常情况默认放行
        }
    }
}
