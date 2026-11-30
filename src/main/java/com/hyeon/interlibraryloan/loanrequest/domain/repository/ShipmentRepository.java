package com.hyeon.interlibraryloan.loanrequest.domain.repository;

import com.hyeon.interlibraryloan.loanrequest.domain.entity.Shipment;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ShipmentDirection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

	Optional<Shipment> findByLoanRequestIdAndDirection(Long loanRequestId, ShipmentDirection direction);

	/** 조회용. 한 요청의 배송 기록을 보낸 순서대로, 출발지와 도착지 도서관과 함께 읽는다 */
	@Query("""
			select s from Shipment s
			join fetch s.fromLibrary
			join fetch s.toLibrary
			where s.loanRequest.id = :loanRequestId
			order by s.shippedAt, s.id
			""")
	List<Shipment> findWithLibrariesByLoanRequestId(Long loanRequestId);
}
