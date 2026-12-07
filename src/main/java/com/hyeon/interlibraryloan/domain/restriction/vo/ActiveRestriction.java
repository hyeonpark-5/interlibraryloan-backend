package com.hyeon.interlibraryloan.domain.restriction.vo;

import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
import java.time.LocalDate;
import java.util.Objects;

/**
 * 지금 걸려 있는 이용 제한 하나. 다른 기능이 이용자에게 보여주려고 읽는다.
 *
 * @param libraryName 제한이 걸린 도서관. 모든 도서관에 걸린 제한이면 null
 * @param endsOn      제한 마지막 날. 이날까지 막힌다
 */
public record ActiveRestriction(RestrictionReason reason, String libraryName, LocalDate endsOn) {

	public ActiveRestriction {
		Objects.requireNonNull(reason, "reason");
		Objects.requireNonNull(endsOn, "endsOn");
	}
}
