package io.board.articleread.cache;

import io.board.common.dataserializer.DataSerializer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doNothing;

@ExtendWith(MockitoExtension.class)
class OptimizedCacheConcurrencyBenchmarkTest {

    @InjectMocks
    private OptimizedCacheManager optimizedCacheManager;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private OptimizedCacheLockProvider optimizedCacheLockProvider;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Test
    @DisplayName("논리적으로 만료된 캐시에 동시 요청이 들어오면 원본 데이터 재조회는 1회로 제한된다")
    void benchmarkExpiredCacheRefreshUnderConcurrentRequests() throws Exception {
        int requestCount = 100;
        long ttlSeconds = 1L;
        String cacheKey = "articleViewCount::42";

        OptimizedCache expiredCache = OptimizedCache.of(123L, Duration.ofSeconds(-1));
        String cachedData = DataSerializer.serialize(expiredCache);

        given(stringRedisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get(cacheKey)).willReturn(cachedData);
        doNothing().when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        AtomicBoolean lockGranted = new AtomicBoolean(false);
        given(optimizedCacheLockProvider.lock(cacheKey)).willAnswer(invocation ->
                lockGranted.compareAndSet(false, true)
                        ? Optional.of("owner-token")
                        : Optional.empty());
        given(optimizedCacheLockProvider.unLock(cacheKey, "owner-token")).willReturn(true);

        AtomicInteger originCallCount = new AtomicInteger();
        AtomicInteger refreshedResponseCount = new AtomicInteger();
        AtomicInteger staleResponseCount = new AtomicInteger();

        ExecutorService executorService = Executors.newFixedThreadPool(requestCount);
        CountDownLatch ready = new CountDownLatch(requestCount);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(requestCount);
        List<Throwable> failures = new ArrayList<>();

        for (int i = 0; i < requestCount; i++) {
            executorService.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    Object result = optimizedCacheManager.process(
                            "articleViewCount",
                            ttlSeconds,
                            new Object[]{42L},
                            Long.class,
                            () -> {
                                originCallCount.incrementAndGet();
                                Thread.sleep(100);
                                return 999L;
                            }
                    );

                    if (Long.valueOf(999L).equals(result)) {
                        refreshedResponseCount.incrementAndGet();
                    } else if (Long.valueOf(123L).equals(result)) {
                        staleResponseCount.incrementAndGet();
                    }
                } catch (Throwable throwable) {
                    synchronized (failures) {
                        failures.add(throwable);
                    }
                } finally {
                    done.countDown();
                }
            });
        }

        assertThat(ready.await(3, TimeUnit.SECONDS)).isTrue();

        long startNanos = System.nanoTime();
        start.countDown();
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

        executorService.shutdownNow();

        assertThat(failures).isEmpty();
        assertThat(originCallCount.get()).isEqualTo(1);
        assertThat(refreshedResponseCount.get()).isEqualTo(1);
        assertThat(staleResponseCount.get()).isEqualTo(requestCount - 1);

        System.out.printf(
                "Concurrent requests=%d, origin refresh calls=%d, stale cache responses=%d, elapsed=%dms%n",
                requestCount,
                originCallCount.get(),
                staleResponseCount.get(),
                elapsedMillis
        );
    }

}
