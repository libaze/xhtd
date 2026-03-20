package com.xhtd.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CacheOperationMessage implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 消息唯一 ID（幂等性校验）
     */
    private String messageId;

    /**
     * 操作类型：DELETE-删除缓存，UPDATE-更新缓存
     */
    private String operationType;

    /**
     * 缓存 Key
     */
    private String cacheKey;

    /**
     * 数据类型：shop, blog, voucher 等
     */
    private String dataType;

    /**
     * 数据 ID
     */
    private Long dataId;

    /**
     * 重试次数
     */
    private Integer retryCount;

    /**
     * 创建时间
     */
    private Long createTime;

    public static CacheOperationMessage create(String operationType, String cacheKey,
                                                String dataType, Long dataId) {
        return CacheOperationMessage.builder()
                .messageId(UUID.randomUUID().toString())
                .operationType(operationType)
                .cacheKey(cacheKey)
                .dataType(dataType)
                .dataId(dataId)
                .retryCount(0)
                .createTime(System.currentTimeMillis())
                .build();
    }
}
