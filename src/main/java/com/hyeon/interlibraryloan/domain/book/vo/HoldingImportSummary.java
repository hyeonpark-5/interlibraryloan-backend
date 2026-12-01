package com.hyeon.interlibraryloan.domain.book.vo;

import com.hyeon.interlibraryloan.domain.book.type.HoldingSkipReason;
import java.time.Duration;
import java.util.Map;

/**
 * 소장 자료 받아오기 한 번의 결과.
 *
 * @param calls          바깥을 부른 횟수. 보호 장치가 안에서 다시 부른 것은 세지 않는다
 * @param fetched        받아온 자료 수
 * @param insertedBooks  새로 넣은 서지 수
 * @param insertedItems  새로 넣은 자료 수
 * @param alreadyPresent 이미 들어 있어서 넣지 않은 자료 수. 같은 쪽에서 겹친 것도 여기에 센다
 * @param skipped        규칙에 따라 건너뛴 자료 수. 이유별
 * @param failedTargets  잠깐의 오류가 풀리지 않아 이번에는 넘어간 도서관과 검색어 조합 수. 다음 실행 때 다시 받는다
 * @param fetchTime      바깥에서 받아오는 데 쓴 시간. 재시도와 호출 속도 제한으로 기다린 시간이 들어 있다
 * @param writeTime      DB에 넣는 데 쓴 시간
 * @param stopReason     멈춘 이유
 */
public record HoldingImportSummary(int calls, int fetched, int insertedBooks, int insertedItems, int alreadyPresent,
		Map<HoldingSkipReason, Integer> skipped, int failedTargets, Duration fetchTime, Duration writeTime,
		StopReason stopReason) {

	public HoldingImportSummary {
		skipped = Map.copyOf(skipped);
	}

	public enum StopReason {
		/** 계획한 것을 끝까지 다 받았다 */
		ALL_FETCHED("계획한 것을 끝까지 다 받았습니다"),
		/** 이번 실행의 호출 상한에 닿았다. 다시 실행하면 이어서 받는다 */
		CALL_LIMIT_REACHED("이번 실행의 호출 상한에 닿았습니다. 다시 실행하면 이어서 받습니다"),
		/** 받을 수 있는 것은 다 받았지만 잠깐의 오류로 넘어간 조합이 있다 */
		SOME_TARGETS_FAILED("잠깐의 오류로 넘어간 조합이 있습니다. 다시 실행하면 그 조합을 다시 받습니다"),
		/** 하루 호출 한도를 다 썼다 */
		QUOTA_EXCEEDED("하루 호출 한도를 다 썼습니다. 내일 다시 실행하면 이어서 받습니다"),
		/** 요청이 거절됐다. 서비스 키를 확인해야 한다 */
		REJECTED("요청이 거절됐습니다. 서비스 키를 확인해야 합니다"),
		/** 실패가 이어져 바깥을 부르지 않기로 했다 */
		SOURCE_UNAVAILABLE("실패가 이어져 바깥을 부르지 않기로 했습니다. 잠시 뒤 다시 실행합니다"),
		/** 약속한 모양이 아닌 응답이 왔다 */
		INVALID_RESPONSE("약속한 모양이 아닌 응답이 왔습니다. 바깥의 응답 모양이 바뀌었는지 확인해야 합니다");

		private final String description;

		StopReason(String description) {
			this.description = description;
		}

		public String getDescription() {
			return description;
		}
	}
}
