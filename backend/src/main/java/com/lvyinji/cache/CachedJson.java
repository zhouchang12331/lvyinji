package com.lvyinji.cache;

import java.util.function.Supplier;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

@Component
public class CachedJson {
    @Cacheable(cacheNames = "queries", key = "#p0")
    public String read(String key, Supplier<String> load) {
        return load.get();
    }

    @CacheEvict(cacheNames = "queries", key = "#p0")
    public void evict(String key) {
    }
}
