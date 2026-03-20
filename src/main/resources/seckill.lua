-- 参数：KEYS[1] = 库存 key, KEYS[2] = 用户购买记录 set key
--      ARGV[1] = 用户 id, ARGV[2] = 最小库存数
local userId = ARGV[1]
local voucherId = ARGV[2]
local stockKey = 'seckill:stock:' .. voucherId
local orderSetKey = 'seckill:order:' .. voucherId
local lockKey = 'seckill:lock:' .. voucherId

-- 检查库存
local stock = redis.call('GET', stockKey)
if not stock or tonumber(stock) < 1 then
    return 1 -- 库存不足
end

-- 检查用户是否已购买
local isMember = redis.call('SISMEMBER', orderSetKey, userId)
if isMember == 1 then
    return 2 -- 用户已购买
end

-- 减少库存
redis.call('DECR', stockKey)

-- 添加用户购买记录
redis.call('SADD', orderSetKey, userId)

return 0 -- 成功
