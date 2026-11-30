package com.hyeon.interlibraryloan.domain.loanrequest.type;

/**
 * 사서의 요청 목록에서 보려는 쪽. 같은 사서도 요청마다 서는 쪽이 다르다.
 */
public enum StaffRequestSide {

	/** 우리 도서관이 책을 내주는 요청. 발송할 것, 돌아온 책을 받을 것 */
	LENDING,
	/** 우리 도서관 이용자가 신청한 요청. 도착을 확인할 것, 대출할 것 */
	BORROWING,
	/** 요청관도 제공관도 아니지만 우리 도서관이 반납받아 가지고 있는 책. 제공관으로 돌려보낼 것 */
	RETURNED_HERE
}
