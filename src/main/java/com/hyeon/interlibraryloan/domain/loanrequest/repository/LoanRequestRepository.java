package com.hyeon.interlibraryloan.domain.loanrequest.repository;

import com.hyeon.interlibraryloan.domain.loanrequest.entity.LoanRequest;
import com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface LoanRequestRepository extends JpaRepository<LoanRequest, Long> {

	Optional<LoanRequest> findByRequestNo(String requestNo);

	/**
	 * 요청 행을 잠그고 읽는다. 한 요청에 대한 행동을 한 줄로 세워,
	 * 이용자의 취소와 사서의 발송이 동시에 들어와도 뒤에 온 쪽이 바뀐 상태를 보고 거부되게 한다.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select r from LoanRequest r where r.id = :id")
	Optional<LoanRequest> findByIdForUpdate(Long id);

	/**
	 * 조회용. 요청을 서지, 제공관, 요청관과 함께 한 쿼리로 읽는다.
	 * 따로 읽으면 응답을 만들 때 연관마다 쿼리가 한 번씩 더 나간다.
	 */
	@Query("""
			select r from LoanRequest r
			join fetch r.bibRecord
			join fetch r.lendingLibrary
			join fetch r.borrowingLibrary
			where r.id = :id
			""")
	Optional<LoanRequest> findWithBookAndLibrariesById(Long id);

	/** 조회용. 사서 상세에 필요한 이용자, 서지, 자료, 제공관, 요청관을 한 쿼리로 함께 읽는다 */
	@Query("""
			select r from LoanRequest r
			join fetch r.patron
			join fetch r.bibRecord
			join fetch r.item
			join fetch r.lendingLibrary
			join fetch r.borrowingLibrary
			where r.id = :id
			""")
	Optional<LoanRequest> findWithPartiesById(Long id);

	/**
	 * 이용자의 요청 목록 한 쪽. 서지, 제공관, 요청관을 함께 읽는다.
	 * 모두 요청 하나에 하나씩 붙는 연관이라 함께 읽어도 행이 늘지 않아서 쪽 나누기와 같이 쓸 수 있다.
	 */
	@Query(value = """
			select r from LoanRequest r
			join fetch r.bibRecord
			join fetch r.lendingLibrary
			join fetch r.borrowingLibrary
			where r.patron.id = :patronId and r.status in :statuses
			""",
			countQuery = "select count(r) from LoanRequest r where r.patron.id = :patronId and r.status in :statuses")
	Page<LoanRequest> findPageByPatronIdAndStatusIn(Long patronId, Collection<LoanRequestStatus> statuses,
			Pageable pageable);

	/**
	 * 이용자의 이 상태들 중 하나인 요청 모두. 서지와 제공관을 함께 읽는다. 먼저 신청한 것부터 나온다.
	 * 진행 중인 요청은 동시 진행 한도만큼만 있어서 쪽을 나누지 않는다.
	 */
	@Query("""
			select r from LoanRequest r
			join fetch r.bibRecord
			join fetch r.lendingLibrary
			where r.patron.id = :patronId and r.status in :statuses
			order by r.id
			""")
	List<LoanRequest> findWithBookByPatronIdAndStatusIn(Long patronId, Collection<LoanRequestStatus> statuses);

	/** 사서 목록. 우리 도서관이 제공관인 요청 한 쪽. 제공관과 상태 인덱스를 탄다 */
	@Query(value = """
			select r from LoanRequest r
			join fetch r.patron
			join fetch r.bibRecord
			join fetch r.item
			join fetch r.lendingLibrary
			join fetch r.borrowingLibrary
			where r.lendingLibrary.id = :libraryId and r.status in :statuses
			""",
			countQuery = """
			select count(r) from LoanRequest r
			where r.lendingLibrary.id = :libraryId and r.status in :statuses
			""")
	Page<LoanRequest> findPageByLendingLibraryIdAndStatusIn(Long libraryId, Collection<LoanRequestStatus> statuses,
			Pageable pageable);

	/** 사서 목록. 우리 도서관이 요청관인 요청 한 쪽. 요청관과 상태 인덱스를 탄다 */
	@Query(value = """
			select r from LoanRequest r
			join fetch r.patron
			join fetch r.bibRecord
			join fetch r.item
			join fetch r.lendingLibrary
			join fetch r.borrowingLibrary
			where r.borrowingLibrary.id = :libraryId and r.status in :statuses
			""",
			countQuery = """
			select count(r) from LoanRequest r
			where r.borrowingLibrary.id = :libraryId and r.status in :statuses
			""")
	Page<LoanRequest> findPageByBorrowingLibraryIdAndStatusIn(Long libraryId, Collection<LoanRequestStatus> statuses,
			Pageable pageable);

	/**
	 * 사서 목록. 요청관도 제공관도 아닌 우리 도서관이 반납받아 가지고 있는 요청 한 쪽.
	 * 반납됨 상태이고 대출 기록의 반납받은 도서관이 우리 도서관인 것이다.
	 */
	@Query(value = """
			select r from LoanRequest r
			join fetch r.patron
			join fetch r.bibRecord
			join fetch r.item
			join fetch r.lendingLibrary
			join fetch r.borrowingLibrary
			where r.status = com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.RETURNED
			  and r.lendingLibrary.id <> :libraryId
			  and r.borrowingLibrary.id <> :libraryId
			  and exists (select 1 from Loan l where l.loanRequestId = r.id and l.returnedLibrary.id = :libraryId)
			""",
			countQuery = """
			select count(r) from LoanRequest r
			where r.status = com.hyeon.interlibraryloan.domain.loanrequest.type.LoanRequestStatus.RETURNED
			  and r.lendingLibrary.id <> :libraryId
			  and r.borrowingLibrary.id <> :libraryId
			  and exists (select 1 from Loan l where l.loanRequestId = r.id and l.returnedLibrary.id = :libraryId)
			""")
	Page<LoanRequest> findPageReturnedAtThirdLibrary(Long libraryId, Pageable pageable);

	/** 사서 목록의 요청 번호 검색. 목록 한 줄에 필요한 연관을 함께 읽는다 */
	@Query("""
			select r from LoanRequest r
			join fetch r.patron
			join fetch r.bibRecord
			join fetch r.item
			join fetch r.lendingLibrary
			join fetch r.borrowingLibrary
			where r.requestNo = :requestNo
			""")
	Optional<LoanRequest> findWithPartiesByRequestNo(String requestNo);

	/** 이 자료들에 걸린, 이 상태들 중 하나인 요청. 자료 기준 진행 중인 요청을 찾는 데 쓴다 */
	List<LoanRequest> findByItemIdInAndStatusIn(Collection<Long> itemIds, Collection<LoanRequestStatus> statuses);

	/** 이 상태들 중 하나인 이용자의 요청 수. 진행 중 한도에 쓴다 */
	long countByPatronIdAndStatusIn(Long patronId, Collection<LoanRequestStatus> statuses);

	/** 이용자가 이 서지를 이 상태들 중 하나로 신청해 두었는가. 같은 서지 중복 신청(BR-20)에 쓴다 */
	boolean existsByPatronIdAndBibRecordIdAndStatusIn(Long patronId, Long bibRecordId,
			Collection<LoanRequestStatus> statuses);
}
