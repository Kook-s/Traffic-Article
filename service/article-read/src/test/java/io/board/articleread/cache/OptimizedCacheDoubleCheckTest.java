package io.board.articleread.cache;

import io.board.common.dataserializer.DataSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OptimizedCacheDoubleCheckTest {

    @InjectMocks
    private OptimizedCacheManager optimizedCacheManager;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private OptimizedCacheLockProvider optimizedCacheLockProvider;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Test
    void avoidsDuplicateRefreshWhenCacheBecameFreshBeforeLockAcquisition() throws Throwable {
        String cacheKey = "articleViewCount::42";
        String expiredData = DataSerializer.serialize(OptimizedCache.of(123L, Duration.ofSeconds(-1)));
        String refreshedData = DataSerializer.serialize(OptimizedCache.of(999L, Duration.ofSeconds(10)));

        given(stringRedisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(cacheKey)).willReturn(expiredData, refreshedData);
        given(optimizedCacheLockProvider.lock(cacheKey)).willReturn(Optional.of("owner-token"));
        given(optimizedCacheLockProvider.unLock(cacheKey, "owner-token")).willReturn(true);

        AtomicInteger originCallCount = new AtomicInteger();
        Object result = optimizedCacheManager.process(
                "articleViewCount", 1L, new Object[]{42L}, Long.class,
                () -> {
                    originCallCount.incrementAndGet();
                    return 1000L;
                }
        );

        assertThat(result).isEqualTo(999L);
        assertThat(originCallCount.get()).isZero();
        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }
}
