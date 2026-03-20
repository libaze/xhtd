package com.xhtd.service;

/**
 * <p>
 * 缓存预热服务接口
 * </p>
 */
public interface ICacheWarmupService {

    /**
     * 项目启动时自动预热
     */
    void autoWarmup();

    /**
     * 定时预热 (每日凌晨执行)
     */
    void scheduledWarmup();

    /**
     * 手动触发预热
     * @param dataType 数据类型：shop/blog/voucher
     */
    void manualWarmup(String dataType);

    /**
     * 预热热门商家
     */
    void warmupHotShops();

    /**
     * 预热热门博客
     */
    void warmupHotBlogs();

    /**
     * 预热爆款优惠券
     */
    void warmupHotVouchers();
}
