package com.hyeon.interlibraryloan.loanrequest.domain.repository;

import com.hyeon.interlibraryloan.loanrequest.domain.entity.Shipment;
import com.hyeon.interlibraryloan.loanrequest.domain.type.ShipmentDirection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

	Optional<Shipment> findByLoanRequestIdAndDirection(Long loanRequestId, ShipmentDirection direction);
}
