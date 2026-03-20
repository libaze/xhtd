package com.xhtd.service.impl;

import cn.hutool.json.JSONUtil;
import com.xhtd.dto.SeckillOrderMessage;
import com.xhtd.entity.VoucherOrder;
import com.xhtd.mapper.VoucherOrderMapper;
import com.xhtd.service.ISeckillOrderService;
import com.xhtd.service.ISeckillVoucherService;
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
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class SeckillOrderServiceImpl implements ISeckillOrderService {

    @Resource
    private KafkaTemplate<String, String> kafkaTemplate;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    @Resource
    private VoucherOrderMapper voucherOrderMapper;

    /**
     * 发送秒杀订单消息到 Kafka
     */
    @Override
    public void sendSeckillOrderMessage(SeckillOrderMessage message) {
        String messageJson = JSONUtil.toJsonStr(message);

        try {
            kafkaTemplate.send(RedisConstants.SECKILL_ORDER_TOPIC, message.getMessageId(), messageJson);
            log.info("发送秒杀订单消息成功：topic={}, messageId={}, userId={}, voucherId={}, orderId={}",
                    RedisConstants.SECKILL_ORDER_TOPIC,
                    message.getMessageId(), message.getUserId(), message.getVoucherId(), message.getOrderId());
        } catch (Exception e) {
            log.error("发送秒杀订单消息失败：messageId={}, userId={}, voucherId={}",
                    message.getMessageId(), message.getUserId(), message.getVoucherId(), e);
            throw new RuntimeException("发送秒杀订单消息失败", e);
        }
    }

    /**
     * 消费秒杀订单消息（带幂等性校验）
     */
    @KafkaListener(topics = RedisConstants.SECKILL_ORDER_TOPIC, groupId = RedisConstants.SECKILL_ORDER_GROUP)
    public void consumeSeckillOrder(@Payload String messageJson,
                                    @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                    @Header(KafkaHeaders.OFFSET) long offset) {
        log.info("收到秒杀订单消息：topic={}, offset={}, message={}", topic, offset, messageJson);

        processSeckillOrderMessage(messageJson);
    }

    /**
     * 处理死信队列消息
     */
    @KafkaListener(topics = RedisConstants.SECKILL_ORDER_DLQ, groupId = "seckill-dlq-consumer-group")
    public void handleDeadLetterMessage(String messageJson) {
        log.warn("收到死信队列消息，需要人工介入处理：{}", messageJson);

        processSeckillOrderMessage(messageJson);
    }

    /**
     * 消费秒杀订单消息（异步创建订单）- 接口实现
     */
    @Override
    public void consumeSeckillOrderMessage(String messageJson) {
        processSeckillOrderMessage(messageJson);
    }

    /**
     * 处理秒杀订单消息
     */
    private void processSeckillOrderMessage(String messageJson) {
        SeckillOrderMessage message = JSONUtil.toBean(messageJson, SeckillOrderMessage.class);

        // 幂等性校验：检查消息是否已消费
        if (!isMessageNotConsumed(message.getMessageId())) {
            log.warn("消息已消费，跳过处理：messageId={}", message.getMessageId());
            return;
        }

        try {
            // 执行订单创建操作
            boolean createSuccess = createVoucherOrder(message);

            if (createSuccess) {
                // 标记消息已消费
                markMessageAsConsumed(message.getMessageId());
                log.info("订单创建成功：messageId={}, userId={}, voucherId={}, orderId={}",
                        message.getMessageId(), message.getUserId(), message.getVoucherId(), message.getOrderId());
            } else {
                // 创建失败，抛出异常触发重试
                throw new RuntimeException("订单创建失败：" + message.getOrderId());
            }

        } catch (Exception e) {
            log.error("消费秒杀订单消息失败：messageId={}, userId={}, voucherId={}",
                    message.getMessageId(), message.getUserId(), message.getVoucherId(), e);

            // 更新重试次数
            message.setRetryCount(message.getRetryCount() + 1);

            if (message.getRetryCount() >= 3) {
                // 达到最大重试次数，记录日志，消息会被自动发送到死信队列
                log.error("消息重试失败，将发送到死信队列：messageId={}, retryCount={}",
                        message.getMessageId(), message.getRetryCount());
                throw new RuntimeException("达到最大重试次数", e);
            } else {
                // 继续重试
                log.info("准备重试第 {} 次：messageId={}", message.getRetryCount(), message.getMessageId());
                throw new RuntimeException("重试创建订单", e);
            }
        }
    }

    /**
     * 手动重试失败的订单创建
     */
    @Override
    public void retryFailedOrder(Long userId, Long voucherId, Long orderId) {
        log.info("手动重试订单创建：userId={}, voucherId={}, orderId={}", userId, voucherId, orderId);

        try {
            SeckillOrderMessage message = SeckillOrderMessage.create(userId, voucherId, orderId);
            sendSeckillOrderMessage(message);
            log.info("手动重试成功：orderId={}", orderId);
        } catch (Exception e) {
            log.error("手动重试失败：orderId={}", orderId, e);
            throw new RuntimeException("手动重试订单创建失败", e);
        }
    }

    /**
     * 执行订单创建操作（事务性）
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean createVoucherOrder(SeckillOrderMessage message) {
        Long userId = message.getUserId();
        Long voucherId = message.getVoucherId();
        Long orderId = message.getOrderId();

        // 双重校验：检查用户是否已购买（防止 Redis 失效）
        Long count = voucherOrderMapper.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<VoucherOrder>()
                        .eq("user_id", userId)
                        .eq("voucher_id", voucherId)
        );

        if (count > 0) {
            log.warn("用户已购买：userId={}, voucherId={}", userId, voucherId);
            return false;
        }

        // 扣减库存（使用乐观锁）
        boolean success = seckillVoucherService.update()
                .setSql("stock = stock - 1")
                .gt("stock", 0)
                .eq("voucher_id", voucherId)
                .update();

        if (!success) {
            log.error("库存扣减失败：voucherId={}", voucherId);
            return false;
        }

        // 创建订单
        VoucherOrder voucherOrder = new VoucherOrder();
        voucherOrder.setId(orderId);
        voucherOrder.setUserId(userId);
        voucherOrder.setVoucherId(voucherId);
        voucherOrder.setPayType(1); // 默认余额支付
        voucherOrder.setStatus(1); // 未支付
        voucherOrder.setCreateTime(LocalDateTime.now());

        voucherOrderMapper.insert(voucherOrder);

        log.info("订单创建成功：orderId={}, userId={}, voucherId={}", orderId, userId, voucherId);
        return true;
    }

    /**
     * 幂等性校验：检查消息是否未消费过
     */
    private boolean isMessageNotConsumed(String messageId) {
        String key = "seckill:consumed:" + messageId;
        Boolean exists = stringRedisTemplate.opsForValue().setIfAbsent(
            key,
            "1",
            7,
            TimeUnit.DAYS
        );
        return Boolean.TRUE.equals(exists);
    }

    /**
     * 标记消息已消费
     */
    private void markMessageAsConsumed(String messageId) {
        String key = "seckill:consumed:" + messageId;
        stringRedisTemplate.opsForValue().set(key, "1", 7, TimeUnit.DAYS);
    }
}
