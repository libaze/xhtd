package com.xhtd.controller;


import com.xhtd.annotation.RateLimit;
import com.xhtd.dto.Result;
import com.xhtd.service.IVoucherOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 *  前端控制器
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@RestController
@RequestMapping("/voucher-order")
public class VoucherOrderController {

    @Autowired
    private IVoucherOrderService voucherOrderService;

    /**
     * 秒杀优惠券
     * 限流策略：按用户 ID 限流，防止单个用户刷券
     * 时间窗口：10 秒，最多允许 5 次请求
     */
    @PostMapping("/seckill/{id}")
    @RateLimit(
        key = "seckill",
        timeWindow = 10,
        maxRequests = 5,
        dimension = RateLimit.LimitDimension.USER_ID,
        message = "秒杀请求过于频繁，请稍后再试"
    )
    public Result seckillVoucher(@PathVariable("id") Long voucherId) {
        return voucherOrderService.seckillVoucher(voucherId);
    }
}
