package com.hyeon.interlibraryloan.domain.book.vo;

import com.hyeon.interlibraryloan.domain.book.type.HoldingSkipReason;
import java.util.Objects;

/**
 * 받아온 소장 자료 한 권을 다듬은 결과. 넣을 수 있으면 다듬은 값이, 없으면 건너뛰는 이유가 들어 있다.
 */
public record HoldingImportResult(ImportedHolding holding, HoldingSkipReason skipReason) {

	public HoldingImportResult {
		if ((holding == null) == (skipReason == null)) {
			throw new IllegalArgumentException("다듬은 값과 건너뛰는 이유 가운데 하나만 있어야 합니다");
		}
	}

	public static HoldingImportResult accepted(ImportedHolding holding) {
		return new HoldingImportResult(Objects.requireNonNull(holding, "holding"), null);
	}

	public static HoldingImportResult skipped(HoldingSkipReason reason) {
		return new HoldingImportResult(null, Objects.requireNonNull(reason, "reason"));
	}

	public boolean isSkipped() {
		return skipReason != null;
	}
}
