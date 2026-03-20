package com.xhtd.utils;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

@Slf4j
@Component
public class MultiLevelCacheClient {

    private StringRedisTemplate stringRedisTemplate;

    // Caffeine 本地缓存
    private Cache<String, Object> localCache;

    private final static ExecutorService THREAD_POOL = Executors.newFixedThreadPool(10);
    private final Random random = new Random();

    public MultiLevelCacheClient(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @PostConstruct
    public void init() {
        // 初始化 Caffeine 缓存
        // 最大 10000 条记录，过期时间 10 分钟
        this.localCache = Caffeine.newBuilder()
                .maximumSize(10000)
                .expireAfterWrite(10, TimeUnit.MINUTES)
                .build();
    }

    /**
     * 计算带随机偏移的过期时间
     * @param baseTTL 基础过期时间 (分钟)
     * @return 实际过期时间 (分钟)
     */
    private Long calculateRandomTTL(Long baseTTL) {
        long randomOffset = random.nextInt(Math.toIntExact(RedisConstants.MAX_RANDOM_OFFSET));
        return baseTTL + randomOffset;
    }

    /**
     * 设置缓存 (带随机过期时间)
     */
    public void setWithRandomTTL(String key, Object value, Long baseTime, TimeUnit unit) {
        Long ttlInMinutes = unit == TimeUnit.SECONDS ? baseTime / 60 : baseTime;
        Long actualTTL = calculateRandomTTL(ttlInMinutes);

        // 写入本地缓存
        localCache.put(key, value);

        // 写入 Redis
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), actualTTL, TimeUnit.MINUTES);
    }

    /**
     * 多级缓存查询
     * 1. 先查本地缓存
     * 2. 再查 Redis
     * 3. 最后查数据库
     */
    public <R, ID> R queryMultiLevel(String key, Class<R> type, ID _id, Function<ID, R> dbFallback, Long baseTime, TimeUnit unit) {
        // 1. 查询本地缓存
        Object localValue = localCache.getIfPresent(key);
        if (localValue != null) {
            log.debug("命中本地缓存：{}", key);
            if (localValue instanceof String && StrUtil.isBlank((String) localValue)) {
                return null; // 空值
            }
            return type.isInstance(localValue) ? type.cast(localValue) : JSONUtil.toBean(JSONUtil.toJsonStr(localValue), type);
        }

        // 2. 查询 Redis
        String jsonStr = stringRedisTemplate.opsForValue().get(key);
        if (StrUtil.isNotBlank(jsonStr)) {
            log.debug("命中 Redis 缓存：{}", key);
            R r = JSONUtil.toBean(jsonStr, type);
            // 回写本地缓存
            localCache.put(key, r);
            return r;
        }

        // 3. 查询数据库
        if (jsonStr != null) {
            // 命中空值
            return null;
        }

        log.info("未命中缓存，查询数据库：{}", key);
        R r = dbFallback.apply(_id);
        if (r == null) {
            // 缓存空值，防止穿透
            setWithRandomTTL(key, "", baseTime, unit);
            return null;
        }

        // 写入多级缓存
        setWithRandomTTL(key, r, baseTime, unit);
        return r;
    }

    /**
     * 删除多级缓存
     */
    public void deleteMultiLevel(String key) {
        localCache.invalidate(key);
        stringRedisTemplate.delete(key);
    }

    /**
     * 批量预热缓存
     */
    public void warmupCache(String key, Object value, Long baseTime, TimeUnit unit) {
        Long ttlInMinutes = unit == TimeUnit.SECONDS ? baseTime / 60 : baseTime;
        Long actualTTL = calculateRandomTTL(ttlInMinutes);

        // 同时写入本地缓存和 Redis
        localCache.put(key, value);
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), actualTTL, TimeUnit.MINUTES);
        log.info("缓存预热成功：key={}, TTL={}分钟", key, actualTTL);
    }
}
