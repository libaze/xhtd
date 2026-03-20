package com.xhtd.service.impl;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xhtd.dto.Result;
import com.xhtd.entity.Shop;
import com.xhtd.entity.ShopType;
import com.xhtd.mapper.ShopMapper;
import com.xhtd.service.IBloomFilterService;
import com.xhtd.service.ICacheConsistencyService;
import com.xhtd.service.IShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xhtd.service.IShopTypeService;
import com.xhtd.utils.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.xhtd.utils.RedisConstants.*;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Slf4j
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private CacheClient cacheClient;
    @Autowired
    private IBloomFilterService bloomFilterService;
    @Autowired
    private MultiLevelCacheClient multiLevelCacheClient;
    @Autowired
    private ICacheConsistencyService cacheConsistencyService;
    @Autowired
    private IShopTypeService shopTypeService;

    private static final ExecutorService THREAD_POOL = Executors.newFixedThreadPool(10);

    @Override
    public List<Shop> queryHotShops(String type, Integer page) {
        if (page == null || page < 1) {
            page = 1;
        }

        Page<Shop> pageInfo = new Page<>(page, SystemConstants.MAX_PAGE_SIZE);

        if (StrUtil.isNotBlank(type)) {
            // 如果指定了类型，按类型查询
            Long typeId = getTypeIdByName(type);
            if (typeId != null) {
                // 按类型 ID 精确查询
                return query()
                        .eq("type_id", typeId)
                        .orderByDesc("score", "sold")
                        .page(pageInfo)
                        .getRecords();
            } else {
                // 类型名称模糊匹配店铺名称或地址
                return query()
                        .like("name", type)
                        .or()
                        .like("address", type)
                        .orderByDesc("score", "sold")
                        .page(pageInfo)
                        .getRecords();
            }
        } else {
            // 未指定类型，返回所有热门店铺（按评分和销量排序）
            return query()
                    .orderByDesc("score", "sold")
                    .page(pageInfo)
                    .getRecords();
        }
    }

    /**
     * 根据类型名称获取类型 ID
     * @param typeName 类型名称（如：火锅、烤肉、日料等）
     * @return 类型 ID，未找到返回 null
     */
    private Long getTypeIdByName(String typeName) {
        try {
            List<ShopType> shopTypes = shopTypeService.list();
            if (shopTypes == null || shopTypes.isEmpty()) {
                return null;
            }

            // 精确匹配类型名称
            Optional<ShopType> exactMatch = shopTypes.stream()
                    .filter(st -> st.getName().equals(typeName))
                    .findFirst();

            if (exactMatch.isPresent()) {
                return exactMatch.get().getId();
            }

            // 模糊匹配类型名称
            Optional<ShopType> fuzzyMatch = shopTypes.stream()
                    .filter(st -> st.getName().contains(typeName))
                    .findFirst();

            return fuzzyMatch.map(ShopType::getId).orElse(null);
        } catch (Exception e) {
            log.error("查询店铺类型失败", e);
            return null;
        }
    }



    @Override
    @Transactional
    public boolean updateShopById(Shop shop) {
        Long id = shop.getId();
        if (id == null) {
            return false;
        }
        // 先更新数据库
        boolean success = updateById(shop);

        if (success) {
            // 数据库更新成功后，发送缓存删除消息到 Kafka
            cacheConsistencyService.sendCacheDeleteMessage(
                    CACHE_SHOP_KEY + shop.getId(),
                    "shop",
                    shop.getId()
            );
        }

        return success;
    }

    // 新增商家时同步更新布隆过滤器
    public boolean saveShop(Shop shop) {
        boolean success = save(shop);
        if (success && shop.getId() != null) {
            bloomFilterService.addShopIdToBloomFilter(shop.getId());
        }
        return success;
    }

    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        if (x == null || y == null) {
            // 根据类型分页查询
            Page<Shop> page = query()
                    .eq("type_id", typeId)
                    .page(new Page<>(current, SystemConstants.MAX_PAGE_SIZE));
            // 返回数据
            return Result.ok(page.getRecords());
        }
        int from = (current - 1) * SystemConstants.MAX_PAGE_SIZE;
        int end = current * SystemConstants.MAX_PAGE_SIZE;
        String key = SHOP_GEO_KEY + typeId;
        GeoResults<RedisGeoCommands.GeoLocation<String>> geoResults = stringRedisTemplate.opsForGeo().search(key, GeoReference.fromCoordinate(x, y), new Distance(50000),
                RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs().includeDistance().limit(end));
        if (geoResults == null) {
            return Result.ok(Collections.emptyList());
        }
        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> content = geoResults.getContent();
        if (content.size() <= from) {
            // 不存在
            return Result.ok(Collections.emptyList());
        }
        List<Long> ids = new ArrayList<>(content.size());
        Map<String, Distance> distanceMap = new HashMap<>();
        content.stream().skip(from).forEach(geoResult -> {
            String id_str = geoResult.getContent().getName();
            ids.add(Long.valueOf(id_str));
            Distance distance = geoResult.getDistance();
            distanceMap.put(id_str, distance);
        });
        String ids_str = StrUtil.join(",", ids);
        List<Shop> shops = query().in("id", ids).last("ORDER BY FIELD (id," + ids_str + ")").list();
        shops.forEach(shop -> shop.setDistance(distanceMap.get(shop.getId().toString()).getValue()));
        return Result.ok(shops);

    }

    @Override
    public Shop queryShopById(Long id) {
        // 解决缓存穿透
        // 布隆过滤器拦截
        if (!bloomFilterService.containsShopId(id)) {
            log.info("布隆过滤器判定商家 ID {} 不存在，直接返回", id);
            return null;
        }
        // 使用多级缓存查询
        Shop shop = multiLevelCacheClient.queryMultiLevel(
                CACHE_SHOP_KEY + id,
                Shop.class,
                id,
                this::getById,
                SHOP_BASE_TTL,
                TimeUnit.MINUTES
        );
        // Shop shop = queryWithPassThrough(id);
        // Shop shop = cacheClient.queryWithPassThrough(CACHE_SHOP_KEY + id, Shop.class, id, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);
        // 解决缓存击穿
        // 方法一：互斥锁
        // Shop shop = queryWithMutexLock(id);
        // 方法二：逻辑过期
        // Shop shop = queryWithLogicalExpire(id);
        // Shop shop = cacheClient.queryWithLogicalExpire(CACHE_SHOP_KEY + id, Shop.class, id, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);
        return shop;

    }

    private Shop queryWithLogicalExpire(Long id) {
        String jsonStr = stringRedisTemplate.opsForValue().get(CACHE_SHOP_KEY + id);
        if (StrUtil.isNotBlank(jsonStr)) {
            // 命中
            RedisData redisData = JSONUtil.toBean(jsonStr, RedisData.class);
            if (redisData.getExpireTime().isAfter(LocalDateTime.now())) {
                // 未过期
                return JSONUtil.toBean((JSONObject) redisData.getData(), Shop.class);
            } else {
                // 过期
                if (tryLock(LOCK_SHOP_KEY + id)) {
                    // 获取锁成功 --> 开一个新线程 缓存重建
                    THREAD_POOL.submit(() -> {
                        try {
                            // Thread.sleep(500);
                            saveShop2Redis(id, 10L);
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        } finally {
                            // 释放锁
                            unlock(LOCK_SHOP_KEY + id);
                        }
                    });
                }
                return JSONUtil.toBean((JSONObject) redisData.getData(), Shop.class);
            }
        }
        // 未命中
        return null;
    }

    private void saveShop2Redis(Long id, Long ttl) {
        Shop shop = getById(id);
        RedisData redisData = new RedisData();
        redisData.setData(shop);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(ttl));
        stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(redisData));
    }

    private Shop queryWithMutexLock(Long id) {
        String jsonStr = stringRedisTemplate.opsForValue().get(CACHE_SHOP_KEY + id);
        if (StrUtil.isNotBlank(jsonStr)) {
            // 命中
            return JSONUtil.toBean(jsonStr, Shop.class);
        }
        if (jsonStr != null) {
            // 命中空值
            return null;
        }
        // 未命中
        // 获取锁
        if (tryLock(LOCK_SHOP_KEY + id)) {
            // 获取锁成功 --> 缓存重建
            try {
                Shop shop = getById(id);
                if (shop == null) {
                    // 缓存穿透
                    stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
                    return null;
                }
                stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(shop), CACHE_SHOP_TTL, TimeUnit.MINUTES);
                return shop;
            } catch (Exception e) {
                throw new RuntimeException(e);
            } finally {
                // 只在获取锁成功时释放
                unlock(LOCK_SHOP_KEY + id);
            }
        } else {
            // 获取锁失败 --> 休眠重试
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            return queryWithMutexLock(id);
        }
    }

    private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1");
        return BooleanUtil.isTrue(flag);
    }

    private void unlock(String key) {
        stringRedisTemplate.delete(key);
    }


    private Shop queryWithPassThrough(Long id) {
        String jsonStr = stringRedisTemplate.opsForValue().get(CACHE_SHOP_KEY + id);
        // 命中
        if (StrUtil.isNotBlank(jsonStr)) {
            return JSONUtil.toBean(jsonStr, Shop.class);
        }
        // 命中空值
        if (jsonStr != null) {
            return null;
        }
        log.info("未命中缓存, 查询数据库");
        Shop shop = getById(id);
        if (shop == null) {
            stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
            return null;
        }
        stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(shop), CACHE_SHOP_TTL, TimeUnit.MINUTES);
        return shop;
    }
}


