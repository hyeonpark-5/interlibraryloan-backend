package com.hyeon.interlibraryloan.domain.family.repository;

import com.hyeon.interlibraryloan.domain.family.entity.FamilyMember;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import java.util.List;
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

	/** 그 그룹의 구성원을 이용자, 소속 도서관과 함께 읽는다. 연결된 순서다 */
	@Query("""
			select m from FamilyMember m
			join fetch m.patron p
			join fetch p.library
			where m.familyGroup.id = :familyGroupId
			order by m.joinedAt, m.patronId
			""")
	List<FamilyMember> findWithPatronByFamilyGroupId(Long familyGroupId);

	/** 그 이용자와 같은 그룹에 있는 다른 이용자들을 소속 도서관과 함께 읽는다. 연결된 순서다 */
	@Query("""
			select p from FamilyMember m
			join m.patron p
			join fetch p.library
			where m.familyGroup = (select mine.familyGroup from FamilyMember mine where mine.patronId = :patronId)
			  and m.patronId <> :patronId
			order by m.joinedAt, m.patronId
			""")
	List<Patron> findOtherPatronsInGroupOf(Long patronId);

	/** 그 그룹 구성원의 이용자 id */
	@Query("select m.patronId from FamilyMember m where m.familyGroup.id = :familyGroupId")
	List<Long> findPatronIdsByFamilyGroupId(Long familyGroupId);
}
