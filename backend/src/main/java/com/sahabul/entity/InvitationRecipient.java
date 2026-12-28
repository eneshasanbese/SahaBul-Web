package com.sahabul.entity;

import jakarta.persistence.Entity;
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
@Table(name = "invitation_recipients")
@Getter
@Setter
@NoArgsConstructor
public class InvitationRecipient extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private Invitation invitation;

	private String fullName;

	private String email;

	private String codeHash;

	@JdbcTypeCode(SqlTypes.SMALLINT)
	private int attemptCount;

	private Instant codeSentAt;

	private Instant acceptedAt;

	private Instant cancelledAt;

}
