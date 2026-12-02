package com.hyeon.interlibraryloan.domain.loanrequest.type;

import com.hyeon.interlibraryloan.domain.book.type.InterlibraryIneligibleReason;
import java.util.Objects;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 신청을 막는 이유 (BR-01, BR-02, BR-20 사전 차단). 하나라도 있으면 요청을 만들지 않는다.
 * 이용자 화면에 그대로 보여줄 수 있도록 안내 문구를 함께 둔다.
 */
@Getter
@RequiredArgsConstructor
public enum RequestBlockReason {

	PATRON_WITHDRAWN("탈퇴한 이용자는 신청할 수 없습니다"),
	PATRON_SUSPENDED("대출 정지 기간에는 신청할 수 없습니다"),
	OVERDUE_AT_LENDING_LIBRARY("이 도서관에서 빌린 책이 연체 중이라 이 도서관 자료는 신청할 수 없습니다"),
	RESTRICTED_AT_LENDING_LIBRARY("이 도서관에서 이용이 제한된 기간이라 이 도서관 자료는 신청할 수 없습니다"),
	RESTRICTED_FOR_UNCLAIMED("도착한 책을 여러 번 찾아가지 않아 상호대차 신청이 제한된 기간입니다"),
	ACTIVE_LIMIT_REACHED("동시에 진행할 수 있는 상호대차 건수를 모두 채웠습니다"),
	SAME_BIB_IN_PROGRESS("같은 책을 이미 신청해 진행 중입니다"),
	SAME_LIBRARY("소속 도서관의 자료는 상호대차로 신청할 수 없습니다"),
	BORROWING_LIBRARY_NOT_PARTICIPATING("소속 도서관이 상호대차에 참여하지 않습니다"),
	LENDING_LIBRARY_NOT_PARTICIPATING("자료를 가진 도서관이 상호대차에 참여하지 않습니다"),
	ITEM_NOT_AVAILABLE("대출 가능한 상태가 아닌 자료입니다"),
	ITEM_NOT_LENDABLE("상호대차가 허용되지 않은 자료입니다"),
	ITEM_MATERIAL_TYPE_NOT_ALLOWED("상호대차가 제한된 자료 유형입니다"),
	ITEM_NEW_BOOK_RESTRICTED("신간이라 아직 상호대차할 수 없습니다");

	private final String description;

	/** 자료 쪽 불가 사유를 신청 차단 사유로 옮긴다. 자료 사유가 늘면 컴파일 오류가 나서 빠뜨릴 수 없다. */
	public static RequestBlockReason of(InterlibraryIneligibleReason itemReason) {
		Objects.requireNonNull(itemReason, "itemReason");
		return switch (itemReason) {
			case NOT_AVAILABLE -> ITEM_NOT_AVAILABLE;
			case NOT_LENDABLE -> ITEM_NOT_LENDABLE;
			case MATERIAL_TYPE_NOT_ALLOWED -> ITEM_MATERIAL_TYPE_NOT_ALLOWED;
			case NEW_BOOK_RESTRICTED -> ITEM_NEW_BOOK_RESTRICTED;
		};
	}
}
