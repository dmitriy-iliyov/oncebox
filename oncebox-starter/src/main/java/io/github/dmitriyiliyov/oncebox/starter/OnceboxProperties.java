package io.github.dmitriyiliyov.oncebox.starter;

import io.github.dmitriyiliyov.oncebox.core.OnceboxPropertiesHolder;
import io.github.dmitriyiliyov.oncebox.core.polling.PollingPropertiesHolder;
import io.github.dmitriyiliyov.oncebox.core.utils.ListUtils;
import io.github.dmitriyiliyov.oncebox.starter.inbox.InboxProperties;
import io.github.dmitriyiliyov.oncebox.starter.outbox.OutboxProperties;
import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@ConfigurationProperties(prefix = "oncebox", ignoreUnknownFields = false)
public class OnceboxProperties implements OnceboxPropertiesHolder {

    private final UUID workerId = UUID.randomUUID();
    private Integer threadPoolSize;
    @NestedConfigurationProperty
    private OutboxProperties outbox;
    @NestedConfigurationProperty
    private InboxProperties inbox;
    @NestedConfigurationProperty
    private SchemaProperties schema;
    @NestedConfigurationProperty
    private DistributedLockProperties distributedLock;

    public OnceboxProperties() {}

    @PostConstruct
    public void applyDefaults() {
        if (outbox == null) {
            outbox = new OutboxProperties();
            outbox.setEnabled(false);
        }
        outbox.applyDefaults();

        if (inbox == null) {
            inbox = new InboxProperties();
            inbox.setEnabled(false);
        }
        inbox.applyDefaults();

        if (schema == null) {
            schema = new SchemaProperties();
            schema.setMode(SchemaProperties.DEFAULT_MODE);
        }
        schema.applyDefaults();

        if (distributedLock == null) {
            distributedLock = new DistributedLockProperties();
        }
        distributedLock.applyDefaults();

        threadPoolSize = threadPoolSize == null ? resolveDefaultThreadPoolSize() : threadPoolSize;
    }

    /**
     * One thread per job, so that a job waiting for the broker or the database does not hold back the others.
     */
    private int resolveDefaultThreadPoolSize() {
        int jobs = 0;
        if (outbox.isEnabled()) {
            jobs++;         // stuck recovery
            jobs += outbox.getEvents().size();
            if (outbox.isCleanUpEnabled()) {
                jobs++;
            }
            if (outbox.getDlq().isEnabled()) {
                jobs += 2;  // transfers to and from the DLQ
                if (outbox.getDlq().getCleanUp().isEnabled()) {
                    jobs++;
                }
            }
        }
        if (inbox.isEnabled() && inbox.getCleanUp().isEnabled()) {
            jobs++;
        }
        return Math.max(jobs, 1);
    }

    public UUID getWorkerId() {
        return workerId;
    }

    public Integer getThreadPoolSize() {
        return threadPoolSize;
    }

    public void setThreadPoolSize(Integer threadPoolSize) {
        this.threadPoolSize = threadPoolSize;
    }

    public OutboxProperties getOutbox() {
        return outbox;
    }

    public void setOutbox(OutboxProperties outbox) {
        this.outbox = outbox;
    }

    public InboxProperties getInbox() {
        return inbox;
    }

    public void setInbox(InboxProperties inbox) {
        this.inbox = inbox;
    }

    public SchemaProperties getSchema() {
        return schema;
    }

    public void setSchema(SchemaProperties schema) {
        this.schema = schema;
    }

    public DistributedLockProperties getDistributedLock() {
        return distributedLock;
    }

    public void setDistributedLock(DistributedLockProperties distributedLock) {
        this.distributedLock = distributedLock;
    }

    public String toStringWithOutbox() {
        return "OnceboxProperties{" +
                "workerId=" + workerId +
                ", threadPoolSize=" + threadPoolSize +
                ", schema=" + schema +
                ", distributedLock=" + distributedLock +
                ", outbox=" + outbox +
                '}';
    }

    public String toStringWithInbox() {
        return "OnceboxProperties{" +
                "workerId=" + workerId +
                ", threadPoolSize=" + threadPoolSize +
                ", schema=" + schema +
                ", distributedLock=" + distributedLock +
                ", inbox=" + inbox +
                '}';
    }

