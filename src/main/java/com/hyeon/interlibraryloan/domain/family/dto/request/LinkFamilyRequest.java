package com.hyeon.interlibraryloan.domain.family.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 가족으로 묶을 이용자들.
 *
 * @param patronIds 이용자 id. 서로 다른 두 명 이상
 */
public record LinkFamilyRequest(
		@NotNull(message = "묶을 이용자를 골라야 합니다")
		@Size(min = 2, message = "가족으로 묶으려면 이용자가 2명 이상이어야 합니다")
		List<@NotNull(message = "이용자 id가 비어 있습니다") Long> patronIds) {
}
