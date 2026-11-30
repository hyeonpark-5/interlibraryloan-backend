package com.hyeon.interlibraryloan.library.domain.repository;

import com.hyeon.interlibraryloan.library.domain.entity.PublicHoliday;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublicHolidayRepository extends JpaRepository<PublicHoliday, LocalDate> {

	/** 이 기간(양 끝 포함)의 공휴일 */
	List<PublicHoliday> findByHolidayDateBetween(LocalDate from, LocalDate to);
}