    @Override
    public String toString() {
        return "OnceboxProperties{" +
                "workerId=" + workerId +
                ", threadPoolSize=" + threadPoolSize +
                ", schema=" + schema +
                ", distributedLock=" + distributedLock +
                ", outbox=" + outbox +
                ", inbox=" + inbox +
                '}';
    }

    public static final class CleanUpProperties implements CleanUpPropertiesHolder {

        private static final int DEFAULT_BATCH_SIZE = 500;
        private static final Duration DEFAULT_TTL = Duration.ofHours(24);
        private static final PollingProperties.Defaults POLLING_DEFAULTS = PollingProperties.Defaults.ofAdaptive(
                PollingType.ADAPTIVE,
                Duration.ofMinutes(5),
                Duration.ofSeconds(5),
                Duration.ofMinutes(1),
                2.0
        );

        private Boolean enabled;
        private Integer batchSize;
        private Duration ttl;
        @NestedConfigurationProperty
        private PollingProperties polling;

        public void applyDefaults() {
            applyDefaults("clean-up");
        }

        /**
         * @param section the path of this block in the configuration, which messages about its properties start with.
         */
        public void applyDefaults(String section) {
            if (enabled == null || enabled) {
                enabled = true;
                if (batchSize != null && batchSize <= 0) {
                    throw new IllegalArgumentException("'%s.batch-size' cannot be negative or 0".formatted(section));
                }
                batchSize = batchSize == null ? DEFAULT_BATCH_SIZE : batchSize;
                ttl = ttl == null ? DEFAULT_TTL : ttl;
                polling = polling == null ? new PollingProperties() : polling;
                polling.applyDefaults(POLLING_DEFAULTS, "%s.polling".formatted(section));
            } else {
                enabled = false;
                batchSize = 0;
                ttl = null;
                polling = new PollingProperties();
            }
        }

        public Boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(Boolean enabled) {
            this.enabled = enabled;
        }

        @Override
        public Integer getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(Integer batchSize) {
            this.batchSize = batchSize;
        }

        @Override
        public Duration getTtl() {
            return ttl;
        }

        public void setTtl(Duration ttl) {
            this.ttl = ttl;
        }

        public PollingProperties getPolling() {
            return polling;
        }

        public void setPolling(PollingProperties polling) {
            this.polling = polling;
        }

        @Override
        public Duration getInitialDelay() {
            return polling.getInitialDelay();
        }

        @Override
        public Duration getFixedDelay() {
            return polling.getFixedDelay();
        }

        @Override
        public Duration getMinFixedDelay() {
            return polling.getMinFixedDelay();
        }

        @Override
        public Duration getMaxFixedDelay() {
            return polling.getMaxFixedDelay();
        }

        @Override
        public Double getMultiplier() {
            return polling.getMultiplier();
        }

        @Override
        public String toString() {
            return "CleanUpProperties{" +
                    "enabled=" + enabled +
                    ", batchSize=" + batchSize +
                    ", ttl=" + ttl +
                    ", polling=" + polling +
                    '}';
        }
    }

    public static final class SchemaProperties {

        static final Mode DEFAULT_MODE = Mode.NONE;
        private Mode mode;

        public void applyDefaults() {
            this.mode = mode == null ? DEFAULT_MODE : mode;
        }

        public Mode getMode() {
            return mode;
        }

        public void setMode(Mode mode) {
            this.mode = mode;
        }

        @Override
        public String toString() {
            return "SchemaProperties{" +
                    "mode=" + mode +
                    '}';
        }

        /**
         * How oncebox creates its tables at startup, set by {@code oncebox.schema.mode}.
         */
        public enum Mode {
            FLYWAY, LIQUIBASE, DEV, NONE
        }
    }

    public static final class MetricsProperties {

        private Boolean enabled;
        @NestedConfigurationProperty
        private GaugeProperties gauge;

        public Boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(Boolean enabled) {
            this.enabled = enabled;
        }

        public GaugeProperties getGauge() {
            return gauge;
        }

