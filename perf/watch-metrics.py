#!/usr/bin/env python3
"""부하를 거는 동안 앱의 지표를 5초마다 읽어, 그 5초 동안의 값을 한 줄씩 찍는다.

컨슈머가 왜 밀리는지 가려내려고 본다.
지표는 앱이 뜬 뒤부터의 누적값이라, 바로 앞에 읽은 값과의 차이로 그 사이의 평균을 구한다.

실행 (프로젝트 폴더에서, 앱이 떠 있을 때. Ctrl+C로 멈춘다):
  python3 perf/watch-metrics.py
"""
import json
import sys
import time
import urllib.error
import urllib.request

BASE_URL = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080"
INTERVAL_SECONDS = 5

ACQUIRE = "hikaricp.connections.acquire"   # DB 연결 하나를 얻으려고 기다린 시간
PENDING = "hikaricp.connections.pending"   # 지금 연결을 기다리는 스레드 수
ACTIVE = "hikaricp.connections.active"     # 지금 쓰이고 있는 연결 수
LISTENER = "spring.kafka.listener"         # 컨슈머가 배치 하나를 처리한 시간
# 컨슈머가 아직 읽지 못한 이벤트 수(파티션 가운데 가장 큰 값). 늦게 바뀌는 값이라 다 읽은 뒤에도 한동안 옛 숫자가 남는다.
# 정확한 값은 Kafka에 직접 묻는다: docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh
#   --bootstrap-server localhost:9092 --describe --group notification
LAG = "kafka.consumer.fetch.manager.records.lag.max"


def read(name):
    """지표 하나를 {통계 이름: 값}으로 읽는다. 그런 지표가 없으면 None."""
    try:
        with urllib.request.urlopen(f"{BASE_URL}/actuator/metrics/{name}", timeout=3) as response:
            body = json.load(response)
    except urllib.error.HTTPError:
        return None
    return {m["statistic"]: m["value"] for m in body["measurements"]}


def timer(name):
    values = read(name)
    if values is None:
        return None
    return values.get("COUNT", 0.0), values.get("TOTAL_TIME", 0.0)


def gauge(name):
    values = read(name)
    return None if values is None else values.get("VALUE")


def mean_ms(before, after):
    """두 번 읽은 사이의 건수와 평균 시간(ms)."""
    if before is None or after is None:
        return None, None
    count = after[0] - before[0]
    total = after[1] - before[1]
    return count, (total / count * 1000 if count > 0 else 0.0)


def cell(value, pattern):
    """값을 칸에 맞춰 찍는다. 값이 없거나 숫자가 아니면(지표가 NaN을 글자로 줄 때가 있다) 줄표를 찍는다."""
    if not isinstance(value, (int, float)) or value != value:
        return "-".rjust(len(pattern.format(0)))
    return pattern.format(value)


def main():
    print(f"{BASE_URL} 의 지표를 {INTERVAL_SECONDS}초마다 읽는다. Ctrl+C로 멈춘다.")
    print("시각      연결 얻은 수  연결 대기(ms)  줄 길이  쓰는 연결  받은 배치 수    배치 하나(ms)  밀린 이벤트")
    try:
        before_acquire, before_listener = timer(ACQUIRE), timer(LISTENER)
    except urllib.error.URLError as failure:
        sys.exit(f"앱에 닿지 못했다: {failure.reason}")
    while True:
        time.sleep(INTERVAL_SECONDS)
        try:
            after_acquire, after_listener = timer(ACQUIRE), timer(LISTENER)
            pending, active, lag = gauge(PENDING), gauge(ACTIVE), gauge(LAG)
        except urllib.error.URLError as failure:
            print(f"{time.strftime('%H:%M:%S')}  앱에 닿지 못했다: {failure.reason}")
            continue
        acquired, acquire_ms = mean_ms(before_acquire, after_acquire)
        handled, handle_ms = mean_ms(before_listener, after_listener)
        print("  ".join([
            time.strftime("%H:%M:%S"),
            cell(acquired, "{:>11.0f}"),
            cell(acquire_ms, "{:>13.2f}"),
            cell(pending, "{:>7.0f}"),
            cell(active, "{:>9.0f}"),
            cell(handled, "{:>13.0f}"),
            cell(handle_ms, "{:>15.2f}"),
            cell(lag, "{:>11.0f}"),
        ]), flush=True)
        before_acquire, before_listener = after_acquire, after_listener


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        print()
