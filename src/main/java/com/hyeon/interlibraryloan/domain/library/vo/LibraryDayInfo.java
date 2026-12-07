package com.hyeon.interlibraryloan.domain.library.vo;

import com.hyeon.interlibraryloan.domain.library.type.ClosureReason;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * 한 도서관의 그날 사정. 여는지, 쉰다면 왜인지, 다음에 쉬는 날이 언제인지다.
 *
 * @param closureReason   그날 쉬는 이유. 여는 날이면 null
 * @param holidayName     그날이 공휴일이면 그 이름. 아니면 null
 * @param nextClosedDate  그날 뒤 처음 쉬는 날. 한 해 안에 없으면 null
 * @param regularClosures 정기 휴관 규칙. 몇째 주, 요일 순서다
 */
public record LibraryDayInfo(LocalDate date, boolean open, ClosureReason closureReason, String holidayName,
		LocalDate nextClosedDate, List<RegularClosureRule> regularClosures) {

	public LibraryDayInfo {
		Objects.requireNonNull(date, "date");
		regularClosures = List.copyOf(Objects.requireNonNull(regularClosures, "regularClosures"));
		if (open != (closureReason == null)) {
			throw new IllegalArgumentException("여는 날에는 쉬는 이유가 없고, 쉬는 날에는 있어야 합니다");
		}
	}
}
