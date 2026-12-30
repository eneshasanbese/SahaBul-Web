package com.sahabul.dto.staff;

/** Davetin durumu. Veritabanında tutulmaz, her okumada hesaplanır. */
public enum InvitationStatus {

	/** Aranan sayı doldu; süresi geçse de böyle kalır. */
	FULL,

	OPEN,

	/** Dolmadan süresi geçti. */
	EXPIRED

}
