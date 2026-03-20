package com.xhtd.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 秒杀订单消息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SeckillOrderMessage {

    /**
     * 消息 ID（用于幂等性校验）
     */
    private String messageId;

    /**
     * 用户 ID
     */
    private Long userId;

    /**
     * 优惠券 ID
     */
    private Long voucherId;

    /**
     * 订单 ID
     */
    private Long orderId;

    /**
     * 重试次数
     */
    private Integer retryCount = 0;

    /**
     * 创建时间戳
     */
    private Long timestamp;

    /**
     * 创建秒杀订单消息
     */
    public static SeckillOrderMessage create(Long userId, Long voucherId, Long orderId) {
        SeckillOrderMessage message = new SeckillOrderMessage();
        message.setMessageId("seckill:" + System.currentTimeMillis() + ":" + userId + ":" + voucherId);
        message.setUserId(userId);
        message.setVoucherId(voucherId);
        message.setOrderId(orderId);
        message.setTimestamp(System.currentTimeMillis());
        message.setRetryCount(0);
        return message;
    }
}
