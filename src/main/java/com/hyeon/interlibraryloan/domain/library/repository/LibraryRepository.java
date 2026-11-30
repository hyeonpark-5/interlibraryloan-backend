package com.hyeon.interlibraryloan.domain.library.repository;

import com.hyeon.interlibraryloan.domain.library.entity.Library;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LibraryRepository extends JpaRepository<Library, Long> {

	Optional<Library> findByCode(String code);
}
