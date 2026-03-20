package com.xhtd.service.impl;

import cn.hutool.json.JSONUtil;
import com.xhtd.dto.CacheOperationMessage;
import com.xhtd.service.ICacheConsistencyService;
import com.xhtd.utils.MultiLevelCacheClient;
import com.xhtd.utils.RedisConstants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class CacheConsistencyServiceImpl implements ICacheConsistencyService {

    @Resource
    private KafkaTemplate<String, String> kafkaTemplate;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private MultiLevelCacheClient multiLevelCacheClient;

    /**
     * 发送缓存删除消息到 Kafka
     */
    @Override
    public void sendCacheDeleteMessage(String cacheKey, String dataType, Long dataId) {
        CacheOperationMessage message = CacheOperationMessage.create(
            "DELETE", cacheKey, dataType, dataId
        );

        String messageJson = JSONUtil.toJsonStr(message);

        try {
            kafkaTemplate.send(RedisConstants.CACHE_DELETE_TOPIC, message.getMessageId(), messageJson);
            log.info("发送缓存删除消息成功：topic={}, key={}, dataId={}",
                    RedisConstants.CACHE_DELETE_TOPIC, cacheKey, dataId);
        } catch (Exception e) {
            log.error("发送缓存删除消息失败：key={}, dataId={}", cacheKey, dataId, e);
            throw new RuntimeException("发送缓存删除消息失败", e);
        }
    }

    /**
     * 消费缓存删除消息（带幂等性校验）
     */
    @KafkaListener(topics = RedisConstants.CACHE_DELETE_TOPIC, groupId = "${spring.kafka.consumer.group-id}")
    public void consumeCacheDeleteMessage(@Payload String messageJson,
                                          @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                          @Header(KafkaHeaders.OFFSET) long offset) {
        log.info("收到缓存删除消息：topic={}, offset={}, message={}", topic, offset, messageJson);

        processCacheDeleteMessage(messageJson);
    }

    /**
     * 处理死信队列消息
     */
    @KafkaListener(topics = RedisConstants.CACHE_DELETE_DLQ, groupId = "dlq-consumer-group")
    public void handleDeadLetterMessage(String messageJson) {
        log.warn("收到死信队列消息，需要人工介入处理：{}", messageJson);

        processCacheDeleteMessage(messageJson);
    }

    /**
     * 内部方法：处理缓存删除消息
     * @param messageJson 消息 JSON 字符串
     */
    private void processCacheDeleteMessage(String messageJson) {
        CacheOperationMessage message = JSONUtil.toBean(messageJson, CacheOperationMessage.class);

        // 幂等性校验：检查消息是否已消费
        if (!isMessageNotConsumed(message.getMessageId())) {
            log.warn("消息已消费，跳过处理：messageId={}", message.getMessageId());
            return;
        }

        try {
            // 执行缓存删除操作
            boolean deleteSuccess = deleteCache(message);

            if (deleteSuccess) {
                // 标记消息已消费
                markMessageAsConsumed(message.getMessageId());
                log.info("缓存删除成功：messageId={}, key={}", message.getMessageId(), message.getCacheKey());
            } else {
                // 删除失败，抛出异常触发重试
                throw new RuntimeException("缓存删除失败：" + message.getCacheKey());
            }

        } catch (Exception e) {
            log.error("消费缓存删除消息失败：messageId={}, key={}",
                    message.getMessageId(), message.getCacheKey(), e);

            // 更新重试次数
            message.setRetryCount(message.getRetryCount() + 1);

            if (message.getRetryCount() >= RedisConstants.MAX_RETRY_COUNT) {
                // 达到最大重试次数，记录日志，消息会被自动发送到死信队列
                log.error("消息重试失败，将发送到死信队列：messageId={}, retryCount={}",
                        message.getMessageId(), message.getRetryCount());
                throw new RuntimeException("达到最大重试次数", e);
            } else {
                // 继续重试
                log.info("准备重试第 {} 次：messageId={}", message.getRetryCount(), message.getMessageId());
                throw new RuntimeException("重试删除缓存", e);
            }
        }
    }

    /**
     * 手动重试失败的缓存删除
     */
    @Override
    public void retryFailedCacheDelete(String cacheKey, String dataType, Long dataId) {
        log.info("手动重试缓存删除：key={}, dataId={}", cacheKey, dataId);

        try {
            multiLevelCacheClient.deleteMultiLevel(cacheKey);
            log.info("手动重试成功：key={}", cacheKey);
        } catch (Exception e) {
            log.error("手动重试失败：key={}", cacheKey, e);
            throw new RuntimeException("手动重试缓存删除失败", e);
        }
    }

    /**
     * 执行缓存删除操作
     */
    private boolean deleteCache(CacheOperationMessage message) {
        try {
            multiLevelCacheClient.deleteMultiLevel(message.getCacheKey());
            return true;
        } catch (Exception e) {
            log.error("删除缓存失败：key={}", message.getCacheKey(), e);
            return false;
        }
    }

    /**
     * 幂等性校验：检查消息是否未消费过
     */
    private boolean isMessageNotConsumed(String messageId) {
        String key = RedisConstants.CONSUMED_MESSAGE_PREFIX + messageId;
        Boolean exists = stringRedisTemplate.opsForValue().setIfAbsent(
            key,
            "1",
            RedisConstants.MESSAGE_ID_TTL_DAYS,
            TimeUnit.DAYS
        );
        return Boolean.TRUE.equals(exists);
    }

    /**
     * 标记消息已消费（实际在消费时已经设置，这里作为双重校验）
     */
    private void markMessageAsConsumed(String messageId) {
        String key = RedisConstants.CONSUMED_MESSAGE_PREFIX + messageId;
        stringRedisTemplate.opsForValue().set(key, "1", RedisConstants.MESSAGE_ID_TTL_DAYS, TimeUnit.DAYS);
    }
}
