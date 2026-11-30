package com.hyeon.interlibraryloan.domain.book.repository;

import com.hyeon.interlibraryloan.domain.book.entity.MaterialType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MaterialTypeRepository extends JpaRepository<MaterialType, String> {
}
