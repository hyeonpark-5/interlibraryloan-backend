package com.hyeon.interlibraryloan.domain.member.repository;

import com.hyeon.interlibraryloan.domain.member.entity.Staff;
import com.hyeon.interlibraryloan.domain.member.type.UserRole;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffRepository extends JpaRepository<Staff, Long> {

	List<Staff> findByLibraryIdAndRole(Long libraryId, UserRole role);
}
