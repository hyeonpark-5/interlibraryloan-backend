package com.hyeon.interlibraryloan.library.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 법정공휴일. 모든 도서관이 쉬는 날이며 날짜가 곧 식별자다.
 * 등록한 뒤에는 고치지 않는다. 잘못 넣었으면 지우고 다시 넣는다.
 */
@Getter
@Entity
@Table(name = "public_holiday")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PublicHoliday {

	@Id
	@Column(name = "holiday_date")
	private LocalDate holidayDate;

	@Column(name = "name", nullable = false, length = 50)
	private String name;

	@CreatedDate
	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	private PublicHoliday(LocalDate holidayDate, String name) {
		this.holidayDate = Objects.requireNonNull(holidayDate, "holidayDate");
		Objects.requireNonNull(name, "name");
		if (name.isBlank()) {
			throw new IllegalArgumentException("공휴일 이름이 비어 있습니다");
		}
		this.name = name.strip();
	}

	public static PublicHoliday of(LocalDate holidayDate, String name) {
		return new PublicHoliday(holidayDate, name);
	}
}
