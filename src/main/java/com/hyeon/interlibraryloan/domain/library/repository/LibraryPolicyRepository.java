package com.hyeon.interlibraryloan.domain.library.repository;

import com.hyeon.interlibraryloan.domain.library.entity.LibraryPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LibraryPolicyRepository extends JpaRepository<LibraryPolicy, Long> {
}
