// 책 검색 기준선 측정.
// 예열 30초 뒤에 동시 사용자 10, 30, 50, 100명을 1분씩 차례로 건다.
// 쉬는 시간 없이 응답이 오는 대로 다음 요청을 보내서, 서버가 낼 수 있는 최대 처리량을 본다.
//
// 실행 (프로젝트 폴더에서):
//   k6 run -e PATRON_USER_ID=이용자계정번호 perf/book-search.js

import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const PATRON_USER_ID = __ENV.PATRON_USER_ID;

// 결과가 많은 말, 적은 말, 없는 말을 섞는다.
const KEYWORDS = [
  '사랑', '여행', '역사', '과학', '이야기',
  '고양이', '경제', '수학', '바다', '편지',
  '김영', '박지',
  '없는검색어가나다', '쿼카젤리',
];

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
  // 항상 통과하는 조건이다. 단계별 숫자를 요약에 따로 나오게 하려고 둔다.
  thresholds: Object.fromEntries(
    ['vus_010', 'vus_030', 'vus_050', 'vus_100'].flatMap((name) => [
      [`http_req_duration{scenario:${name}}`, ['max>=0']],
      [`http_reqs{scenario:${name}}`, ['count>=0']],
      [`http_req_failed{scenario:${name}}`, ['rate>=0']],
    ]),
  ),
};

export function setup() {
  if (!PATRON_USER_ID) {
    throw new Error('PATRON_USER_ID가 없습니다. -e PATRON_USER_ID=번호 를 붙여 주세요.');
  }
  const res = http.get(`${BASE_URL}/api/me`, { headers: { 'X-User-Id': PATRON_USER_ID } });
  if (res.status !== 200) {
    throw new Error(`서버 확인 실패: /api/me 가 ${res.status} 를 돌려줬습니다.`);
  }
}

export default function () {
  const keyword = KEYWORDS[Math.floor(Math.random() * KEYWORDS.length)];
  const res = http.get(
    `${BASE_URL}/api/patron/books?keyword=${encodeURIComponent(keyword)}&page=0&size=20`,
    { headers: { 'X-User-Id': PATRON_USER_ID }, tags: { name: 'book-search' } },
  );
  check(res, { '200 응답': (r) => r.status === 200 });
}
