package io.board.articleread.client;

import io.board.articleread.cache.OptimizedCacheable;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class ViewClient {
    private RestClient restClient;

    @Value("${endpoints.board-view-service.url}")
    private String viewServiceUrl;

    @PostConstruct
    public void initRestClient() {
        restClient = RestClient.create(viewServiceUrl);
    }

    // 레디스에서 데이터를 조회해본다.
    // 레디스에 데이터가 없다면, count 메소드 내부 로직이 호출되면서, viewService로 원본 데이터 요청한다. 그리고 레디스에 데이터를 넣는다.
    // 레디스에 데이터가 있다면, 그 데이터를 그대로 반환한다.
//    @Cacheable(key = "#articleId", value = "articleViewCount")
    @OptimizedCacheable(type = "articleViewCount", ttlSeconds = 1)
    public long count(Long articleId) {
        log.info("[ViewCount.count] articleId={}", articleId);
        try {
            return restClient.get()
                    .uri("/v1/article-views/articles/{articleId}/count" , articleId)
                    .retrieve()
                    .body(Long.class);

        } catch (Exception e) {
            log.error("[ViewClient.count] articleId= {}", articleId, e);
            return 0;
        }
    }

    // 목록 조회용. 글마다 캐시와 view 서비스를 따로 조회하지 않도록 한 번에 가져온다.
    // 반환 순서는 articleIds 순서와 같다.
    @OptimizedCacheable(type = "articleViewCounts", ttlSeconds = 1)
    public long[] countAll(List<Long> articleIds) {
        log.info("[ViewClient.countAll] size={}", articleIds.size());
        try {
            return restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1/article-views/count")
                            .queryParam("articleIds", articleIds)
                            .build())
                    .retrieve()
                    .body(long[].class);
        } catch (Exception e) {
            log.error("[ViewClient.countAll] articleIds={}", articleIds, e);
            return new long[articleIds.size()];
        }
    }
}
