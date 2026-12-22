import http from 'k6/http';
import { check } from 'k6';

const baseUrl = __ENV.BASE_URL || 'http://127.0.0.1:9002';
const articleId = __ENV.ARTICLE_ID || '440000000000000001';
const mode = __ENV.MODE || 'pessimistic-lock-1';
const testCase = __ENV.CASE || 'first-write';
const vus = Number(__ENV.VUS || '100');
const userBase = Number(__ENV.USER_BASE || '3000000');
const duplicateUserId = Number(__ENV.DUPLICATE_USER_ID || '3999999');
const expectedCount = __ENV.EXPECTED_COUNT === undefined
    ? null
    : Number(__ENV.EXPECTED_COUNT);

if (!['first-write', 'duplicate'].includes(testCase)) {
    throw new Error(`unsupported CASE=${testCase}`);
}

export const options = {
    scenarios: {
        concurrent_likes: {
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
    const response = http.get(`${baseUrl}/v1/article-like/articles/${articleId}/count`);
    if (response.status !== 200 || Number(response.body) !== 0) {
        throw new Error(`fixture count must be 0: status=${response.status}, body=${response.body}`);
    }
}

export default function () {
    const userId = testCase === 'duplicate' ? duplicateUserId : userBase + __VU;
    const response = http.post(
        `${baseUrl}/v1/article-like/articles/${articleId}/users/${userId}/${mode}`,
        null,
        { tags: { case: testCase, mode } },
    );

    check(response, {
        'like request returned 2xx': (res) => res.status >= 200 && res.status < 300,
    });
}

export function teardown() {
    const response = http.get(`${baseUrl}/v1/article-like/articles/${articleId}/count`);
    check(response, {
        'final count is readable': (res) => res.status === 200,
        'final count matches expectation': (res) =>
            expectedCount === null || Number(res.body) === expectedCount,
    });
}
