package com.hyeon.interlibraryloan.domain.family.repository;

import com.hyeon.interlibraryloan.domain.family.entity.FamilyMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FamilyMemberRepository extends JpaRepository<FamilyMember, Long> {

	/**
	 * 두 이용자가 같은 가족 그룹에 속하는가. 한쪽이라도 가족 그룹이 없으면 아니다.
	 * 같은 이용자를 두 번 넣으면 그 사람이 가족 그룹에 속해 있는지와 같다.
	 */
	@Query("""
			select count(m) > 0 from FamilyMember m, FamilyMember o
			where m.patronId = :patronId
			  and o.patronId = :otherPatronId
			  and m.familyGroup = o.familyGroup
			""")
	boolean existsInSameGroup(Long patronId, Long otherPatronId);
}
