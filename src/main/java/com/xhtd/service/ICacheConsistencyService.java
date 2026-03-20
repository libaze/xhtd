package com.xhtd.service;

public interface ICacheConsistencyService {

    /**
     * 更新数据库后，发送缓存删除消息到 Kafka
     * @param cacheKey 缓存 Key
     * @param dataType 数据类型
     * @param dataId 数据 ID
     */
    void sendCacheDeleteMessage(String cacheKey, String dataType, Long dataId);

    /**
     * 手动重试失败的消息
     * @param cacheKey 缓存 Key
     * @param dataType 数据类型
     * @param dataId 数据 ID
     */
    void retryFailedCacheDelete(String cacheKey, String dataType, Long dataId);
}
