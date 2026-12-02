package com.hyeon.interlibraryloan.seed.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.hyeon.interlibraryloan.TestcontainersConfiguration;
import com.hyeon.interlibraryloan.domain.family.entity.FamilyMember;
import com.hyeon.interlibraryloan.domain.family.repository.FamilyGroupRepository;
import com.hyeon.interlibraryloan.domain.family.repository.FamilyMemberRepository;
import com.hyeon.interlibraryloan.domain.library.entity.Library;
import com.hyeon.interlibraryloan.domain.library.repository.LibraryRepository;
import com.hyeon.interlibraryloan.domain.member.entity.Patron;
import com.hyeon.interlibraryloan.domain.member.repository.PatronRepository;
import com.hyeon.interlibraryloan.domain.member.type.PatronStatus;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * 시험용 가족을 실제 DB에 넣는다. 테스트가 끝나면 롤백되어 다른 테스트에 영향을 주지 않는다.
 */
@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
class SampleFamilySeederTest {

	@Autowired
	SyntheticDataSeeder seeder;

	@Autowired
	FamilyGroupRepository familyGroupRepository;

	@Autowired
	FamilyMemberRepository familyMemberRepository;

	@Autowired
	PatronRepository patronRepository;

	@Autowired
	LibraryRepository libraryRepository;

	@Test
	@DisplayName("도서관마다 가족 하나를 만들고, 자기 도서관 이용자 둘과 다음 도서관 이용자 하나를 묶는다")
	void seedSampleFamilies() {
		// given
		seeder.seed();

		// when
		SampleFamilySeedResult result = seeder.seedSampleFamilies();

		// then
		assertThat(result).isEqualTo(SampleFamilySeedResult.created(22, 66));
		assertThat(familyGroupRepository.count()).isEqualTo(22);
		assertThat(familyMemberRepository.count()).isEqualTo(66);

		// 강남도서관(MA)의 첫 정상 이용자는 같은 도서관 둘째, 다음 도서관(MB) 셋째와 가족이다
		Library gangnam = libraryRepository.findByCode("MA").orElseThrow();
		Library gangdong = libraryRepository.findByCode("MB").orElseThrow();
		List<Patron> own = patronRepository.findByLibraryIdAndStatusOrderByCardNumber(gangnam.getId(),
				PatronStatus.ACTIVE);
		List<Patron> next = patronRepository.findByLibraryIdAndStatusOrderByCardNumber(gangdong.getId(),
				PatronStatus.ACTIVE);
		assertThat(familyMemberRepository.existsInSameGroup(own.get(0).getId(), own.get(1).getId())).isTrue();
		assertThat(familyMemberRepository.existsInSameGroup(own.get(0).getId(), next.get(2).getId())).isTrue();
		assertThat(familyMemberRepository.existsInSameGroup(own.get(0).getId(), next.get(0).getId())).isFalse();

		// 확인한 직원은 그 가족을 만든 도서관의 사서다
		FamilyMember member = familyMemberRepository.findById(own.get(0).getId()).orElseThrow();
		assertThat(member.getVerifiedBy().getLibrary().getId()).isEqualTo(gangnam.getId());
	}

	@Test
	@DisplayName("이미 가족이 있으면 아무것도 넣지 않는다")
	void skipWhenFamiliesExist() {
		// given
		seeder.seed();
		seeder.seedSampleFamilies();

		// when
		SampleFamilySeedResult second = seeder.seedSampleFamilies();

		// then
		assertThat(second).isEqualTo(SampleFamilySeedResult.skippedResult());
		assertThat(familyGroupRepository.count()).isEqualTo(22);
	}

	@Test
	@DisplayName("이용자와 사서가 없으면 가족을 만들지 않는다")
	void nothingWithoutPatrons() {
		// when
		SampleFamilySeedResult result = seeder.seedSampleFamilies();

		// then
		assertThat(result).isEqualTo(SampleFamilySeedResult.created(0, 0));
		assertThat(familyGroupRepository.count()).isZero();
	}
}
