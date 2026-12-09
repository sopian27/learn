package dev.cryptoportfolio.price;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// ADR 0003 "Retensi". No lock on purpose: the DELETE is idempotent, two replicas only do double work once a day.
@Component
public class PriceSnapshotPurgeJob {

    private static final Logger log = LoggerFactory.getLogger(PriceSnapshotPurgeJob.class);

    static final String PURGE_SQL = """
            DELETE FROM price_snapshot p
            WHERE p.fetched_at < now() - interval '7 days'
              AND EXISTS (
                  SELECT 1 FROM price_snapshot n
                  WHERE n.symbol = p.symbol
                    AND n.vs_currency = p.vs_currency
                    AND n.fetched_at > p.fetched_at)
            """;

    private final JdbcTemplate jdbc;

    public PriceSnapshotPurgeJob(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(cron = "0 0 3 * * *")
    public int purge() {
        int deleted = jdbc.update(PURGE_SQL);
        log.info("Purged {} old price snapshots", deleted);
        return deleted;
    }
}
