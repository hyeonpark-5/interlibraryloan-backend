package com.hyeon.interlibraryloan.domain.family.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 가족 그룹. 가족 구성원을 묶는 번호다.
 * <p>
 * 그룹 자체에는 바뀌는 값이 없다. 누가 속해 있는지는 {@link FamilyMember}가 가진다.
 */
@Getter
@Entity
@Table(name = "family_group")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FamilyGroup {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "family_group_seq")
	@SequenceGenerator(name = "family_group_seq", sequenceName = "family_group_seq", allocationSize = 50)
	private Long id;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	private FamilyGroup(Instant createdAt) {
		this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
	}

	public static FamilyGroup create(Instant now) {
		return new FamilyGroup(now);
	}
}
