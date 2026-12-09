package dev.cryptoportfolio.price;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

// Age comes from the DB, not a field in the poller: ShedLock means only one replica polls, so a per-instance
// "last success" would read stale on every other replica. NaN = no snapshot yet (a NaN alert rule must treat it as down).
@Component
class PriceSnapshotAgeGauge implements MeterBinder {

    static final String NAME = "price.snapshot.age";

    private final JdbcTemplate jdbc;

    PriceSnapshotAgeGauge(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder(NAME, this, PriceSnapshotAgeGauge::ageSeconds)
                .baseUnit("seconds")
                .description("Seconds since the newest price_snapshot.fetched_at (DB clock)")
                .register(registry);
    }

    double ageSeconds() {
        Double age = jdbc.queryForObject(
                "SELECT extract(epoch FROM now() - max(fetched_at)) FROM price_snapshot", Double.class);
        return age == null ? Double.NaN : age;
    }
}
