package com.xhtd.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.xhtd.entity.Shop;

/**
 * <p>
 * 布隆过滤器服务接口
 * </p>
 */
public interface IBloomFilterService extends IService<Shop> {

    /**
     * 初始化布隆过滤器
     */
    void initBloomFilter();

    /**
     * 添加商家 ID 到布隆过滤器
     */
    void addShopIdToBloomFilter(Long shopId);

    /**
     * 添加优惠券 ID 到布隆过滤器
     */
    void addVoucherIdToBloomFilter(Long voucherId);

    /**
     * 添加博客 ID 到布隆过滤器
     */
    void addBlogIdToBloomFilter(Long blogId);

    /**
     * 判断商家 ID 是否存在于布隆过滤器
     */
    boolean containsShopId(Long shopId);

    /**
     * 判断优惠券 ID 是否存在于布隆过滤器
     */
    boolean containsVoucherId(Long voucherId);

    /**
     * 判断博客 ID 是否存在于布隆过滤器
     */
    boolean containsBlogId(Long blogId);
}
