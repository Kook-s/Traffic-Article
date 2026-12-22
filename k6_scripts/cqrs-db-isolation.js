import http from 'k6/http';
import { check } from 'k6';

const target = __ENV.TARGET || 'cqrs';
const baseUrl = __ENV.BASE_URL || (target === 'direct'
    ? 'http://127.0.0.1:9000'
    : 'http://127.0.0.1:9005');
const boardId = __ENV.BOARD_ID || '1';
const pageSize = Number(__ENV.PAGE_SIZE || '30');
const rate = Number(__ENV.RATE || '30');
const duration = __ENV.DURATION || '30s';

export const options = {
    scenarios: {
        fixed_list_traffic: {
            executor: 'constant-arrival-rate',
            rate,
            timeUnit: '1s',
            duration,
            preAllocatedVUs: Number(__ENV.PRE_ALLOCATED_VUS || '60'),
            maxVUs: Number(__ENV.MAX_VUS || '120'),
        },
    },
    thresholds: {
        checks: ['rate==1'],
        http_req_failed: ['rate==0'],
        dropped_iterations: ['count==0'],
    },
};

export default function () {
    const response = http.get(
        `${baseUrl}/v1/articles?boardId=${boardId}&page=1&pageSize=${pageSize}`,
        { tags: { target, route: 'article-list' } },
    );

    check(response, {
        'status is 200': (res) => res.status === 200,
        'returns requested page size': (res) => {
            try {
                return res.json('articles').length === pageSize;
            } catch (_) {
                return false;
            }
        },
        'article count is consistent': (res) => {
            try {
                return res.json('articleCount') === pageSize;
            } catch (_) {
                return false;
            }
        },
    });
}
