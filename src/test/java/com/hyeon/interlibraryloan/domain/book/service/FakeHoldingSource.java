package com.hyeon.interlibraryloan.domain.book.service;

import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException;
import com.hyeon.interlibraryloan.domain.book.exception.HoldingSourceException.Reason;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingPage;
import com.hyeon.interlibraryloan.infrastructure.holdingapi.dto.HoldingRecord;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 테스트용 가짜 바깥 시스템. 넣어 둔 자료를 쪽으로 나눠 돌려주고, 불린 순서를 적어 둔다.
 * 정해 둔 호출 차례나 정해 둔 도서관에서 실패하게 할 수 있다.
 */
class FakeHoldingSource implements HoldingSource {

	private final Map<String, List<HoldingRecord>> holdings = new HashMap<>();
	private final Map<Integer, Reason> failuresByCallNumber = new HashMap<>();
	private final Map<String, Reason> failuresByLibrary = new HashMap<>();
	private final List<String> calls = new ArrayList<>();

	/** 그 도서관에서 그 검색어로 찾으면 나오는 자료를 정한다 */
	void put(String libraryCode, String keyword, HoldingRecord... records) {
		holdings.put(libraryCode + "|" + keyword, List.of(records));
	}

	/** 몇 번째 호출에서 실패하게 한다. 1부터 센다 */
	void failAtCall(int callNumber, Reason reason) {
		failuresByCallNumber.put(callNumber, reason);
	}

	/** 그 도서관을 부를 때마다 실패하게 한다 */
	void failFor(String libraryCode, Reason reason) {
		failuresByLibrary.put(libraryCode, reason);
	}

	void stopFailing() {
		failuresByCallNumber.clear();
		failuresByLibrary.clear();
	}

	/** 불린 순서대로. 모양은 "도서관|검색어|쪽" */
	List<String> calls() {
		return List.copyOf(calls);
	}

	void forgetCalls() {
		calls.clear();
	}

	void reset() {
		holdings.clear();
		calls.clear();
		stopFailing();
	}

	@Override
	public HoldingPage fetch(String libraryCode, String keyword, int page, int size) {
		calls.add(libraryCode + "|" + keyword + "|" + page);
		Reason failure = failuresByCallNumber.getOrDefault(calls.size(), failuresByLibrary.get(libraryCode));
		if (failure != null) {
			throw new HoldingSourceException(failure, "가짜 실패: " + failure);
		}
		List<HoldingRecord> all = holdings.getOrDefault(libraryCode + "|" + keyword, List.of());
		int from = Math.min((page - 1) * size, all.size());
		int to = Math.min(from + size, all.size());
		return new HoldingPage(all.subList(from, to), all.size());
	}
}
