// 책 검색을 동시 사용자 1명으로 30초 동안 잰다.
// 줄 서서 기다리는 시간 없이 요청 하나가 걸리는 시간을 보려는 것이다.
//
// 실행 (프로젝트 폴더에서):
//   k6 run -e PATRON_USER_ID=이용자계정번호 perf/book-search-single.js

import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const PATRON_USER_ID = __ENV.PATRON_USER_ID;

// book-search.js와 같은 검색어.
const KEYWORDS = [
  '사랑', '여행', '역사', '과학', '이야기',
  '고양이', '경제', '수학', '바다', '편지',
  '김영', '박지',
  '없는검색어가나다', '쿼카젤리',
];

export const options = {
  vus: 1,
  duration: '30s',
  summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  if (!PATRON_USER_ID) {
    throw new Error('PATRON_USER_ID가 없습니다. -e PATRON_USER_ID=번호 를 붙여 주세요.');
  }
  // 예열. 첫 요청들의 느린 시간이 결과에 섞이지 않게 한다.
  for (let i = 0; i < 50; i++) {
    http.get(`${BASE_URL}/api/patron/books?keyword=${encodeURIComponent(KEYWORDS[i % KEYWORDS.length])}`,
      { headers: { 'X-User-Id': PATRON_USER_ID } });
  }
}

export default function () {
  const keyword = KEYWORDS[Math.floor(Math.random() * KEYWORDS.length)];
  const res = http.get(
    `${BASE_URL}/api/patron/books?keyword=${encodeURIComponent(keyword)}&page=0&size=20`,
    { headers: { 'X-User-Id': PATRON_USER_ID } },
  );
  check(res, { '200 응답': (r) => r.status === 200 });
}
