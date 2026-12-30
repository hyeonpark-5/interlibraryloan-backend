// 책 상세 기준선 측정.
// 예열 30초 뒤에 동시 사용자 10, 30, 50, 100명을 1분씩 차례로 건다.
// 쉬는 시간 없이 응답이 오는 대로 다음 요청을 보낸다.
//
// 실행 (프로젝트 폴더에서):
//   k6 run -e PATRON_USER_ID=이용자계정번호 perf/book-detail.js

import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const PATRON_USER_ID = __ENV.PATRON_USER_ID;

// 2026-12-02에 로컬 DB에서 뽑은 책 번호. 소장 자료 수로 세 그룹을 나눴다.
const BOOKS = {
  // 소장 자료 18~31권
  many: [313, 314, 667, 678, 716, 1000, 1489, 1509, 1740, 2072, 2587, 2986, 4105, 4168, 5732, 9573, 10431, 12491, 12553, 12586],
  // 소장 자료 2~4권
  some: [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 55, 58, 66, 68, 74, 75, 76, 82],
  // 소장 자료 1권
  one: [52, 54, 56, 57, 60, 63, 64, 87, 92, 93, 100, 106, 112, 126, 131, 134, 136, 148, 154, 155],
};
const GROUPS = Object.keys(BOOKS);
const STEPS = ['vus_010', 'vus_030', 'vus_050', 'vus_100'];

function step(vus, startTime) {
  return { executor: 'constant-vus', vus, duration: '60s', startTime, gracefulStop: '5s' };
}

export const options = {
  scenarios: {
    warmup: { executor: 'constant-vus', vus: 5, duration: '30s', gracefulStop: '5s' },
    vus_010: step(10, '35s'),
    vus_030: step(30, '100s'),
    vus_050: step(50, '165s'),
    vus_100: step(100, '230s'),
  },
  summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'],
  // 항상 통과하는 조건이다. 단계별, 그룹별 숫자를 요약에 따로 나오게 하려고 둔다.
  thresholds: Object.fromEntries([
    ...STEPS.flatMap((name) => [
      [`http_req_duration{scenario:${name}}`, ['max>=0']],
      [`http_reqs{scenario:${name}}`, ['count>=0']],
      [`http_req_failed{scenario:${name}}`, ['rate>=0']],
    ]),
    // 그룹별 숫자는 기다림이 가장 적은 10명 단계에서 본다.
    ...GROUPS.map((group) => [`http_req_duration{scenario:vus_010,group:${group}}`, ['max>=0']]),
  ]),
};

export function setup() {
  if (!PATRON_USER_ID) {
    throw new Error('PATRON_USER_ID가 없습니다. -e PATRON_USER_ID=번호 를 붙여 주세요.');
  }
  const headers = { 'X-User-Id': PATRON_USER_ID };
  const me = http.get(`${BASE_URL}/api/me`, { headers });
  if (me.status !== 200) {
    throw new Error(`서버 확인 실패: /api/me 가 ${me.status} 를 돌려줬습니다.`);
  }
  // 책 번호가 지금 DB에 있는지 그룹마다 하나씩 확인한다.
  for (const group of GROUPS) {
    const id = BOOKS[group][0];
    const res = http.get(`${BASE_URL}/api/patron/books/${id}`, { headers });
    if (res.status !== 200) {
      throw new Error(`책 ${id} 확인 실패: ${res.status}. DB를 다시 만들었다면 책 번호를 새로 뽑아야 합니다.`);
    }
  }
}

export default function () {
  const group = GROUPS[Math.floor(Math.random() * GROUPS.length)];
  const ids = BOOKS[group];
  const id = ids[Math.floor(Math.random() * ids.length)];
  const res = http.get(`${BASE_URL}/api/patron/books/${id}`, {
    headers: { 'X-User-Id': PATRON_USER_ID },
    tags: { name: 'book-detail', group },
  });
  check(res, { '200 응답': (r) => r.status === 200 });
}
