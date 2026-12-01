package com.hyeon.interlibraryloan.infrastructure.holdingapi.dto;

import java.util.List;

/**
 * 바깥에서 받아온 소장 자료 한 쪽.
 *
 * @param records    이 쪽의 자료
 * @param totalCount 조건에 맞는 자료의 전체 건수. 다음 쪽이 있는지 판단하는 데 쓴다
 */
public record HoldingPage(List<HoldingRecord> records, int totalCount) {

	public HoldingPage {
		records = List.copyOf(records);
	}

	/**
	 * @param page 지금 쪽 번호. 1부터 센다
	 * @param size 한 쪽에 받는 건수
	 */
	public boolean hasNext(int page, int size) {
		return (long) page * size < totalCount;
	}
}
