package com.hyeon.interlibraryloan.library.domain.repository;

import com.hyeon.interlibraryloan.library.domain.entity.PublicHoliday;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PublicHolidayRepository extends JpaRepository<PublicHoliday, LocalDate> {
}
