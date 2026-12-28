package com.sahabul.entity;

import com.sahabul.enums.UserRole;
import com.sahabul.enums.UserStatus;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User extends BaseEntity {

	private String fullName;

	private String email;

	private String phone;

	private String passwordHash;

	@Enumerated(EnumType.STRING)
	private UserRole role;

	@Enumerated(EnumType.STRING)
	private UserStatus status;

	private Instant suspendedAt;

	private boolean returnsToPlayer;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private int failedLoginCount;

	private Instant lockedUntil;

}