        public void setGauge(GaugeProperties gauge) {
            this.gauge = gauge;
        }

        public void applyDefaults() {
            if (enabled != null && enabled) {
                enabled = true;
                if (gauge == null) {
                    gauge = new GaugeProperties();
                    gauge.setEnabled(false);
                }
            } else {
                enabled = false;
                gauge = new GaugeProperties();
                gauge.setEnabled(false);
            }
            gauge.applyDefaults();
        }

        @Override
        public String toString() {
            return "MetricsProperties{" +
                    "enabled=" + enabled +
                    ", gauge=" + gauge +
                    '}';
        }

        public static final class GaugeProperties {

            private Boolean enabled;
            @NestedConfigurationProperty
            private CacheProperties cache;

            public Boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(Boolean enabled) {
                this.enabled = enabled;
            }

            public CacheProperties getCache() {
                return cache;
            }

            public void setCache(CacheProperties cache) {
                this.cache = cache;
            }

            public void applyDefaults() {
                if (enabled != null && enabled) {
                    enabled = true;
                    if (cache == null) {
                        cache = new CacheProperties();
                        cache.setEnabled(true);
                    }
                } else {
                    enabled = false;
                    cache = new CacheProperties();
                    cache.setEnabled(false);
                }
                cache.applyDefaults();
            }

            @Override
            public String toString() {
                return "GaugeProperties{" +
                        "enabled=" + enabled +
                        ", cache=" + cache +
                        '}';
            }

            public static final class CacheProperties {

                private static final List<Duration> DEFAULT_TTLS = List.of(
                        Duration.ofSeconds(60), Duration.ofSeconds(60), Duration.ofSeconds(60)
                );

                private Boolean enabled;
                private List<Duration> ttls;

                public Boolean isEnabled() {
                    return enabled;
                }

                public void setEnabled(Boolean enabled) {
                    this.enabled = enabled;
                }

                public List<Duration> getTtls() {
                    return ttls;
                }

                public void setTtls(List<Duration> ttls) {
                    this.ttls = ttls;
                }

                public void applyDefaults() {
                    if (enabled == null || enabled) {
                        enabled = true;
                        if (ListUtils.isEmpty(ttls) || ttls.size() != DEFAULT_TTLS.size()) {
                            ttls = DEFAULT_TTLS;
                        }
                    } else {
                        enabled = false;
                        ttls = Collections.emptyList();
                    }
                }

                @Override
                public String toString() {
                    return "CacheProperties{" +
                            "enabled=" + enabled +
                            ", ttls=" + ttls +
                            '}';
                }
            }
        }
    }

    public static final class PollingProperties implements PollingPropertiesHolder {

        private PollingType type;
        private Duration initialDelay;
        private Duration fixedDelay;
        private Duration minFixedDelay;
        private Duration maxFixedDelay;
        private Double multiplier;

        public void applyDefaults(Defaults defaults) {
            applyDefaults(defaults, null);
        }

        /**
         * @param defaults the values taken for the properties that are not set.
         * @param section  the path of this block in the configuration, which messages about its properties start with;
         *                 {@code null} to name a property alone.
         */
        public void applyDefaults(Defaults defaults, String section) {
            type = type == null ? defaults.type() : type;
            initialDelay = initialDelay == null ? defaults.initialDelay() : initialDelay;
            // Delays are inherited only from defaults of the same type: the others are placeholders, not settings
            boolean sameType = type == defaults.type();
            switch (type) {
                case FIXED -> {
                    fixedDelay = fixedDelay == null && sameType ? defaults.fixedDelay() : fixedDelay;
                    minFixedDelay = Duration.ZERO;
                    maxFixedDelay = Duration.ZERO;
                    multiplier = Double.NaN;
                }
                case ADAPTIVE -> {
                    minFixedDelay = minFixedDelay == null && sameType ? defaults.minFixedDelay() : minFixedDelay;
                    maxFixedDelay = maxFixedDelay == null && sameType ? defaults.maxFixedDelay() : maxFixedDelay;
                    multiplier = multiplier == null && sameType ? defaults.multiplier() : multiplier;
                    fixedDelay = Duration.ZERO;
                }
            }
            validate(section);
        }

