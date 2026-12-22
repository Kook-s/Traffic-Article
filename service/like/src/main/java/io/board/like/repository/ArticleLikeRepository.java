package io.board.like.repository;

import io.board.like.entity.ArticleLike;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;


@Repository
public interface ArticleLikeRepository extends JpaRepository<ArticleLike, Long> {

    Optional<ArticleLike> findByArticleIdAndUserId(Long articleId, Long userId);

    @Modifying
    @Query(
            value = "insert ignore into article_like " +
                    "(article_like_id, article_id, user_id, created_at) " +
                    "values (:articleLikeId, :articleId, :userId, :createdAt)",
            nativeQuery = true
    )
    int insertIfAbsent(
            @Param("articleLikeId") Long articleLikeId,
            @Param("articleId") Long articleId,
            @Param("userId") Long userId,
            @Param("createdAt") LocalDateTime createdAt
    );

    @Modifying
    @Query(
            value = "delete from article_like " +
                    "where article_id = :articleId and user_id = :userId",
            nativeQuery = true
    )
    int deleteIfPresent(
            @Param("articleId") Long articleId,
            @Param("userId") Long userId
    );
}
