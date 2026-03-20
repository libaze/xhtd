package com.xhtd.utils;

import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import jakarta.annotation.Resource;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Slf4j
@Component
public class DistributedLockUtil {

    @Resource
    private RedissonClient redissonClient;

    /**
     * 执行加锁的业务逻辑
     * @param lockKey 锁的 key
     * @param businessLogic 业务逻辑
     * @param waitTime 等待时间
     * @param leaseTime 锁持有时间
     * @param unit 时间单位
     * @return 业务逻辑返回结果
     */
    public <T> T executeWithLock(String lockKey, Supplier<T> businessLogic,
                                  long waitTime, long leaseTime, TimeUnit unit) {
        RLock lock = redissonClient.getLock(lockKey);
        boolean isLocked = false;

        try {
            isLocked = lock.tryLock(waitTime, leaseTime, unit);
            if (isLocked) {
                log.debug("获取分布式锁成功：{}", lockKey);
                return businessLogic.get();
            } else {
                log.warn("获取分布式锁失败：{}", lockKey);
                throw new RuntimeException("获取锁失败，请稍后重试");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("获取分布式锁被中断：{}", lockKey, e);
            throw new RuntimeException("获取锁被中断", e);
        } finally {
            if (isLocked && lock.isHeldByCurrentThread()) {
                lock.unlock();
                log.debug("释放分布式锁：{}", lockKey);
            }
        }
    }

    /**
     * 执行加锁的业务逻辑（默认等待时间和租约时间）
     */
    public <T> T executeWithLock(String lockKey, Supplier<T> businessLogic) {
        return executeWithLock(lockKey, businessLogic, 10, 30, TimeUnit.SECONDS);
    }
}