        public void validate() {
            validate(null);
        }

        private void validate(String section) {
            Objects.requireNonNull(type, "type cannot be null");
            switch (type) {
                case FIXED -> validateFixed(initialDelay, fixedDelay, section);
                case ADAPTIVE -> validateAdaptive(initialDelay, minFixedDelay, maxFixedDelay, multiplier, section);
            }
        }

        private static void validateFixed(Duration initialDelay, Duration fixedDelay, String section) {
            validateInitialDelay(initialDelay, section);
            Objects.requireNonNull(fixedDelay, "%s cannot be null".formatted(key(section, "fixed-delay")));
            if (fixedDelay.isNegative() || fixedDelay.isZero()) {
                throw new IllegalArgumentException("%s cannot be negative or 0".formatted(key(section, "fixed-delay")));
            }
        }

        private static void validateAdaptive(Duration initialDelay, Duration minFixedDelay, Duration maxFixedDelay,
                                             Double multiplier, String section) {
            validateInitialDelay(initialDelay, section);
            Objects.requireNonNull(minFixedDelay, "%s cannot be null".formatted(key(section, "min-fixed-delay")));
            Objects.requireNonNull(maxFixedDelay, "%s cannot be null".formatted(key(section, "max-fixed-delay")));
            if (minFixedDelay.isNegative() || minFixedDelay.isZero()) {
                throw new IllegalArgumentException("%s cannot be negative or 0".formatted(key(section, "min-fixed-delay")));
            }
            if (minFixedDelay.compareTo(maxFixedDelay) > 0) {
                throw new IllegalArgumentException("%s cannot be greater than %s"
                        .formatted(key(section, "min-fixed-delay"), key(section, "max-fixed-delay")));
            }
            Objects.requireNonNull(multiplier, "%s cannot be null".formatted(key(section, "multiplier")));
            if (!(multiplier > 1)) {
                throw new IllegalArgumentException("%s must be greater than 1".formatted(key(section, "multiplier")));
            }
        }

        private static void validateInitialDelay(Duration initialDelay, String section) {
            Objects.requireNonNull(initialDelay, "%s cannot be null".formatted(key(section, "initial-delay")));
            if (initialDelay.isNegative()) {
                throw new IllegalArgumentException("%s cannot be negative".formatted(key(section, "initial-delay")));
            }
        }

        private static String key(String section, String name) {
            return section == null ? "'%s'".formatted(name) : "'%s.%s'".formatted(section, name);
        }

        public PollingType getType() {
            return type;
        }

        public void setType(PollingType type) {
            this.type = type;
        }

        @Override
        public Duration getInitialDelay() {
            return initialDelay;
        }

        public void setInitialDelay(Duration initialDelay) {
            this.initialDelay = initialDelay;
        }

        @Override
        public Duration getFixedDelay() {
            return fixedDelay;
        }

        public void setFixedDelay(Duration fixedDelay) {
            this.fixedDelay = fixedDelay;
        }

        @Override
        public Duration getMinFixedDelay() {
            return minFixedDelay;
        }

        public void setMinFixedDelay(Duration minFixedDelay) {
            this.minFixedDelay = minFixedDelay;
        }

        @Override
        public Duration getMaxFixedDelay() {
            return maxFixedDelay;
        }

        public void setMaxFixedDelay(Duration maxFixedDelay) {
            this.maxFixedDelay = maxFixedDelay;
        }

        @Override
        public Double getMultiplier() {
            return multiplier;
        }

        public void setMultiplier(Double multiplier) {
            this.multiplier = multiplier;
        }

        @Override
        public String toString() {
            return "PollingProperties{" +
                    "type=" + type +
                    ", initialDelay=" + initialDelay +
                    ", fixedDelay=" + fixedDelay +
                    ", minFixedDelay=" + minFixedDelay +
                    ", maxFixedDelay=" + maxFixedDelay +
                    ", multiplier=" + multiplier +
                    '}';
        }

