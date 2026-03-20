package com.xhtd.service;

import com.xhtd.dto.SeckillOrderMessage;

/**
 * 秒杀订单服务
 */
public interface ISeckillOrderService {

    /**
     * 发送秒杀订单消息到 Kafka
     */
    void sendSeckillOrderMessage(SeckillOrderMessage message);

    /**
     * 消费秒杀订单消息（异步创建订单）
     */
    void consumeSeckillOrderMessage(String messageJson);

    /**
     * 手动重试失败的订单创建
     */
    void retryFailedOrder(Long userId, Long voucherId, Long orderId);
}
