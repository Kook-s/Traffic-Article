package io.board.articleread.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class BoardArticleCountRepositoryTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Test
    void returnsNullOnCacheMissSoServiceCanLoadOriginCount() {
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get("article-read::board-article-count::board::1")).willReturn(null);

        BoardArticleCountRepository repository = new BoardArticleCountRepository(redisTemplate);

        assertThat(repository.read(1L)).isNull();
    }

    @Test
    void returnsCachedCountOnCacheHit() {
        given(redisTemplate.opsForValue()).willReturn(valueOperations);
        given(valueOperations.get("article-read::board-article-count::board::1")).willReturn("30");

        BoardArticleCountRepository repository = new BoardArticleCountRepository(redisTemplate);

        assertThat(repository.read(1L)).isEqualTo(30L);
    }
}
