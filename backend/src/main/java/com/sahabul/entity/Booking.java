package com.sahabul.entity;

import com.sahabul.enums.BookingSource;
import com.sahabul.enums.BookingStatus;
import com.sahabul.enums.UserRole;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "bookings")
@Getter
@Setter
@NoArgsConstructor
public class Booking extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY)
	private Pitch pitch;

	@Enumerated(EnumType.STRING)
	private BookingSource source;

	@Enumerated(EnumType.STRING)
	private BookingStatus status;

	private Instant startsAt;

	private BigDecimal price;

	@ManyToOne(fetch = FetchType.LAZY)
	private User player;

	private Instant holdExpiresAt;

	private String customerName;

	private String customerPhone;

	@ManyToOne(fetch = FetchType.LAZY)
	private User createdByUser;

	private String createdByName;

	private Instant cancelledAt;

	@ManyToOne(fetch = FetchType.LAZY)
	private User cancelledByUser;

	private String cancelledByName;

	@Enumerated(EnumType.STRING)
	private UserRole cancelledByRole;

	private String cancelReason;

}
