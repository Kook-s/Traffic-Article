import http from 'k6/http';
import { check, sleep } from 'k6';

const baseUrl = __ENV.BASE_URL || 'http://127.0.0.1:9005';
const articleId = __ENV.ARTICLE_ID || '311913562474602496';
const logicalTtlSeconds = Number(__ENV.LOGICAL_TTL_SECONDS || '1');
const vus = Number(__ENV.VUS || '100');

export const options = {
    scenarios: {
        expired_key_burst: {
            executor: 'per-vu-iterations',
            vus,
            iterations: 1,
            maxDuration: '10s',
        },
    },
    thresholds: {
        checks: ['rate==1'],
        http_req_failed: ['rate==0'],
    },
};

export function setup() {
    const warmup = http.get(`${baseUrl}/v1/articles/${articleId}`, {
        tags: { phase: 'warmup', route: 'article-detail' },
    });
    if (warmup.status !== 200) {
        throw new Error(`warmup failed: status=${warmup.status}, body=${warmup.body}`);
    }

    sleep(logicalTtlSeconds + 0.3);
}

export default function () {
    const response = http.get(`${baseUrl}/v1/articles/${articleId}`, {
        tags: { phase: 'expired-key-burst', route: 'article-detail' },
    });

    check(response, {
        'status is 200': (res) => res.status === 200,
        'returns requested article': (res) => {
            try {
                return res.json('articleId') !== undefined
                    && res.json('title') === 'title'
                    && res.json('boardId') === 1;
            } catch (_) {
                return false;
            }
        },
    });
}
