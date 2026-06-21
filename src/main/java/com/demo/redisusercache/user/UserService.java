package com.demo.redisusercache.user;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {

    private static final String CACHE_PREFIX = "user:";

    private final UserRepository userRepository;
    private final RedisTemplate<String, Object> redisTemplate;

    @Value("${cache.ttl-seconds}")
    private long ttlSeconds;

    private final AtomicLong cacheHits = new AtomicLong();
    private final AtomicLong cacheMisses = new AtomicLong();

    public User getUser(String id) {
        String key = CACHE_PREFIX + id;

        // 1. Check Redis first
        User cached = (User) redisTemplate.opsForValue().get(key);
        if (cached != null) {
            cacheHits.incrementAndGet();
            log.debug("Cache HIT for user {}", id);
            return cached;
        }

        // 2. Cache miss — fetch from Postgres
        cacheMisses.incrementAndGet();
        log.debug("Cache MISS for user {}", id);
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));

        // 3. Store in Redis with TTL
        redisTemplate.opsForValue().set(key, user, Duration.ofSeconds(ttlSeconds));
        return user;
    }

    public User createUser(String name, String email, int age) {
        User user = new User();
        user.setId(UUID.randomUUID().toString());
        user.setName(name);
        user.setEmail(email);
        user.setAge(age);
        user.setCreatedAt(LocalDateTime.now());
        // Write only to DB — cache gets populated on first read (cache-aside)
        return userRepository.save(user);
    }

    public User updateUser(String id, String name, String email, int age) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        user.setName(name);
        user.setEmail(email);
        user.setAge(age);
        userRepository.save(user);

        // Invalidate cache so next read fetches fresh data from DB
        redisTemplate.delete(CACHE_PREFIX + id);
        log.debug("Cache invalidated for user {}", id);
        return user;
    }

    public void deleteUser(String id) {
        userRepository.deleteById(id);
        redisTemplate.delete(CACHE_PREFIX + id);
        log.debug("Deleted user {} from DB and cache", id);
    }

    public CacheStats getStats() {
        long hits = cacheHits.get();
        long misses = cacheMisses.get();
        long total = hits + misses;
        double hitRate = total == 0 ? 0.0 : (double) hits / total;
        return new CacheStats(hits, misses, total, hitRate);
    }

    public record CacheStats(long hits, long misses, long total, double hitRate) {}
}
