package io.board.articleread.cache;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class OptimizedCacheLockProvider {
    private final StringRedisTemplate redisTemplate;

    private static final String KEY_PREFIX = "optimized_cache_lock::";
    private static final Duration LOCK_TTL = Duration.ofSeconds(3);
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                    "return redis.call('del', KEYS[1]) else return 0 end",
            Long.class
    );

    public Optional<String> lock(String key) {
        String ownerToken = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(
                generateLockKey(key),
                ownerToken,
                LOCK_TTL
        );
        return Boolean.TRUE.equals(acquired) ? Optional.of(ownerToken) : Optional.empty();
    }

    public boolean unLock(String key, String ownerToken) {
        Long deleted = redisTemplate.execute(
                UNLOCK_SCRIPT,
                List.of(generateLockKey(key)),
                ownerToken
        );
        return Long.valueOf(1L).equals(deleted);
    }

    private String generateLockKey(String key) {
        return KEY_PREFIX + key;
    }
}
