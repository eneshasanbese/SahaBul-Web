package com.sahabul.support;

import com.sahabul.util.TurkeyTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

/** İleri alınabilen saat. Test beklemeden "15 dakika sonra ne olur" sorusunu sınayabilir. */
@TestComponent
@Primary
public class MutableClock extends Clock {

	private volatile Duration offset = Duration.ZERO;

	public void advance(Duration duration) {
		offset = offset.plus(duration);
	}

	/** Saati verilen ana getirir; saat oradan ilerlemeye devam eder. */
	public void set(Instant instant) {
		offset = Duration.between(Instant.now(), instant);
	}

	/** Gerçek zamana döner. */
	public void reset() {
		offset = Duration.ZERO;
	}

	@Override
	public Instant instant() {
		return Instant.now().plus(offset);
	}

	@Override
	public ZoneId getZone() {
		return TurkeyTime.ZONE;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		throw new UnsupportedOperationException();
	}

}
