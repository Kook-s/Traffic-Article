package io.board.like.service;

import io.board.common.event.EventType;
import io.board.common.event.payload.ArticleLikedEventPayload;
import io.board.common.outboxmessagerelay.OutboxEventPublisher;
import io.board.like.entity.ArticleLikeCount;
import io.board.like.repository.ArticleLikeCountRepository;
import io.board.like.repository.ArticleLikeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ArticleLikeServiceTest {

    @InjectMocks
    private ArticleLikeService articleLikeService;

    @Mock
    private ArticleLikeRepository articleLikeRepository;

    @Mock
    private ArticleLikeCountRepository articleLikeCountRepository;

    @Mock
    private OutboxEventPublisher outboxEventPublisher;

    @Test
    void duplicateLikeDoesNotIncreaseCountOrPublishEvent() {
        long articleId = 42L;
        long userId = 7L;
        given(articleLikeRepository.insertIfAbsent(
                anyLong(), eq(articleId), eq(userId), any(LocalDateTime.class)))
                .willReturn(0);

        articleLikeService.likeAtomicUpdate(articleId, userId);

        verify(articleLikeCountRepository, never()).increaseOrCreate(articleId);
        verify(outboxEventPublisher, never()).publish(
                any(), any(), anyLong());
    }

    @Test
    void firstLikeCreatesOrIncrementsCountAndPublishesAbsoluteCount() {
        long articleId = 42L;
        long userId = 7L;
        given(articleLikeRepository.insertIfAbsent(
                anyLong(), eq(articleId), eq(userId), any(LocalDateTime.class)))
                .willReturn(1);
        given(articleLikeCountRepository.findById(articleId))
                .willReturn(Optional.of(ArticleLikeCount.init(articleId, 1L)));

        articleLikeService.likeAtomicUpdate(articleId, userId);

        verify(articleLikeCountRepository).increaseOrCreate(articleId);
        verify(outboxEventPublisher).publish(
                eq(EventType.ARTICLE_LIKED),
                any(ArticleLikedEventPayload.class),
                eq(articleId)
        );
    }
}
