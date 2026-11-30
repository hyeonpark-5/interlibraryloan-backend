package com.hyeon.interlibraryloan.domain.library.repository;

import com.hyeon.interlibraryloan.domain.library.entity.PublicHoliday;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublicHolidayRepository extends JpaRepository<PublicHoliday, LocalDate> {

	/** 이 기간(양 끝 포함)의 공휴일 */
	List<PublicHoliday> findByHolidayDateBetween(LocalDate from, LocalDate to);
}
