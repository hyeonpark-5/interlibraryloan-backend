package com.hyeon.interlibraryloan.seed.generator;

import java.time.LocalDate;

/**
 * 만들 시험용 소장 자료 한 권. 모두 대출 가능하고 상호대차가 허용된 상태로 넣는다.
 *
 * @param materialTypeCode 자료 유형 코드. material_type 테이블의 코드와 같아야 한다
 * @param accessoryNote    부록 설명. 부록이 없으면 null
 */
public record SampleItemSeed(String libraryCode, String barcode, String callNumber, String shelfLocation,
		String materialTypeCode, String accessoryNote, LocalDate acquiredAt) {
}
