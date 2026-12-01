package com.hyeon.interlibraryloan.domain.book.repository;

import com.hyeon.interlibraryloan.domain.book.entity.HoldingImportProgress;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HoldingImportProgressRepository extends JpaRepository<HoldingImportProgress, Long> {

	Optional<HoldingImportProgress> findByLibraryIdAndKeyword(Long libraryId, String keyword);
}
