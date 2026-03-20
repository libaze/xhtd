package com.xhtd.utils;

public class RedisConstants {
    public static final String LOGIN_CODE_KEY = "login:code:";
    public static final Long LOGIN_CODE_TTL = 2L;
    public static final String LOGIN_USER_KEY = "login:token:";
    public static final Long LOGIN_USER_TTL = 36000L;

    public static final Long CACHE_NULL_TTL = 2L;

    public static final Long CACHE_SHOP_TTL = 30L;
    public static final String CACHE_SHOP_KEY = "cache:shop:";

    public static final String LOCK_SHOP_KEY = "lock:shop:";
    public static final Long LOCK_SHOP_TTL = 10L;

    public static final String SECKILL_STOCK_KEY = "seckill:stock:";
    public static final String BLOG_LIKED_KEY = "blog:liked:";
    public static final String FEED_KEY = "feed:";
    public static final String SHOP_GEO_KEY = "shop:geo:";
    public static final String USER_SIGN_KEY = "sign:";

    // 布隆过滤器 Key
    public static final String BLOOM_FILTER_SHOP_KEY = "bloom:filter:shop";
    public static final String BLOOM_FILTER_VOUCHER_KEY = "bloom:filter:voucher";
    public static final String BLOOM_FILTER_BLOG_KEY = "bloom:filter:blog";

    // 缓存预热相关 Key
    public static final String HOT_SHOP_KEY = "hot:shop:";
    public static final String HOT_BLOG_KEY = "hot:blog:";
    public static final String HOT_VOUCHER_KEY = "hot:voucher:";

    // 缓存过期时间配置
    public static final Long SHOP_BASE_TTL = 30L;
    public static final Long BLOG_BASE_TTL = 30L;
    public static final Long VOUCHER_BASE_TTL = 60L;
    public static final Long MAX_RANDOM_OFFSET = 10L; // 最大随机偏移量 (分钟)

    // 缓存一致性相关常量
    public static final String CACHE_DELETE_TOPIC = "cache-delete-topic";
    public static final String CACHE_DELETE_DLQ = "cache-delete-dlq";
    public static final String MESSAGE_ID_SET_KEY = "cache:message:id:set";
    public static final String CONSUMED_MESSAGE_PREFIX = "cache:consumed:";

    // 消息重试配置
    public static final int MAX_RETRY_COUNT = 3;
    public static final long RETRY_INTERVAL_MS = 1000L;

    // 消息 ID 过期时间（用于幂等性校验，7 天）
    public static final long MESSAGE_ID_TTL_DAYS = 7L;

    // 秒杀相关常量
    public static final String SECKILL_ORDER_TOPIC = "seckill-order-topic";
    public static final String SECKILL_ORDER_DLQ = "seckill-order-dlq";
    public static final String SECKILL_ORDER_GROUP = "seckill-order-consumer-group";

    public static final String SECKILL_ORDER_KEY = "seckill:order:";
    public static final String SECKILL_LOCK_KEY = "seckill:lock:";

    // 限流相关常量
    public static final String RATE_LIMIT_PREFIX = "rate:limit:";
    public static final String RATE_LIMIT_IP_PREFIX = RATE_LIMIT_PREFIX + "ip:";
    public static final String RATE_LIMIT_USER_PREFIX = RATE_LIMIT_PREFIX + "user:";
    public static final String RATE_LIMIT_INTERFACE_PREFIX = RATE_LIMIT_PREFIX + "interface:";

}
