package com.xhtd.aspect;

import com.xhtd.annotation.RateLimit;
import com.xhtd.dto.Result;
import com.xhtd.utils.RateLimitUtil;
import com.xhtd.utils.UserHolder;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;

@Aspect
@Component
@Slf4j
public class RateLimitAspect {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    private static final String RATE_LIMIT_KEY_PREFIX = "rate:limit:";

    @Around("@annotation(com.xhtd.annotation.RateLimit)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();

        // 获取注解信息
        RateLimit rateLimit = method.getAnnotation(RateLimit.class);
        if (rateLimit == null) {
            return joinPoint.proceed();
        }

        // 生成限流 Key
        String limitKey = buildRateLimitKey(rateLimit);

        // 执行限流检查
        boolean limited = RateLimitUtil.isRateLimited(
            stringRedisTemplate,
            limitKey,
            rateLimit.timeWindow(),
            rateLimit.maxRequests()
        );

        if (limited) {
            log.warn("请求被限流拦截：key={}, 维度={}, 窗口={}秒，最大请求数={}",
                    limitKey, rateLimit.dimension(), rateLimit.timeWindow(), rateLimit.maxRequests());
            return Result.fail(rateLimit.message());
        }

        // 放行请求
        return joinPoint.proceed();
    }

    /**
     * 构建限流 Key
     */
    private String buildRateLimitKey(RateLimit rateLimit) {
        StringBuilder keyBuilder = new StringBuilder(RATE_LIMIT_KEY_PREFIX);

        // 添加自定义 Key 前缀
        if (!rateLimit.key().isEmpty()) {
            keyBuilder.append(rateLimit.key()).append(":");
        }

        // 根据维度添加标识
        switch (rateLimit.dimension()) {
            case IP:
                String ip = getClientIp();
                keyBuilder.append("ip:").append(ip != null ? ip : "unknown");
                break;
            case USER_ID:
                Long userId = getUserId();
                keyBuilder.append("user:").append(userId != null ? userId : "anonymous");
                break;
            case INTERFACE:
                String uri = getRequestUri();
                keyBuilder.append("interface:").append(uri != null ? uri : "unknown");
                break;
            default:
                keyBuilder.append("default");
        }

        return keyBuilder.toString();
    }

    /**
     * 获取客户端 IP
     */
    private String getClientIp() {
        try {
            ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes == null) {
                return "unknown";
            }

            HttpServletRequest request = attributes.getRequest();
            String ip = request.getHeader("X-Forwarded-For");
            if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
                ip = request.getHeader("Proxy-Client-IP");
            }
            if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
                ip = request.getHeader("WL-Proxy-Client-IP");
            }
            if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
                ip = request.getRemoteAddr();
            }
            // 如果是多个代理，取第一个 IP
            if (ip != null && ip.contains(",")) {
                ip = ip.split(",")[0];
            }
            return ip;
        } catch (Exception e) {
            log.error("获取客户端 IP 失败", e);
            return "unknown";
        }
    }

    /**
     * 获取用户 ID
     */
    private Long getUserId() {
        try {
            return UserHolder.getUser().getId();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 获取请求 URI
     */
    private String getRequestUri() {
        try {
            ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes == null) {
                return "unknown";
            }
            HttpServletRequest request = attributes.getRequest();
            return request.getRequestURI();
        } catch (Exception e) {
            log.error("获取请求 URI 失败", e);
            return "unknown";
        }
    }
}
