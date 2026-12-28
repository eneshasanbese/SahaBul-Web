package com.sahabul.entity;

import com.sahabul.enums.CodePurpose;
import com.sahabul.enums.UserRole;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "verification_codes")
@Getter
@Setter
@NoArgsConstructor
public class VerificationCode extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private User user;

	@Enumerated(EnumType.STRING)
	private CodePurpose purpose;

	private String codeHash;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private int attemptCount;

	private Instant expiresAt;

	private String pendingFullName;

	private String pendingPhone;

	private String pendingPasswordHash;

	@Enumerated(EnumType.STRING)
	private UserRole pendingRole;

}
