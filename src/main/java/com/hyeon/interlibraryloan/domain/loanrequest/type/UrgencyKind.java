package com.hyeon.interlibraryloan.domain.loanrequest.type;

/**
 * 이용자가 지금 챙겨야 하는 일의 종류. 앞에 있을수록 급하다.
 */
public enum UrgencyKind {

	/** 반납예정일이 지났다. 반납이 늦을수록 제한 기간이 길어진다 */
	OVERDUE,

	/** 도착해서 찾아가기를 기다린다. 수령 기한을 넘기면 미수령으로 처리된다 */
	PICKUP_DUE,

	/** 제공 도서관이 보낼 수 없다고 확인했다. 기한은 없지만 취소하기 전까지 신청 한도를 차지한다 */
	CANCEL_REQUIRED,

	/** 대출 중이고 아직 반납예정일이 지나지 않았다 */
	RETURN_DUE
}
