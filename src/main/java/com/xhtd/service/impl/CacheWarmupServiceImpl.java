package com.xhtd.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xhtd.entity.Blog;
import com.xhtd.entity.Shop;
import com.xhtd.entity.Voucher;
import com.xhtd.mapper.BlogMapper;
import com.xhtd.mapper.ShopMapper;
import com.xhtd.mapper.VoucherMapper;
import com.xhtd.service.ICacheWarmupService;
import com.xhtd.utils.MultiLevelCacheClient;
import com.xhtd.utils.RedisConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class CacheWarmupServiceImpl implements ICacheWarmupService {

    @Autowired
    private ShopMapper shopMapper;

    @Autowired
    private BlogMapper blogMapper;

    @Autowired
    private VoucherMapper voucherMapper;

    @Autowired
    private MultiLevelCacheClient cacheClient;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 项目启动后自动预热
     */
    @PostConstruct
    @Override
    public void autoWarmup() {
        log.info("========== 项目启动，开始自动预热缓存 ==========");
        warmupHotShops();
        warmupHotBlogs();
        warmupHotVouchers();
        log.info("========== 缓存预热完成 ==========");
    }

    /**
     * 每日凌晨 2 点定时执行预热
     */
    @Scheduled(cron = "0 0 2 * * ?")
    @Override
    public void scheduledWarmup() {
        log.info("========== 定时任务：开始每日缓存预热 ==========");
        warmupHotShops();
        warmupHotBlogs();
        warmupHotVouchers();
        log.info("========== 每日缓存预热完成 ==========");
    }

    /**
     * 手动触发预热
     */
    @Override
    public void manualWarmup(String dataType) {
        log.info("手动触发缓存预热：{}", dataType);
        switch (dataType.toLowerCase()) {
            case "shop":
                warmupHotShops();
                break;
            case "blog":
                warmupHotBlogs();
                break;
            case "voucher":
                warmupHotVouchers();
                break;
            default:
                log.error("不支持的数据类型：{}", dataType);
        }
    }

    /**
     * 预热热门商家 (按销量和评分排序，取前 100)
     */
    @Override
    public void warmupHotShops() {
        try {
            LambdaQueryWrapper<Shop> wrapper = new LambdaQueryWrapper<>();
            wrapper.orderByDesc(Shop::getSold)
                   .orderByDesc(Shop::getScore)
                   .last("LIMIT 100");

            List<Shop> hotShops = shopMapper.selectList(wrapper);

            for (Shop shop : hotShops) {
                String key = RedisConstants.CACHE_SHOP_KEY + shop.getId();
                cacheClient.warmupCache(key, shop, RedisConstants.SHOP_BASE_TTL, TimeUnit.MINUTES);
            }

            log.info("热门商家预热完成，共 {} 条", hotShops.size());
        } catch (Exception e) {
            log.error("热门商家预热失败", e);
        }
    }

    /**
     * 预热热门博客 (按点赞数排序，取前 50)
     */
    @Override
    public void warmupHotBlogs() {
        try {
            LambdaQueryWrapper<Blog> wrapper = new LambdaQueryWrapper<>();
            wrapper.orderByDesc(Blog::getLiked)
                   .last("LIMIT 50");

            List<Blog> hotBlogs = blogMapper.selectList(wrapper);

            for (Blog blog : hotBlogs) {
                String key = RedisConstants.HOT_BLOG_KEY + blog.getId();
                cacheClient.warmupCache(key, blog, RedisConstants.BLOG_BASE_TTL, TimeUnit.MINUTES);
            }

            log.info("热门博客预热完成，共 {} 条", hotBlogs.size());
        } catch (Exception e) {
            log.error("热门博客预热失败", e);
        }
    }

    /**
     * 预热爆款优惠券 (库存充足且未过期，取前 50)
     */
    @Override
    public void warmupHotVouchers() {
        try {
            LambdaQueryWrapper<Voucher> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(Voucher::getStatus, 1) // 上架状态
                   .last("LIMIT 50");

            List<Voucher> hotVouchers = voucherMapper.selectList(wrapper);

            for (Voucher voucher : hotVouchers) {
                String key = RedisConstants.HOT_VOUCHER_KEY + voucher.getId();
                cacheClient.warmupCache(key, voucher, RedisConstants.VOUCHER_BASE_TTL, TimeUnit.MINUTES);
            }

            log.info("爆款优惠券预热完成，共 {} 条", hotVouchers.size());
        } catch (Exception e) {
            log.error("爆款优惠券预热失败", e);
        }
    }
}
