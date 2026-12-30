// 신청 기준선 측정. 반복 한 번에 신청 한 번과 취소 한 번을 한다.
// 취소하면 자료와 진행 중 한도가 제자리로 돌아와서 원하는 시간만큼 돌릴 수 있다.
// 가상 사용자마다 이용자 한 명과 자기 몫의 자료 목록을 쓴다. 같은 자료를 두고 경합하지 않는다.
//
// 준비: perf/request-data.json 이 있어야 한다. 로컬 DB에서 뽑은 번호 목록이다.
//   { "patrons": [{ "userId", "libraryId" }], "items": [{ "id", "libraryId" }] }
//   이용자는 진행 중인 신청이 없는 100명, 자료는 지금 신청할 수 있는 것 1000권 이상.
// 실행 (프로젝트 폴더에서):
//   k6 run perf/loan-request.js

import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { SharedArray } from 'k6/data';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const MAX_VUS = 100;
const STEPS = ['vus_010', 'vus_030', 'vus_050', 'vus_100'];

const data = new SharedArray('request-data', () => [JSON.parse(open('./request-data.json'))])[0];
const patrons = data.patrons || [];
const items = data.items || [];

/** 신청이 사전 차단(422)에 걸린 횟수. 0이어야 정상이다 */
const blocked = new Counter('blocked_requests');
/** 신청은 됐는데 취소가 안 된 횟수. 0이어야 정상이다 */
const cancelFailed = new Counter('cancel_failed');

function step(vus, startTime) {
  return { executor: 'constant-vus', vus, duration: '60s', startTime, gracefulStop: '10s' };
}

export const options = {
  scenarios: {
    warmup: { executor: 'constant-vus', vus: 5, duration: '30s', gracefulStop: '10s' },
    vus_010: step(10, '40s'),
    vus_030: step(30, '110s'),
    vus_050: step(50, '180s'),
    vus_100: step(100, '250s'),
  },
  summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'],
  // 항상 통과하는 조건이다. 단계별 숫자를 요약에 따로 나오게 하려고 둔다.
  thresholds: Object.fromEntries(
    STEPS.flatMap((name) => [
      [`http_req_duration{scenario:${name},name:request}`, ['max>=0']],
      [`http_req_duration{scenario:${name},name:cancel}`, ['max>=0']],
      [`http_reqs{scenario:${name},name:request}`, ['count>=0']],
      [`http_req_failed{scenario:${name}}`, ['rate>=0']],
    ]),
  ),
};

// 가상 사용자마다 따로 가지는 값이다.
let myPatron = null;
let myItems = null;
let cursor = 0;

function prepare() {
  const index = (exec.vu.idInTest - 1) % MAX_VUS;
  myPatron = patrons[index];
  // 자료를 100명에게 번갈아 나눠 주고, 소속 도서관의 자료는 뺀다.
  myItems = items.filter((item, i) => i % MAX_VUS === index && item.libraryId !== myPatron.libraryId);
}

export function setup() {
  if (patrons.length < MAX_VUS) {
    throw new Error(`이용자가 ${patrons.length}명뿐입니다. ${MAX_VUS}명이 필요합니다.`);
  }
  if (items.length < MAX_VUS * 10) {
    throw new Error(`자료가 ${items.length}권뿐입니다. ${MAX_VUS * 10}권 이상이 필요합니다.`);
  }
  const me = http.get(`${BASE_URL}/api/me`, { headers: { 'X-User-Id': String(patrons[0].userId) } });
  if (me.status !== 200) {
    throw new Error(`서버 확인 실패: /api/me 가 ${me.status} 를 돌려줬습니다.`);
  }
}

export default function () {
  if (myPatron === null) {
    prepare();
  }
  const headers = { 'X-User-Id': String(myPatron.userId), 'Content-Type': 'application/json' };
  const item = myItems[cursor % myItems.length];
  cursor++;

  const requested = http.post(`${BASE_URL}/api/patron/loan-requests`, JSON.stringify({ itemId: item.id }),
    { headers, tags: { name: 'request' } });
  check(requested, { '신청 201': (r) => r.status === 201 });
  if (requested.status !== 201) {
    if (requested.status === 422) {
      blocked.add(1);
    }
    return;
  }

  const loanRequestId = requested.json('loanRequestId');
  const cancelled = http.post(`${BASE_URL}/api/patron/loan-requests/${loanRequestId}/cancel`, null,
    { headers, tags: { name: 'cancel' } });
  check(cancelled, { '취소 204': (r) => r.status === 204 });
  if (cancelled.status !== 204) {
    cancelFailed.add(1);
  }
}
