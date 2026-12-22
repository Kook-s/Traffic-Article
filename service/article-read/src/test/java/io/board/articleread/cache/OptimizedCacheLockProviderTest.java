package io.board.articleread.cache;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OptimizedCacheLockProviderTest {

    @InjectMocks
    private OptimizedCacheLockProvider lockProvider;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Test
    void returnsOwnerTokenWhenLockIsAcquired() {
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.setIfAbsent(
                eq("optimized_cache_lock::cache-key"),
                anyString(),
                eq(Duration.ofSeconds(3))))
                .willReturn(true);

        Optional<String> ownerToken = lockProvider.lock("cache-key");

        assertThat(ownerToken).isPresent();
        assertThat(ownerToken.get()).isNotBlank();
        verify(valueOperations).setIfAbsent(
                "optimized_cache_lock::cache-key",
                ownerToken.get(),
                Duration.ofSeconds(3)
        );
    }

    @Test
    void unlockPassesOwnerTokenToCompareAndDeleteScript() {
        String ownerToken = "owner-token";
        given(redisTemplate.execute(
                any(RedisScript.class),
                eq(List.of("optimized_cache_lock::cache-key")),
                eq(ownerToken)))
                .willReturn(1L);

        boolean unlocked = lockProvider.unLock("cache-key", ownerToken);

        assertThat(unlocked).isTrue();
        verify(redisTemplate).execute(
                any(RedisScript.class),
                eq(List.of("optimized_cache_lock::cache-key")),
                eq(ownerToken)
        );
    }
}
