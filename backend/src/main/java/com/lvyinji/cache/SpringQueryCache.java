package com.lvyinji.cache;

import java.util.Arrays;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class SpringQueryCache {
    private final CachedJson cachedJson;
    private final ObjectMapper json;
    private final boolean enabled;
    private final Object[] locks = new Object[32];

    public SpringQueryCache(CachedJson cachedJson, ObjectMapper json,
                            @Value("${lvyinji.cache.enabled:true}") boolean enabled,
                            @Value("${lvyinji.cache.implementation:spring}") String implementation) {
        this.cachedJson = cachedJson;
        this.json = json;
        this.enabled = enabled && "spring".equals(implementation);
        Arrays.setAll(locks, index -> new Object());
    }

    public <T> T get(String key, TypeReference<T> type, Supplier<T> load) {
        if (!enabled) return load.get();
        // 同一个键的回填和失效共用一把进程内锁，避免并发回填旧值。
        synchronized (lock(key)) {
            try {
                String value = cachedJson.read(key, () -> json.writeValueAsString(load.get()));
                return json.readValue(value, type);
            } catch (JacksonException exception) {
                cachedJson.evict(key);
                return load.get();
            }
        }
    }

    public void evictAfterCommit(String... keys) {
        if (!enabled) return;
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evict(keys);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evict(keys);
            }
        });
    }

    private void evict(String[] keys) {
        for (String key : keys) {
            synchronized (lock(key)) {
                cachedJson.evict(key);
            }
        }
    }

    private Object lock(String key) {
        return locks[Math.floorMod(key.hashCode(), locks.length)];
    }
}
