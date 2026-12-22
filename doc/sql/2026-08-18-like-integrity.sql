-- One-time migration for the article_like schema.
-- 1. Keep the oldest row when the original schema contains duplicate user likes.
DELETE duplicate_like
FROM article_like duplicate_like
JOIN article_like keep_like
  ON duplicate_like.article_id = keep_like.article_id
 AND duplicate_like.user_id = keep_like.user_id
 AND duplicate_like.article_like_id > keep_like.article_like_id;

-- 2. Rebuild aggregate rows from the deduplicated source of truth.
UPDATE article_like_count count_row
LEFT JOIN (
    SELECT article_id, COUNT(*) AS actual_count
    FROM article_like
    GROUP BY article_id
) actual ON actual.article_id = count_row.article_id
SET count_row.like_count = COALESCE(actual.actual_count, 0);

INSERT INTO article_like_count(article_id, like_count, version)
SELECT article_id, COUNT(*), 0
FROM article_like
GROUP BY article_id
ON DUPLICATE KEY UPDATE like_count = VALUES(like_count);

-- 3. Make one user-like per article a database invariant.
ALTER TABLE article_like
ADD CONSTRAINT uk_article_like_article_user UNIQUE (article_id, user_id);