        public record Defaults(
                PollingType type,
                Duration initialDelay,
                Duration fixedDelay,
                Duration minFixedDelay,
                Duration maxFixedDelay,
                Double multiplier
        ) {

            public Defaults {
                validate(type, initialDelay, fixedDelay, minFixedDelay, maxFixedDelay, multiplier);
            }

            private static void validate(PollingType type, Duration initialDelay, Duration fixedDelay,
                                         Duration minFixedDelay, Duration maxFixedDelay, Double multiplier) {
                Objects.requireNonNull(type, "type cannot be null");
                switch (type) {
                    case FIXED -> validateForFixed(type, initialDelay, fixedDelay);
                    case ADAPTIVE -> validateForAdaptive(type, initialDelay, minFixedDelay, maxFixedDelay, multiplier);
                }
            }

            private static void validateForAdaptive(PollingType type, Duration initialDelay, Duration minFixedDelay,
                                                    Duration maxFixedDelay, Double multiplier) {
                Objects.requireNonNull(type, "type cannot be null");
                validateAdaptive(initialDelay, minFixedDelay, maxFixedDelay, multiplier, null);
            }

            private static void validateForFixed(PollingType type, Duration initialDelay, Duration fixedDelay) {
                Objects.requireNonNull(type, "type cannot be null");
                validateFixed(initialDelay, fixedDelay, null);
            }

            public static Defaults ofAdaptive(PollingType type, Duration initialDelay, Duration minFixedDelay,
                                              Duration maxFixedDelay, Double multiplier) {
                validateForAdaptive(type, initialDelay, minFixedDelay, maxFixedDelay, multiplier);
                return new Defaults(
                        type,
                        initialDelay,
                        Duration.ZERO,
                        minFixedDelay,
                        maxFixedDelay,
                        multiplier
                );
            }

            public static Defaults ofFixed(PollingType type, Duration initialDelay, Duration fixedDelay) {
                validateForFixed(type, initialDelay, fixedDelay);
                return new Defaults(
                        type,
                        initialDelay,
                        fixedDelay,
                        Duration.ZERO,
                        Duration.ZERO,
                        Double.NaN
                );
            }

            public static Defaults ofPollingProperties(PollingProperties polling) {
                validate(polling.getType(), polling.getInitialDelay(), polling.getFixedDelay(),
                        polling.getMinFixedDelay(), polling.getMaxFixedDelay(), polling.getMultiplier());
                return new Defaults(
                        polling.getType(),
                        polling.getInitialDelay(),
                        polling.getFixedDelay(),
                        polling.getMinFixedDelay(),
                        polling.getMaxFixedDelay(),
                        polling.getMultiplier()
                );
            }
        }
    }

    public static final class DistributedLockProperties {

        private Duration lockAtLeastFor = Duration.ofSeconds(1);
        private Duration lockAtMostFor = Duration.ofMinutes(1);
        private Boolean resolveByPollingProperties = true;

        public void applyDefaults() {
            Objects.requireNonNull(lockAtLeastFor, "'distributed-lock.lock-at-least-for' cannot be null");
            Objects.requireNonNull(lockAtMostFor, "'distributed-lock.lock-at-most-for' cannot be null");
            if (resolveByPollingProperties) {
                lockAtLeastFor = Duration.ZERO;
                lockAtMostFor = Duration.ZERO;
            }
        }

        public Duration getLockAtLeastFor() {
            return lockAtLeastFor;
        }

        public void setLockAtLeastFor(Duration lockAtLeastFor) {
            this.lockAtLeastFor = lockAtLeastFor;
        }

        public Duration getLockAtMostFor() {
            return lockAtMostFor;
        }

        public void setLockAtMostFor(Duration lockAtMostFor) {
            this.lockAtMostFor = lockAtMostFor;
        }

        public Boolean isResolveByPollingProperties() {
            return resolveByPollingProperties;
        }

        public void setResolveByPollingProperties(Boolean resolveByPollingProperties) {
            this.resolveByPollingProperties = resolveByPollingProperties;
        }

        @Override
        public String toString() {
            return "DistributedLockProperties{" +
                    "lockAtLeastFor=" + lockAtLeastFor +
                    ", lockAtMostFor=" + lockAtMostFor +
                    ", resolveByPollingProperties=" + resolveByPollingProperties +
                    '}';
        }
    }
}
