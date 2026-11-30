package com.hyeon.interlibraryloan.domain.member.repository;

import com.hyeon.interlibraryloan.domain.member.entity.AppUser;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

	Optional<AppUser> findByLoginId(String loginId);
}
