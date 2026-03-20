package com.xhtd.service.impl;

import com.xhtd.dto.Result;
import com.xhtd.dto.SeckillOrderMessage;
import com.xhtd.entity.SeckillVoucher;
import com.xhtd.entity.VoucherOrder;
import com.xhtd.mapper.VoucherOrderMapper;
import com.xhtd.service.ISeckillOrderService;
import com.xhtd.service.IVoucherOrderService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.xhtd.utils.RedisIDWorker;
import com.xhtd.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;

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
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {

    @Autowired
    private SeckillVoucherServiceImpl seckillVoucherService;
    @Autowired
    private RedisIDWorker redisIDWorker;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    @Autowired
    private RedissonClient redissonClient;
    @Autowired
    private ISeckillOrderService seckillOrderService;

    // private BlockingQueue<VoucherOrder> orderTasks = new ArrayBlockingQueue<>(1024 * 1024);
    // private final ExecutorService SECKILL_ORDER_EXECUTOR = Executors.newSingleThreadExecutor();
    //
    // private class VoucherOrderTask implements Runnable {
    //     @Override
    //     public void run() {
    //         while (true) {
    //             try {
    //                 // 获取队列中的订单信息
    //                 VoucherOrder voucherOrder = orderTasks.take();
    //                 // 创建订单
    //                 handleVoucherOrder(voucherOrder);
    //             } catch (Exception e) {
    //                 log.error("处理订单异常", e);
    //             }
    //         }
    //     }
    //
    // }
    //
    // private void handleVoucherOrder(VoucherOrder voucherOrder) {
    //     // 创建锁对象
    //     Long userId = voucherOrder.getUserId();
    //     RLock lock = redissonClient.getLock("order:" + userId);
    //     boolean isLock = lock.tryLock();
    //
    //     if (!isLock) {
    //         log.error("用户已购买");
    //         return;
    //     }
    //
    //     try {
    //         IVoucherOrderService proxy = (IVoucherOrderService) AopContext.currentProxy();
    //         proxy.createVoucherOrder(voucherOrder);
    //     } catch (IllegalStateException e) {
    //         throw new RuntimeException(e);
    //     } finally {
    //         lock.unlock();
    //     }
    // }

    private final static DefaultRedisScript<Long> SECKILL_SCRIPT;
    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    // 秒杀券
    @Override
    public Result seckillVoucher(Long voucherId) {
        SeckillVoucher seckillVoucher = seckillVoucherService.getById(voucherId);
        if (seckillVoucher == null) {
            return Result.fail("优惠券不存在");
        }

        if (seckillVoucher.getBeginTime().isAfter(LocalDateTime.now())) {
            return Result.fail("秒杀尚未开始");
        }
        if (seckillVoucher.getEndTime().isBefore(LocalDateTime.now())) {
            return Result.fail("秒杀已结束");
        }

        Long userId = UserHolder.getUser().getId();

        // 执行 Lua 脚本：原子性检查库存和用户购买记录
        Long success = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                userId.toString(),
                voucherId.toString()
        );

        if (success != 0) {
            return Result.fail(success == 1 ? "库存不足" : "用户已购买");
        }

        // 生成订单 ID
        Long orderId = redisIDWorker.nextId("order");

        // 创建秒杀订单消息并发送到 Kafka
        SeckillOrderMessage message = SeckillOrderMessage.create(userId, voucherId, orderId);
        seckillOrderService.sendSeckillOrderMessage(message);

        // 立即返回排队中提示
        return Result.ok(orderId);
    }


    // @PostConstruct
    // public void initVoucherOrderQueue() {
    //     SECKILL_ORDER_EXECUTOR.submit(new VoucherOrderTask());
    //     // proxy = (IVoucherOrderService) AopContext.currentProxy();
    // }

    // // 秒杀券 快 异步
    // @Override
    // public Result seckillVoucher(Long voucherId) {
    //     SeckillVoucher seckillVoucher = seckillVoucherService.getById(voucherId);
    //     if (seckillVoucher.getBeginTime().isAfter(LocalDateTime.now())) {
    //         return Result.fail("秒杀尚未开始");
    //     }
    //     if (seckillVoucher.getEndTime().isBefore(LocalDateTime.now())) {
    //         return Result.fail("秒杀已结束");
    //     }
    //
    //     Long userId = UserHolder.getUser().getId();
    //     Long success = stringRedisTemplate.execute(
    //             SECKILL_SCRIPT,
    //             Collections.emptyList(),
    //             userId.toString(),
    //             voucherId.toString()
    //     );
    //     if (success != 0) {
    //         return Result.fail(success == 1? "库存不足": "用户已购买");
    //     }
    //     // 放入阻塞队列
    //     Long orderId = redisIDWorker.nextId("order");
    //     VoucherOrder voucherOrder = new VoucherOrder();
    //     voucherOrder.setId(orderId);
    //     voucherOrder.setUserId(userId);
    //     voucherOrder.setVoucherId(voucherId);
    //     orderTasks.add(voucherOrder);
    //
    //     return Result.ok(orderId);
    //
    // }

    // @Transactional
    // public void createVoucherOrder(VoucherOrder voucherOrder) {
    //     Long voucherId = voucherOrder.getVoucherId();
    //     boolean success = seckillVoucherService.update()
    //             .setSql("stock = stock - 1").gt("stock", 0)
    //             .eq("voucher_id", voucherId)
    //             .update();
    //
    //     save(voucherOrder);
    // }

    //////////////////////////////////////////////////////////////////////////////////////////////////////
    ///     // 秒杀券 慢
    // @Override
    // public Result seckillVoucher(Long voucherId) {
    //     SeckillVoucher seckillVoucher = seckillVoucherService.getById(voucherId);
    //     if (seckillVoucher.getBeginTime().isAfter(LocalDateTime.now())) {
    //         return Result.fail("秒杀尚未开始");
    //     }
    //     if (seckillVoucher.getEndTime().isBefore(LocalDateTime.now())) {
    //         return Result.fail("秒杀已结束");
    //     }
    //
    //     if (seckillVoucher.getStock() < 1) {
    //         // 秒杀券已售罄
    //         return Result.fail("库存不足");
    //     }
    //     Long userId = UserHolder.getUser().getId();
    //     // 单机
    //     // synchronized (userId.toString().intern()) {
    //     //     IVoucherOrderService proxy = (IVoucherOrderService) AopContext.currentProxy();
    //     //     return proxy.createVoucherOrder(voucherId);
    //     // }
    //     // 分布式
    //     // 创建锁对象
    //     // SimpleRedisLock lock = new SimpleRedisLock("order:" + userId, stringRedisTemplate);
    //     // boolean isLock = lock.tryLock(50L);
    //     RLock lock = redissonClient.getLock("order:" + userId);
    //     boolean isLock = lock.tryLock();
    //
    //     if (!isLock) {
    //         return Result.fail("用户已购买");
    //     }
    //
    //     try {
    //         IVoucherOrderService proxy = (IVoucherOrderService) AopContext.currentProxy();
    //         return proxy.createVoucherOrder(voucherId);
    //     } catch (IllegalStateException e) {
    //         throw new RuntimeException(e);
    //     } finally {
    //         lock.unlock();
    //     }
    // }
    //
    // @Transactional
    // public Result createVoucherOrder(Long voucherId) {
    //     Long userId = UserHolder.getUser().getId();
    //     Long count = query().eq("user_id", userId).eq("voucher_id", voucherId).count();
    //     if (count > 0) {
    //         return Result.fail("用户已购买");
    //     }
    //     boolean success = seckillVoucherService.update()
    //             .setSql("stock = stock - 1").gt("stock", 0)
    //             .eq("voucher_id", voucherId)
    //             .update();
    //     if (!success) {
    //         return Result.fail("库存不足");
    //     }
    //
    //     Long orderId = redisIDWorker.nextId("order");
    //     VoucherOrder voucherOrder = new VoucherOrder();
    //     voucherOrder.setId(orderId);
    //     UserDTO user = UserHolder.getUser();
    //     voucherOrder.setUserId(user.getId());
    //     voucherOrder.setVoucherId(voucherId);
    //     save(voucherOrder);
    //
    //     return Result.ok(orderId);
    // }
}
