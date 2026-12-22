package io.board.view.service;

import io.board.view.repository.ArticleViewCountRepository;
import io.board.view.repository.ArticleViewDistributedLockRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ArticleViewServiceTest {

    @InjectMocks
    private ArticleViewService articleViewService;

    @Mock
    private ArticleViewCountRepository articleViewCountRepository;

    @Mock
    private ArticleViewCountBackUpProcessor articleViewCountBackUpProcessor;

    @Mock
    private ArticleViewDistributedLockRepository articleViewDistributedLockRepository;

    @Test
    void backsUpAccumulatedViewCountInsteadOfUserId() {
        long articleId = 42L;
        long userId = 7L;
        given(articleViewDistributedLockRepository.lock(
                articleId, userId, Duration.ofMinutes(10)))
                .willReturn(true);
        given(articleViewCountRepository.increase(articleId)).willReturn(100L);

        Long result = articleViewService.increase(articleId, userId);

        assertThat(result).isEqualTo(100L);
        verify(articleViewCountBackUpProcessor).backUp(articleId, 100L);
        verify(articleViewCountBackUpProcessor, never()).backUp(articleId, userId);
    }

    @Test
    void duplicateViewerDoesNotIncreaseOrBackUp() {
        long articleId = 42L;
        long userId = 7L;
        given(articleViewDistributedLockRepository.lock(
                articleId, userId, Duration.ofMinutes(10)))
                .willReturn(false);
        given(articleViewCountRepository.read(articleId)).willReturn(99L);

        Long result = articleViewService.increase(articleId, userId);

        assertThat(result).isEqualTo(99L);
        verify(articleViewCountRepository, never()).increase(articleId);
        verify(articleViewCountBackUpProcessor, never()).backUp(articleId, 99L);
    }
}
