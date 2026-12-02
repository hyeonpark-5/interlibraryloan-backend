package com.hyeon.interlibraryloan.domain.member.service;

import com.hyeon.interlibraryloan.domain.member.dto.response.StaffPatronSummary;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.policy.PatronNameMask;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.global.common.Actor;
import com.hyeon.interlibraryloan.global.common.ActorType;
import com.hyeon.interlibraryloan.global.exception.ErrorCode;
import com.hyeon.interlibraryloan.global.exception.ForbiddenException;
import com.hyeon.interlibraryloan.global.exception.InvalidInputException;
import com.hyeon.interlibraryloan.global.exception.NotFoundException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link StaffPatronQueryService} 구현.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StaffPatronQueryServiceImpl implements StaffPatronQueryService {

	private final PatronRepository patronRepository;

	@Override
	public StaffPatronSummary findByCardNumber(Long libraryId, String cardNumber, Actor actor) {
		Objects.requireNonNull(actor, "actor");
		if (actor.type() != ActorType.LIBRARIAN) {
			throw new ForbiddenException("이용자는 사서만 찾을 수 있습니다");
		}
		if (cardNumber == null || cardNumber.isBlank()) {
			throw new InvalidInputException("회원증 번호(cardNumber)가 있어야 합니다");
		}
		Long targetLibraryId = libraryId == null ? actor.libraryId() : libraryId;
		String trimmed = cardNumber.strip();
		Patron patron = patronRepository.findByLibraryIdAndCardNumber(targetLibraryId, trimmed)
				.orElseThrow(() -> new NotFoundException(ErrorCode.PATRON_NOT_FOUND,
						"그 도서관에 이 회원증 번호의 이용자가 없습니다: " + trimmed));
		boolean own = patron.getLibrary().getId().equals(actor.libraryId());
		return new StaffPatronSummary(patron.getId(),
				own ? patron.getName() : PatronNameMask.mask(patron.getName()), !own,
				patron.getCardNumber(), patron.getLibrary().getId(), patron.getLibrary().getName(),
				patron.getStatus());
	}
}
