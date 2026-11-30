package com.hyeon.interlibraryloan.domain.library.repository;

import com.hyeon.interlibraryloan.domain.library.entity.LibraryRegularClosure;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LibraryRegularClosureRepository extends JpaRepository<LibraryRegularClosure, Long> {

	/** 한 도서관의 정기 휴관 규칙 모두 */
	List<LibraryRegularClosure> findByLibraryId(Long libraryId);
}
