import http from 'k6/http';
import { check } from 'k6';

const baseUrl = __ENV.BASE_URL || 'http://127.0.0.1:9003';
const articleId = __ENV.ARTICLE_ID || '430000000000000001';
const vus = Number(__ENV.VUS || '100');
const userBase = Number(__ENV.USER_BASE || '2000000');

export const options = {
    scenarios: {
        unique_viewers: {
            executor: 'per-vu-iterations',
            vus,
            iterations: 1,
            maxDuration: '30s',
        },
    },
    thresholds: {
        dropped_iterations: ['count==0'],
    },
};

export function setup() {
    const response = http.get(`${baseUrl}/v1/article-views/articles/${articleId}/count`);
    if (response.status !== 200 || Number(response.body) !== 0) {
        throw new Error(`fixture count must be 0: status=${response.status}, body=${response.body}`);
    }
}

export default function () {
    const userId = userBase + __VU;
    const response = http.post(
        `${baseUrl}/v1/article-views/articles/${articleId}/users/${userId}`,
        null,
        { tags: { route: 'view-increase' } },
    );

    check(response, {
        'view increase succeeded': (res) => res.status === 200,
    });
}

export function teardown() {
    const response = http.get(`${baseUrl}/v1/article-views/articles/${articleId}/count`);
    check(response, {
        'redis count equals unique viewers': (res) =>
            res.status === 200 && Number(res.body) === vus,
    });
}
