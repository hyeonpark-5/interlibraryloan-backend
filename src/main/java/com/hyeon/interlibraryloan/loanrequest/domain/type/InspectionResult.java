package com.hyeon.interlibraryloan.loanrequest.domain.type;

import com.hyeon.interlibraryloan.book.domain.type.ItemEvent;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 돌아온 책을 제공관이 검수한 결과. 결과에 따라 자료가 서가로 돌아가거나 훼손으로 남는다.
 */
@Getter
@RequiredArgsConstructor
public enum InspectionResult {

	/** 이상 없음. 서가로 돌아간다 */
	NORMAL(ItemEvent.RETURN_NORMAL),
	/** 발송할 때 기록한 것보다 더 훼손됨 */
	DAMAGED(ItemEvent.RETURN_DAMAGED);

	/** 검수 뒤 자료에 일어나는 일 */
	private final ItemEvent itemEvent;
}
