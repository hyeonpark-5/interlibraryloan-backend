// 신청 목록 조회 기준선 측정. 이용자 목록과 사서 목록을 섞어 부른다.
// 신청 측정(loan-request.js)이 쌓아 둔 취소된 신청을 데이터로 쓴다.
//
// 준비:
//   perf/request-data.json 이 있어야 한다 (신청 측정 때 만든 것).
//   perf/staff-data.json 이 있어야 한다. 도서관마다 사서 계정 번호 하나씩을 담은 배열이다.
// 실행 (프로젝트 폴더에서):
//   k6 run perf/loan-request-list.js

import http from 'k6/http';
import { check } from 'k6';
import { SharedArray } from 'k6/data';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const STEPS = ['vus_010', 'vus_030', 'vus_050', 'vus_100'];

const patronUserIds = new SharedArray('patrons',
  () => JSON.parse(open('./request-data.json')).patrons.map((patron) => patron.userId));
const staffUserIds = new SharedArray('staff', () => JSON.parse(open('./staff-data.json')));

// 부르는 목록의 종류. 요청마다 하나를 무작위로 고른다.
const CALLS = [
  // 이용자: 내 신청 전체. 측정용 이용자는 한 사람이 수천 건을 가지고 있다
  { name: 'patron_all', staff: false, path: '/api/patron/loan-requests?scope=ALL&page=0&size=20' },
  // 이용자: 진행 중인 것만. 결과가 없다
  { name: 'patron_active', staff: false, path: '/api/patron/loan-requests?scope=ACTIVE&page=0&size=20' },
  // 사서: 우리 도서관이 내주는 요청 전체
  { name: 'staff_lending', staff: true, path: '/api/staff/loan-requests?side=LENDING&page=0&size=20' },
  // 사서: 우리 도서관이 내주는 요청 가운데 발송할 것. 결과가 거의 없다
  { name: 'staff_lending_requested', staff: true, path: '/api/staff/loan-requests?side=LENDING&status=REQUESTED&page=0&size=20' },
  // 사서: 우리 도서관 이용자가 신청한 요청 전체
  { name: 'staff_borrowing', staff: true, path: '/api/staff/loan-requests?side=BORROWING&page=0&size=20' },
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
  // 항상 통과하는 조건이다. 단계별, 종류별 숫자를 요약에 따로 나오게 하려고 둔다.
  thresholds: Object.fromEntries([
    ...STEPS.flatMap((name) => [
      [`http_req_duration{scenario:${name}}`, ['max>=0']],
      [`http_reqs{scenario:${name}}`, ['count>=0']],
      [`http_req_failed{scenario:${name}}`, ['rate>=0']],
    ]),
    // 종류별 숫자는 기다림이 가장 적은 10명 단계에서 본다.
    ...CALLS.map((call) => [`http_req_duration{scenario:vus_010,name:${call.name}}`, ['max>=0']]),
  ]),
};

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

export function setup() {
  if (patronUserIds.length === 0 || staffUserIds.length === 0) {
    throw new Error(`이용자 ${patronUserIds.length}명, 사서 ${staffUserIds.length}명. 둘 다 있어야 합니다.`);
  }
  // 종류마다 한 번씩 불러서 주소와 계정이 맞는지 확인한다.
  for (const call of CALLS) {
    const userId = call.staff ? staffUserIds[0] : patronUserIds[0];
    const res = http.get(`${BASE_URL}${call.path}`, { headers: { 'X-User-Id': String(userId) } });
    if (res.status !== 200) {
      throw new Error(`${call.name} 확인 실패: ${res.status} ${res.body}`);
    }
  }
}

export default function () {
  const call = pick(CALLS);
  const userId = pick(call.staff ? staffUserIds : patronUserIds);
  const res = http.get(`${BASE_URL}${call.path}`, {
    headers: { 'X-User-Id': String(userId) },
    tags: { name: call.name },
  });
  check(res, { '200 응답': (r) => r.status === 200 });
}
