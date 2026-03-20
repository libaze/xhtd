package com.xhtd.utils;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

@Component
public class BloomFilterUtil {

    private StringRedisTemplate stringRedisTemplate;

    public BloomFilterUtil(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    // 预期元素数量
    private static final long EXPECTED_ELEMENTS = 100000L;
    // 误判率 0.01%
    private static final double FPP = 0.0001;
    // 计算出的位数组大小
    private static final int BIT_SIZE;
    // 计算出的哈希函数数量
    private static final int HASH_NUM;

    static {
        BIT_SIZE = optimalNumOfBits(EXPECTED_ELEMENTS, FPP);
        HASH_NUM = optimalNumOfHashFunctions(EXPECTED_ELEMENTS, BIT_SIZE);
    }

    /**
     * 计算最佳位数组大小
     * m = -(n * ln(p)) / (ln(2)^2)
     */
    private static int optimalNumOfBits(long n, double p) {
        if (p == 0) {
            p = Double.MIN_VALUE;
        }
        return (int) (-n * Math.log(p) / (Math.log(2) * Math.log(2)));
    }

    /**
     * 计算最佳哈希函数数量
     * k = (m/n) * ln(2)
     */
    private static int optimalNumOfHashFunctions(long n, long m) {
        return Math.max(1, (int) Math.round((double) m / n * Math.log(2)));
    }

    /**
     * 添加元素到位数组
     */
    public void add(String key, long value) {
        long[] hashes = hash(value);
        for (long hash : hashes) {
            stringRedisTemplate.opsForValue().setBit(key, hash, true);
        }
    }

    /**
     * 批量添加元素
     */
    public void addBatch(String key, List<Long> values) {
        for (Long value : values) {
            add(key, value);
        }
    }

    /**
     * 判断元素是否可能存在
     * @return true: 可能存在，false: 一定不存在
     */
    public boolean contains(String key, long value) {
        long[] hashes = hash(value);
        for (long hash : hashes) {
            Boolean bit = stringRedisTemplate.opsForValue().getBit(key, hash);
            if (Boolean.FALSE.equals(bit)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 生成多个哈希值
     */
    private long[] hash(long value) {
        long[] hashes = new long[HASH_NUM];
        byte[] data = Long.toString(value).getBytes(StandardCharsets.UTF_8);

        // 使用 MurmurHash 算法的变体
        long hash1 = murmurHash(data);
        long hash2 = murmurHash(Arrays.copyOf(data, data.length));

        for (int i = 0; i < HASH_NUM; i++) {
            hashes[i] = ((hash1 + i * hash2) & Long.MAX_VALUE) % BIT_SIZE;
        }
        return hashes;
    }

    /**
     * 简化的 MurmurHash 实现
     */
    private long murmurHash(byte[] data) {
        long seed = 0x123456789ABCDEF0L;
        long m = 0xc6a4a7935bd1e995L;
        int r = 47;

        long h = seed ^ (data.length * m);

        int len = data.length - (data.length % 8);
        for (int i = 0; i < len; i += 8) {
            long k = 0;
            for (int j = i; j < i + 8; j++) {
                k |= ((long) data[j] & 0xFF) << (8 * (j - i));
            }
            k *= m;
            k ^= k >>> r;
            k *= m;
            h ^= k;
            h *= m;
        }

        switch (data.length % 8) {
            case 7: h ^= ((long) data[len + 6] & 0xFF) << 48;
            case 6: h ^= ((long) data[len + 5] & 0xFF) << 40;
            case 5: h ^= ((long) data[len + 4] & 0xFF) << 32;
            case 4: h ^= ((long) data[len + 3] & 0xFF) << 24;
            case 3: h ^= ((long) data[len + 2] & 0xFF) << 16;
            case 2: h ^= ((long) data[len + 1] & 0xFF) << 8;
            case 1: h ^= (long) data[len] & 0xFF;
                    h *= m;
        }

        h ^= h >>> r;
        h *= m;
        h ^= h >>> r;

        return h;
    }

    /**
     * 获取位数组大小
     */
    public int getBitSize() {
        return BIT_SIZE;
    }

    /**
     * 获取哈希函数数量
     */
    public int getHashNum() {
        return HASH_NUM;
    }
}
