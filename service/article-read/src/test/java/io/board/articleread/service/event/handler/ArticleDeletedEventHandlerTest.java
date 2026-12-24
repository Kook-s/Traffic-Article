package io.board.articleread.service.event.handler;

import io.board.articleread.repository.ArticleIdListRepository;
import io.board.articleread.repository.ArticleQueryModelRepository;
import io.board.articleread.repository.BoardArticleCountRepository;
import io.board.common.event.Event;
import io.board.common.event.EventType;
import io.board.common.event.payload.ArticleDeletedEventPayload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ArticleDeletedEventHandlerTest {

    @Mock
    private ArticleIdListRepository articleIdListRepository;

    @Mock
    private BoardArticleCountRepository boardArticleCountRepository;

    @Mock
    private ArticleQueryModelRepository articleQueryModelRepository;

    @InjectMocks
    private ArticleDeletedEventHandler handler;

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void storesBoardArticleCountInsteadOfArticleId() {
        Event event = Event.of(
                1L,
                EventType.ARTICLE_DELETED,
                ArticleDeletedEventPayload.builder()
                        .articleId(1000L)
                        .boardId(1L)
                        .boardArticleCount(29L)
                        .build()
        );

        handler.handle(event);

        verify(boardArticleCountRepository).createOrUpdate(1L, 29L);
        verify(articleIdListRepository).delete(1L, 1000L);
        verify(articleQueryModelRepository).delete(1000L);
    }
}
