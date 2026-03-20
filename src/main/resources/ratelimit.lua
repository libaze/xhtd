-- KEYS[1]: 限流的 Redis Key
-- ARGV[1]: 当前时间戳 (毫秒)
-- ARGV[2]: 时间窗口大小 (秒)
-- ARGV[3]: 最大请求数

local key = KEYS[1]
local now = tonumber(ARGV[1])
local windowSize = tonumber(ARGV[2])
local maxRequests = tonumber(ARGV[3])

-- 计算窗口的起始时间 (毫秒)
local windowStart = now - (windowSize * 1000)

-- 移除窗口外的旧数据
redis.call('ZREMRANGEBYSCORE', key, 0, windowStart)

-- 统计当前窗口内的请求数
local currentRequests = redis.call('ZCARD', key)

-- 判断是否超出阈值
if currentRequests >= maxRequests then
    return 1  -- 返回 1 表示限流
end

-- 未超限：记录当前请求
redis.call('ZADD', key, now, now .. ':' .. math.random(1, 100000))

-- 设置过期时间，自动清理 Key
redis.call('EXPIRE', key, windowSize + 1)

return 0  -- 返回 0 表示放行
