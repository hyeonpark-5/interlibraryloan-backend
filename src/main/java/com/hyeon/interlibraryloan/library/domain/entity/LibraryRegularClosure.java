package com.hyeon.interlibraryloan.library.domain.entity;

import com.hyeon.interlibraryloan.common.entity.BaseTimeEntity;
import com.hyeon.interlibraryloan.library.domain.vo.RegularClosureRule;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 도서관 정기 휴관일 한 줄. "매월 첫째 수요일"처럼 몇째 주 무슨 요일인지를 담는다.
 * 한 달에 두 번 쉬는 도서관은 두 줄을 가진다.
 * <p>
 * 첫째 수요일은 그 달에 처음 오는 수요일이다. 그 달의 첫 주에 든 수요일이 아니다.
 */
@Getter
@Entity
@Table(name = "library_regular_closure")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LibraryRegularClosure extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "library_regular_closure_seq")
	@SequenceGenerator(name = "library_regular_closure_seq", sequenceName = "library_regular_closure_seq",
			allocationSize = 50)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "library_id", nullable = false)
	private Library library;

	/** 그 달에 몇 번째로 오는 요일인가. 1부터 5까지 */
	@Column(name = "week_of_month", nullable = false)
	private int weekOfMonth;

	@Enumerated(EnumType.STRING)
	@Column(name = "day_of_week", nullable = false, length = 10)
	private DayOfWeek dayOfWeek;

	private LibraryRegularClosure(Library library, int weekOfMonth, DayOfWeek dayOfWeek) {
		this.library = Objects.requireNonNull(library, "library");
		this.dayOfWeek = Objects.requireNonNull(dayOfWeek, "dayOfWeek");
		// 범위 검사는 규칙 값 객체가 한다
		this.weekOfMonth = new RegularClosureRule(weekOfMonth, dayOfWeek).weekOfMonth();
	}

	public static LibraryRegularClosure of(Library library, int weekOfMonth, DayOfWeek dayOfWeek) {
		return new LibraryRegularClosure(library, weekOfMonth, dayOfWeek);
	}

	/** 계산에 쓰는 규칙 값 */
	public RegularClosureRule toRule() {
		return new RegularClosureRule(weekOfMonth, dayOfWeek);
	}
}
