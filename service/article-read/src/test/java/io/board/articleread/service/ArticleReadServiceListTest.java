package io.board.articleread.service;

import io.board.articleread.client.ArticleClient;
import io.board.articleread.client.CommentClient;
import io.board.articleread.client.LikeClient;
import io.board.articleread.client.ViewClient;
import io.board.articleread.repository.ArticleIdListRepository;
import io.board.articleread.repository.ArticleQueryModel;
import io.board.articleread.repository.ArticleQueryModelRepository;
import io.board.articleread.repository.BoardArticleCountRepository;
import io.board.articleread.service.response.ArticleReadPageResponse;
import io.board.articleread.service.response.ArticleReadResponse;
import io.board.common.event.payload.ArticleCreatedEventPayload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ArticleReadServiceListTest {

    @Mock
    private ArticleClient articleClient;
    @Mock
    private CommentClient commentClient;
    @Mock
    private LikeClient likeClient;
    @Mock
    private ViewClient viewClient;
    @Mock
    private ArticleQueryModelRepository articleQueryModelRepository;
    @Mock
    private ArticleIdListRepository articleIdListRepository;
    @Mock
    private BoardArticleCountRepository boardArticleCountRepository;

    @InjectMocks
    private ArticleReadService articleReadService;

    @Test
    void readsViewCountsOnceAndKeepsArticleOrder() {
        List<Long> ids = List.of(3L, 2L, 1L);
        given(articleIdListRepository.readAll(1L, 0L, 3L)).willReturn(ids);
        given(articleQueryModelRepository.readAll(ids))
                .willReturn(Map.of(1L, model(1L), 2L, model(2L), 3L, model(3L)));
        given(viewClient.countAll(ids)).willReturn(new long[]{30L, 20L, 10L});
        given(boardArticleCountRepository.read(1L)).willReturn(3L);

        ArticleReadPageResponse response = articleReadService.readAll(1L, 1L, 3L);

        assertThat(response.getArticles()).extracting(ArticleReadResponse::getArticleId)
                .containsExactly(3L, 2L, 1L);
        assertThat(response.getArticles()).extracting(ArticleReadResponse::getArticleViewCount)
                .containsExactly(30L, 20L, 10L);
        verify(viewClient, times(1)).countAll(ids);
        verify(viewClient, never()).count(anyLong());
    }

    private ArticleQueryModel model(Long articleId) {
        return ArticleQueryModel.create(ArticleCreatedEventPayload.builder()
                .articleId(articleId)
                .boardId(1L)
                .build());
    }
}
