package com.xhtd.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xhtd.entity.Shop;
import com.xhtd.entity.Voucher;
import com.xhtd.mapper.ShopMapper;
import com.xhtd.mapper.VoucherMapper;
import com.xhtd.service.IBloomFilterService;
import com.xhtd.utils.BloomFilterUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.List;

import static com.xhtd.utils.RedisConstants.*;

@Slf4j
@Service
public class BloomFilterServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IBloomFilterService {

    @Autowired
    private BloomFilterUtil bloomFilterUtil;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Autowired
    private ShopMapper shopMapper;

    @Autowired
    private VoucherMapper voucherMapper;

    /**
     * 初始化布隆过滤器（应用启动时自动执行）
     */
    @PostConstruct
    public void initBloomFilter() {
        log.info("开始初始化布隆过滤器...");

        // 初始化商家布隆过滤器
        List<Shop> shops = shopMapper.selectList(null);
        if (shops != null && !shops.isEmpty()) {
            for (Shop shop : shops) {
                addShopIdToBloomFilter(shop.getId());
            }
            log.info("商家布隆过滤器初始化完成，共加载 {} 条数据", shops.size());
        }

        // 初始化优惠券布隆过滤器
        List<Voucher> vouchers = voucherMapper.selectList(null);
        if (vouchers != null && !vouchers.isEmpty()) {
            for (Voucher voucher : vouchers) {
                addVoucherIdToBloomFilter(voucher.getId());
            }
            log.info("优惠券布隆过滤器初始化完成，共加载 {} 条数据", vouchers.size());
        }

        log.info("布隆过滤器初始化完成");
    }

    @Override
    public void addShopIdToBloomFilter(Long shopId) {
        if (shopId != null) {
            bloomFilterUtil.add(BLOOM_FILTER_SHOP_KEY, shopId);
        }
    }

    @Override
    public void addVoucherIdToBloomFilter(Long voucherId) {
        if (voucherId != null) {
            bloomFilterUtil.add(BLOOM_FILTER_VOUCHER_KEY, voucherId);
        }
    }

    @Override
    public void addBlogIdToBloomFilter(Long blogId) {
        if (blogId != null) {
            bloomFilterUtil.add(BLOOM_FILTER_BLOG_KEY, blogId);
        }
    }

    @Override
    public boolean containsShopId(Long shopId) {
        if (shopId == null) {
            return false;
        }
        return bloomFilterUtil.contains(BLOOM_FILTER_SHOP_KEY, shopId);
    }

    @Override
    public boolean containsVoucherId(Long voucherId) {
        if (voucherId == null) {
            return false;
        }
        return bloomFilterUtil.contains(BLOOM_FILTER_VOUCHER_KEY, voucherId);
    }

    @Override
    public boolean containsBlogId(Long blogId) {
        if (blogId == null) {
            return false;
        }
        return bloomFilterUtil.contains(BLOOM_FILTER_BLOG_KEY, blogId);
    }
}
