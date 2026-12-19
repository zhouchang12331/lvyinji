package com.lvyinji.catalog.service;

import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import com.lvyinji.cache.SpringQueryCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class CatalogCache {
    public static final String HOME = "home";
    public static final String CATEGORIES = "categories";
    public static final String TEAMS = "teams";
    private static final String PREFIX = "lvyinji:catalog:v1:";
    private static final Logger log = LoggerFactory.getLogger(CatalogCache.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;
    private final boolean legacy;
    private final SpringQueryCache springCache;
    private final Object[] locks = new Object[32];
    private volatile long retryAfter;

    public CatalogCache(StringRedisTemplate redis, ObjectMapper json,
                        @Value("${lvyinji.cache.enabled:true}") boolean enabled,
                        @Value("${lvyinji.cache.implementation:spring}") String implementation,
                        SpringQueryCache springCache) {
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
        this.legacy = "legacy".equals(implementation);
        this.springCache = springCache;
        Arrays.setAll(locks, index -> new Object());
    }

    public static String product(long id) {
        return "product:" + id;
    }

    void evictProductAfterCommit(long id) {
        evictAfterCommit(product(id), HOME);
    }

    public <T> T get(String name, TypeReference<T> type, Supplier<T> load) {
        if (!legacy) return springCache.get(name, type, load);
        if (!enabled || System.currentTimeMillis() < retryAfter) return load.get();
        // 同一个键在本进程内串行读写，热点键过期时由第一个请求查库并回填。
        synchronized (lock(name)) {
            if (System.currentTimeMillis() < retryAfter) return load.get();
            try {
                String entry = redis.opsForValue().get(PREFIX + name);
                // Redis 缺键返回 Java null，缓存的空结果则保留为 JSON 文本 "null"。
                if (entry != null) return json.readValue(entry, type);
            } catch (DataAccessException exception) {
                unavailable(exception);
                return load.get();
            } catch (JacksonException exception) {
                log.warn("目录缓存内容无法读取，将重新加载 {}", name);
            }

            T value = load.get();
            // 空结果短期缓存，正常数据的过期时间加随机偏移。
            long seconds = (value == null ? 15 : 45) + ThreadLocalRandom.current().nextInt(16);
            try {
                redis.opsForValue().set(PREFIX + name, json.writeValueAsString(value), Duration.ofSeconds(seconds));
            } catch (DataAccessException exception) {
                unavailable(exception);
            } catch (JacksonException exception) {
                log.warn("目录数据无法写入缓存 {}", name);
            }
            return value;
        }
    }

    public void evictAfterCommit(String... names) {
        if (!enabled) return;
        if (!legacy) {
            springCache.evictAfterCommit(names);
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evict(names);
            return;
        }
        // 等达梦事务提交后再删缓存，避免并发请求读到提交前的数据并重新缓存。
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evict(names);
            }
        });
    }

    private void evict(String[] names) {
        for (String name : names) {
            synchronized (lock(name)) {
                try {
                    redis.delete(PREFIX + name);
                } catch (DataAccessException exception) {
                    unavailable(exception);
                    return;
                }
            }
        }
    }

    private Object lock(String name) {
        return locks[(name.hashCode() & Integer.MAX_VALUE) % locks.length];
    }

    private void unavailable(Exception exception) {
        long now = System.currentTimeMillis();
        if (now >= retryAfter) log.warn("Redis 暂不可用，目录查询回源达梦数据库 ({})",
                exception.getClass().getSimpleName());
        // 短时间内直接查达梦，避免 Redis 故障时每次目录请求都等待连接超时。
        retryAfter = now + 5_000;
    }
}
