package com.hyeon.interlibraryloan.seed.generator;

import java.util.List;

/**
 * 만들 시험용 서지 하나와 그 소장 자료.
 */
public record SampleBookSeed(String isbn13, String title, String author, String publisher, short publishedYear,
		String kdc, List<SampleItemSeed> items) {

	public SampleBookSeed {
		items = List.copyOf(items);
	}
}
