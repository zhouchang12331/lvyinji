package com.lvyinji.cache;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.SimpleCacheErrorHandler;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.RedisSerializer;

@Configuration(proxyBeanMethods = false)
@EnableCaching
public class SpringCacheConfig implements CachingConfigurer {
    @Bean
    CacheManager cacheManager(RedisConnectionFactory connections,
                              @Value("${lvyinji.cache.enabled:true}") boolean enabled,
                              @Value("${lvyinji.cache.implementation:spring}") String implementation) {
        if (!enabled || "legacy".equals(implementation)) return new NoOpCacheManager();
        if (!"spring".equals(implementation)) {
            throw new IllegalArgumentException("lvyinji.cache.implementation 只能为 spring 或 legacy");
        }
        var config = RedisCacheConfiguration.defaultCacheConfig()
                .computePrefixWith(name -> "lvyinji:spring:v1:" + name + ":")
                .serializeValuesWith(SerializationPair.fromSerializer(RedisSerializer.string()))
                .disableCachingNullValues()
                .entryTtl((key, value) -> Duration.ofSeconds(("null".equals(value) ? 15 : 45)
                        + ThreadLocalRandom.current().nextInt(16)));
        return RedisCacheManager.builder(connections).cacheDefaults(config).build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new SimpleCacheErrorHandler() {
            @Override
            public void handleCacheGetError(RuntimeException error, Cache cache, Object key) {
                if (!(error instanceof DataAccessException)) super.handleCacheGetError(error, cache, key);
            }

            @Override
            public void handleCachePutError(RuntimeException error, Cache cache, Object key, Object value) {
                if (!(error instanceof DataAccessException)) super.handleCachePutError(error, cache, key, value);
            }

            @Override
            public void handleCacheEvictError(RuntimeException error, Cache cache, Object key) {
                if (!(error instanceof DataAccessException)) super.handleCacheEvictError(error, cache, key);
            }
        };
    }
}
