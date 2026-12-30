// 상호대차 한 건의 처음부터 끝까지를 재는 측정.
// 반복 한 번: 신청 → 발송 → 도착 → 대출 → 반납 → 회송 → 완료.
// 완료하면 자료가 서가로 돌아와서 원하는 시간만큼 돌릴 수 있다.
// 가상 사용자마다 이용자 한 명과 자기 몫의 자료 목록을 쓴다. 같은 자료를 두고 경합하지 않는다.
// 사서의 일은 그 도서관 사서 계정으로 부른다. 신청자 소속 도서관이 요청관, 자료의 도서관이 제공관이다.
//
// 도착 확인이 알림으로 이어진다. 알림 생성을 요청 처리에서 분리하기 전과 뒤를 이 스크립트로 비교한다.
//
// 준비: perf/flow-data.json 이 있어야 한다. 로컬 DB에서 뽑은 번호 목록이다.
//   { "patrons": [{ "userId", "patronId", "libraryId" }], "items": [{ "id", "libraryId" }], "staff": { "도서관 id": 사서 계정 번호 } }
//   이용자는 진행 중인 신청과 이용 제한이 없는 100명, 자료는 지금 신청할 수 있는 것 1000권 이상.
// 실행 (프로젝트 폴더에서):
//   k6 run -e BASE_URL=http://localhost:8080 perf/loan-flow.js
// 끝난 뒤에는 도착 확인 건수와 도착 알림 건수가 같은지, 빠지거나 중복된 알림이 없는지 DB에서 확인한다.

import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { SharedArray } from 'k6/data';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const MAX_VUS = 100;
const STEPS = ['vus_010', 'vus_030', 'vus_050', 'vus_100'];
const ACTIONS = ['request', 'ship', 'arrive', 'check_out', 'check_in', 'return_ship', 'complete'];

const data = new SharedArray('flow-data', () => [JSON.parse(open('./flow-data.json'))])[0];
const patrons = data.patrons || [];
const items = data.items || [];
const staff = data.staff || {};

/** 신청이 사전 차단(422)에 걸린 횟수. 0이어야 정상이다 */
const blocked = new Counter('blocked_requests');
/** 반복 한 번이 중간에 끊긴 횟수. 0이어야 정상이다. 끊기면 그 자료와 이용자가 진행 중인 채로 남는다 */
const broken = new Counter('broken_flows');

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
  // 항상 통과하는 조건이다. 단계별, 행동별 숫자를 요약에 따로 나오게 하려고 둔다.
  thresholds: Object.fromEntries(
    STEPS.flatMap((name) => [
      ...ACTIONS.map((action) => [`http_req_duration{scenario:${name},name:${action}}`, ['max>=0']]),
      [`http_reqs{scenario:${name},name:arrive}`, ['count>=0']],
      [`http_req_failed{scenario:${name}}`, ['rate>=0']],
      [`iteration_duration{scenario:${name}}`, ['max>=0']],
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

function headersOf(userId) {
  return { 'X-User-Id': String(userId), 'Content-Type': 'application/json' };
}

/** 사서의 행동 하나. 204가 아니면 false를 돌려준다 */
function act(loanRequestId, action, path, staffUserId, body) {
  const res = http.post(`${BASE_URL}/api/staff/loan-requests/${loanRequestId}/${path}`,
    body ? JSON.stringify(body) : null, { headers: headersOf(staffUserId), tags: { name: action } });
  return check(res, { [`${action} 204`]: (r) => r.status === 204 });
}

export default function () {
  if (myPatron === null) {
    prepare();
  }
  const item = myItems[cursor % myItems.length];
  cursor++;
  const borrowingStaff = staff[String(myPatron.libraryId)];
  const lendingStaff = staff[String(item.libraryId)];

  const requested = http.post(`${BASE_URL}/api/patron/loan-requests`, JSON.stringify({ itemId: item.id }),
    { headers: headersOf(myPatron.userId), tags: { name: 'request' } });
  check(requested, { 'request 201': (r) => r.status === 201 });
  if (requested.status !== 201) {
    if (requested.status === 422) {
      blocked.add(1);
    }
    return;
  }
  const id = requested.json('loanRequestId');

  const done = act(id, 'ship', 'ship', lendingStaff)
    && act(id, 'arrive', 'arrive', borrowingStaff)
    && act(id, 'check_out', 'check-out', borrowingStaff, { receiverPatronId: myPatron.patronId })
    && act(id, 'check_in', 'check-in', borrowingStaff, { accessoryConfirmed: true })
    && act(id, 'return_ship', 'return-ship', borrowingStaff)
    && act(id, 'complete', 'complete', lendingStaff, { inspection: 'NORMAL' });
  if (!done) {
    broken.add(1);
  }
}
