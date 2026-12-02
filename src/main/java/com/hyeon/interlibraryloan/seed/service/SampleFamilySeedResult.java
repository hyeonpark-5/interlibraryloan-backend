package com.hyeon.interlibraryloan.seed.service;

/**
 * 시험용 가족 넣기 결과.
 *
 * @param skipped 이미 가족이 있어서 아무것도 하지 않았는지
 */
public record SampleFamilySeedResult(boolean skipped, int familyCount, int memberCount) {

	public static SampleFamilySeedResult skippedResult() {
		return new SampleFamilySeedResult(true, 0, 0);
	}

	public static SampleFamilySeedResult created(int familyCount, int memberCount) {
		return new SampleFamilySeedResult(false, familyCount, memberCount);
	}
}
