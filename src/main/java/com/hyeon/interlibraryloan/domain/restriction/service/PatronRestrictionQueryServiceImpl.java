package com.hyeon.interlibraryloan.domain.restriction.service;

import com.hyeon.interlibraryloan.domain.restriction.repository.PatronRestrictionRepository;
import java.time.LocalDate;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link PatronRestrictionQueryService} 구현.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PatronRestrictionQueryServiceImpl implements PatronRestrictionQueryService {

	private final PatronRestrictionRepository restrictionRepository;

	@Override
	public boolean isRestrictedAt(Long patronId, Long libraryId, LocalDate today) {
		Objects.requireNonNull(patronId, "patronId");
		Objects.requireNonNull(libraryId, "libraryId");
		Objects.requireNonNull(today, "today");
		return restrictionRepository.existsActiveAt(patronId, libraryId, today);
	}
}
