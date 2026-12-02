package com.hyeon.interlibraryloan.domain.family.exception;

import com.hyeon.interlibraryloan.global.exception.BusinessException;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 가족을 묶거나 풀거나 보려는 것을 규칙에 따라 받지 않았다. 이유마다 API 오류 코드가 정해져 있다.
 */
@Getter
public class FamilyLinkException extends BusinessException {

	@Getter
	@RequiredArgsConstructor
	public enum Rejection {
		/** 그 가족에 사서의 소속 도서관 이용자가 한 명도 없음 */
		NOT_PERMITTED(ErrorCode.FAMILY_NOT_PERMITTED),
		/** 묶으려는 이용자들이 서로 다른 가족에 이미 속해 있음 */
		GROUP_CONFLICT(ErrorCode.FAMILY_GROUP_CONFLICT),
		/** 탈퇴했거나 미수령 제한 중인 이용자를 묶으려 함 */
		MEMBER_NOT_ELIGIBLE(ErrorCode.FAMILY_MEMBER_NOT_ELIGIBLE),
		/** 묶고 나면 한 가족의 최대 인원을 넘음 */
		SIZE_EXCEEDED(ErrorCode.FAMILY_SIZE_EXCEEDED);

		private final ErrorCode errorCode;
	}

	private final Rejection rejection;

	public FamilyLinkException(Rejection rejection, String message) {
		super(rejection.getErrorCode(), message);
		this.rejection = rejection;
	}
}
