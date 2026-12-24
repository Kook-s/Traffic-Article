package io.board.comment.service;

import io.board.comment.repository.ArticleCommentCountRepository;
import io.board.comment.repository.CommentRepositoryV2;
import io.board.comment.service.request.CommentCreateRequestV2;
import io.board.comment.service.response.CommentResponse;
import io.board.common.event.EventType;
import io.board.common.snowflake.Snowflake;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 트랜잭션 경계를 확인하는 테스트라 테스트 메서드에 @Transactional을 붙이지 않는다.
 * 로컬 MySQL과 Redis가 필요하다.
 */
@SpringBootTest
class CommentServiceV2DeleteTest {

    private static final Snowflake SNOWFLAKE = new Snowflake();

    @Autowired
    CommentServiceV2 commentService;
    @Autowired
    CommentRepositoryV2 commentRepository;
    @Autowired
    ArticleCommentCountRepository articleCommentCountRepository;
    @Autowired
    JdbcTemplate jdbcTemplate;

    // 전송이 완료되지 않게 해서 저장된 Outbox를 확인한다.
    @MockitoBean(name = "messageRelayKafkaTemplate")
    KafkaTemplate<String, String> kafkaTemplate;

    private final Long articleId = SNOWFLAKE.nextId();
    private final Long otherArticleId = SNOWFLAKE.nextId();

    @AfterEach
    void cleanUp() {
        for (Long id : new Long[]{articleId, otherArticleId}) {
            jdbcTemplate.update("delete from comment_v2 where article_id = ?", id);
            jdbcTemplate.update("delete from article_comment_count where article_id = ?", id);
            jdbcTemplate.update("delete from outbox where payload like ?", "%" + id + "%");
        }
    }

    @Test
    @DisplayName("답글이 있는 댓글을 삭제하면 삭제 표시와 이벤트가 저장된다.")
    void deleteShouldPersistMarkIfHasChildren() {
        CommentResponse parent = create(articleId, null);
        create(articleId, parent.getPath());

        commentService.delete(parent.getCommentId());

        assertThat(commentRepository.findById(parent.getCommentId()).orElseThrow().getDeleted()).isTrue();
        assertThat(countDeletedEvents(parent.getCommentId())).isEqualTo(1);
    }

    @Test
    @DisplayName("답글이 없는 댓글을 삭제하면 행 삭제, 댓글 수 감소, 이벤트가 함께 저장된다.")
    void deleteShouldRemoveCommentAndDecreaseCount() {
        CommentResponse comment = create(articleId, null);

        commentService.delete(comment.getCommentId());

        assertThat(commentRepository.findById(comment.getCommentId())).isEmpty();
        assertThat(commentService.count(articleId)).isZero();
        assertThat(countDeletedEvents(comment.getCommentId())).isEqualTo(1);
    }

    @Test
    @DisplayName("마지막 답글을 삭제하면 삭제 표시된 부모도 함께 정리된다.")
    void deleteShouldRemoveDeletedParentRecursively() {
        CommentResponse parent = create(articleId, null);
        CommentResponse child = create(articleId, parent.getPath());
        commentService.delete(parent.getCommentId());

        commentService.delete(child.getCommentId());

        assertThat(commentRepository.findById(child.getCommentId())).isEmpty();
        assertThat(commentRepository.findById(parent.getCommentId())).isEmpty();
        assertThat(commentService.count(articleId)).isZero();
    }

    @Test
    @DisplayName("다른 게시글에 같은 경로의 댓글이 있어도 해당 게시글의 부모만 찾는다.")
    void parentShouldBeFoundWithinArticle() {
        CommentResponse other = create(otherArticleId, null);
        CommentResponse parent = create(articleId, null);
        assertThat(other.getPath()).isEqualTo(parent.getPath());

        CommentResponse child = create(articleId, parent.getPath());
        commentService.delete(parent.getCommentId());
        commentService.delete(child.getCommentId());

        assertThat(commentRepository.findById(parent.getCommentId())).isEmpty();
        assertThat(commentRepository.findById(other.getCommentId())).isPresent();
        assertThat(commentService.count(otherArticleId)).isEqualTo(1L);
    }

    private CommentResponse create(Long articleId, String parentPath) {
        CommentCreateRequestV2 request = new CommentCreateRequestV2();
        ReflectionTestUtils.setField(request, "articleId", articleId);
        ReflectionTestUtils.setField(request, "content", "content");
        ReflectionTestUtils.setField(request, "parentPath", parentPath);
        ReflectionTestUtils.setField(request, "writerId", 1L);
        return commentService.create(request);
    }

    private Integer countDeletedEvents(Long commentId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from outbox where event_type = ? and payload like ?",
                Integer.class,
                EventType.COMMENT_DELETED.name(), "%" + commentId + "%"
        );
    }
}
