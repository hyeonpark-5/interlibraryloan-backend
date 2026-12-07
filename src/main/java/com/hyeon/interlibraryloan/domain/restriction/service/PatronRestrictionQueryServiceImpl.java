package com.hyeon.interlibraryloan.domain.restriction.service;

import com.hyeon.interlibraryloan.domain.restriction.repository.PatronRestrictionRepository;
import com.hyeon.interlibraryloan.domain.restriction.type.RestrictionReason;
import com.hyeon.interlibraryloan.domain.restriction.vo.ActiveRestriction;
import java.time.LocalDate;
import java.util.List;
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
		return restrictionRepository.existsActiveAtLibrary(patronId, libraryId, today);
	}

	@Override
	public boolean isRestrictedForUnclaimed(Long patronId, LocalDate today) {
		Objects.requireNonNull(patronId, "patronId");
		Objects.requireNonNull(today, "today");
		return restrictionRepository.existsActiveByReason(patronId, RestrictionReason.UNCLAIMED, today);
	}

	@Override
	public boolean isRestrictedFromReceiving(Long patronId, Long lendingLibraryId, LocalDate today) {
		return isRestrictedForUnclaimed(patronId, today) || isRestrictedAt(patronId, lendingLibraryId, today);
	}

	@Override
	public List<ActiveRestriction> activeRestrictions(Long patronId, LocalDate today) {
		Objects.requireNonNull(patronId, "patronId");
		Objects.requireNonNull(today, "today");
		return restrictionRepository.findActiveWithLibrary(patronId, today).stream()
				.map(restriction -> new ActiveRestriction(
						restriction.getReason(),
						restriction.getLibrary() == null ? null : restriction.getLibrary().getName(),
						restriction.getEndsOn()))
				.toList();
	}
}
