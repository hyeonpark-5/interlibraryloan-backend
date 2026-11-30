package com.hyeon.interlibraryloan.seed.application;

/**
 * 시험용 책 넣기 결과.
 *
 * @param skipped 이미 책이 있어서 아무것도 하지 않았는지
 */
public record SampleBookSeedResult(boolean skipped, int bibCount, int itemCount) {

	public static SampleBookSeedResult skippedResult() {
		return new SampleBookSeedResult(true, 0, 0);
	}

	public static SampleBookSeedResult created(int bibCount, int itemCount) {
		return new SampleBookSeedResult(false, bibCount, itemCount);
	}
}
