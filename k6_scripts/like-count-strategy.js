import http from 'k6/http';
import { check } from 'k6';
import { Counter, Rate, Trend } from 'k6/metrics';

const baseUrl = __ENV.BASE_URL || 'http://127.0.0.1:9002';
const mode = __ENV.MODE || 'pessimistic-lock-1';
const articleId = __ENV.ARTICLE_ID || '420000000000000001';
const userBase = Number(__ENV.USER_BASE || '1000000');
const vus = Number(__ENV.VUS || '100');
const iterationsPerVu = Number(__ENV.ITERATIONS_PER_VU || '10');

const acceptedModes = new Set([
    'pessimistic-lock-1',
    'pessimistic-lock-2',
    'optimistic-lock',
]);

if (!acceptedModes.has(mode)) {
    throw new Error(`unsupported MODE=${mode}`);
}

const successfulWrites = new Counter('like_write_successes');
const failedWrites = new Counter('like_write_failures');
const writeSuccessRate = new Rate('like_write_success_rate');
const writeDuration = new Trend('like_write_duration', true);

export const options = {
    scenarios: {
        concurrent_likes: {
            executor: 'per-vu-iterations',
            vus,
            iterations: iterationsPerVu,
            maxDuration: __ENV.MAX_DURATION || '2m',
        },
    },
    thresholds: {
        dropped_iterations: ['count==0'],
    },
};

export function setup() {
    const response = http.get(
        `${baseUrl}/v1/article-like/articles/${articleId}/count`,
        { tags: { phase: 'fixture-check', mode } },
    );
    if (response.status !== 200 || Number(response.body) !== 0) {
        throw new Error(
            `fixture must contain count row initialized to 0: status=${response.status}, body=${response.body}`,
        );
    }
}

export default function () {
    const userId = userBase + (__ITER * vus) + __VU;
    const response = http.post(
        `${baseUrl}/v1/article-like/articles/${articleId}/users/${userId}/${mode}`,
        null,
        { tags: { phase: 'concurrent-write', mode } },
    );

    const succeeded = response.status >= 200 && response.status < 300;
    writeSuccessRate.add(succeeded, { mode });
    writeDuration.add(response.timings.duration, { mode });
    if (succeeded) {
        successfulWrites.add(1, { mode });
    } else {
        failedWrites.add(1, { mode, status: String(response.status) });
    }

    check(response, {
        'like request succeeded': () => succeeded,
    }, { mode });
}

export function teardown() {
    const response = http.get(
        `${baseUrl}/v1/article-like/articles/${articleId}/count`,
        { tags: { phase: 'result-check', mode } },
    );
    check(response, {
        'final count is readable': (res) => res.status === 200 && Number(res.body) >= 0,
    }, { mode });
}
