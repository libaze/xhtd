package com.xhtd.service;

import com.xhtd.dto.Result;
import com.xhtd.entity.Shop;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IShopService extends IService<Shop> {

    Shop queryShopById(Long id);

    boolean updateShopById(Shop shop);

    Result queryShopByType(Integer typeId, Integer current, Double x, Double y);

    List<Shop> queryHotShops(String type, Integer page);
}
