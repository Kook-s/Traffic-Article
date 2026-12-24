package io.board.article.service;

import io.board.article.entity.Article;
import io.board.article.entity.BoardArticleCount;
import io.board.article.repository.ArticleRepository;
import io.board.article.repository.BoardArticleCountRepository;
import io.board.common.event.EventType;
import io.board.common.event.payload.ArticleDeletedEventPayload;
import io.board.common.outboxmessagerelay.OutboxEventPublisher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ArticleServiceDeleteTest {

    @Mock
    private ArticleRepository articleRepository;

    @Mock
    private BoardArticleCountRepository boardArticleCountRepository;

    @Mock
    private OutboxEventPublisher outboxEventPublisher;

    @InjectMocks
    private ArticleService articleService;

    @Test
    void deletedEventContainsRemainingArticleCount() {
        given(articleRepository.findById(1000L))
                .willReturn(Optional.of(Article.create(1000L, "title", "content", 1L, 1L)));
        given(boardArticleCountRepository.findById(1L))
                .willReturn(Optional.of(BoardArticleCount.init(1L, 29L)));

        articleService.delete(1000L);

        ArgumentCaptor<ArticleDeletedEventPayload> payload = ArgumentCaptor.forClass(ArticleDeletedEventPayload.class);
        verify(outboxEventPublisher).publish(eq(EventType.ARTICLE_DELETED), payload.capture(), eq(1L));
        assertThat(payload.getValue().getBoardArticleCount()).isEqualTo(29L);
    }
}
