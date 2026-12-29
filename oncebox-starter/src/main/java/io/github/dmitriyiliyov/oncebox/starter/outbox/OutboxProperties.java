package io.github.dmitriyiliyov.oncebox.starter.outbox;

import io.github.dmitriyiliyov.oncebox.core.outbox.OutboxPropertiesHolder;
import io.github.dmitriyiliyov.oncebox.starter.OnceboxProperties;
import io.github.dmitriyiliyov.oncebox.starter.PollingType;
import io.github.dmitriyiliyov.oncebox.starter.TransportType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import java.time.Duration;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public class OutboxProperties implements OutboxPropertiesHolder {

    private static final Logger log = LoggerFactory.getLogger(OutboxProperties.class);

    private Boolean enabled;
    @NestedConfigurationProperty
    private SenderProperties sender;
    @NestedConfigurationProperty
    private EventProperties.Defaults defaults;
    private Map<String, EventProperties> events;
    @NestedConfigurationProperty
    private StuckRecoveryProperties stuckRecovery;
    @NestedConfigurationProperty
    private OnceboxProperties.CleanUpProperties cleanUp;
    @NestedConfigurationProperty
    private DlqProperties dlq;
    @NestedConfigurationProperty
    private OnceboxProperties.MetricsProperties metrics;

    public OutboxProperties() {}

    public void applyDefaults() {
        if (enabled == null || enabled) {
            enabled = true;

            if (sender == null) {
                throw new IllegalArgumentException("'sender' cannot be null");
            }
            sender.applyDefaults();

            defaults = defaults == null ? new EventProperties.Defaults() : defaults;
            defaults.applyDefaults();

            if (events == null) {
                throw new IllegalArgumentException("'events' cannot be null");
            }
            if (events.isEmpty()) {
                log.warn("Outbox is configured with empty 'events'");
            }
            events = applyDefaults(events);

            stuckRecovery = stuckRecovery == null ? new StuckRecoveryProperties() : stuckRecovery;
            stuckRecovery.applyDefaults();

            if (sender.getEmergencyTimeout().compareTo(stuckRecovery.getMaxBatchProcessingTime()) >= 0) {
                throw new IllegalStateException("""
                                'sender.emergency-timeout' (%s) must be less than 'stuck-recovery.max-batch-processing-time' (%s), \
                                otherwise a batch still being sent is recovered as stuck and published twice"""
                        .formatted(sender.getEmergencyTimeout(), stuckRecovery.getMaxBatchProcessingTime())
                );
            }

            if (cleanUp == null) {
                cleanUp = new OnceboxProperties.CleanUpProperties();
                cleanUp.setEnabled(true);
            }
            cleanUp.applyDefaults("outbox.clean-up");
            if (!cleanUp.isEnabled()) {
                log.warn("Outbox is configured with 'clean-up.enabled=false', processed outbox storage will not be cleaned automatically");
            }

            if (dlq == null) {
                dlq = new DlqProperties();
                dlq.setEnabled(false);
            }
            dlq.applyDefaults();
            if (!dlq.isEnabled()) {
                log.warn("Outbox is configured with 'dlq.enabled=false', failed outbox events will not be managed automatically");
            }

            if (metrics == null) {
                metrics = new OnceboxProperties.MetricsProperties();
                metrics.setEnabled(false);
            }
            metrics.applyDefaults();
            log.debug("OutboxProperties successfully initialized");
        } else {
            enabled = false;

            defaults = new EventProperties.Defaults();
            defaults.applyDefaults();

            events = Collections.emptyMap();

            cleanUp = new OnceboxProperties.CleanUpProperties();
            cleanUp.setEnabled(false);
            cleanUp.applyDefaults("outbox.clean-up");

            dlq = new DlqProperties();
            dlq.setEnabled(false);
            dlq.applyDefaults();

            metrics = new OnceboxProperties.MetricsProperties();
            metrics.setEnabled(false);
            metrics.applyDefaults();
        }
    }

    private Map<String, EventProperties> applyDefaults(Map<String, EventProperties> eventPropertiesMap) {
        return eventPropertiesMap.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(
                        e -> {
                            String eventType = e.getKey();
                            if (eventType == null) {
                                throw new IllegalArgumentException("'events' key cannot be null");
                            }
                            if (eventType.isBlank()) {
                                throw new IllegalArgumentException("'events' key cannot be blank");
                            }
                            return eventType;
                        },
                        e -> {
                            EventProperties event = e.getValue();
                            event.setEventType(e.getKey());
                            event.applyDefaults(defaults);
                            return event;
                        }
                ));
    }

    public Boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public SenderProperties getSender() {
        return sender;
    }

    public void setSender(SenderProperties sender) {
        this.sender = sender;
    }

    public OutboxProperties.EventProperties.Defaults getDefaults() {
        return this.defaults;
    }

    public void setDefaults(EventProperties.Defaults defaults) {
        this.defaults = defaults;
    }

    @Override
    public boolean existEventType(String eventType) {
        return events.containsKey(eventType);
    }

    @Override
    public Map<String, EventPropertiesHolder> getEventHolders() {
        return events.entrySet()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> (EventPropertiesHolder) e.getValue()));
    }

    @Override
    public boolean isEventOrdered(String eventType) {
        EventProperties properties = events.get(eventType);
        if (properties == null) return false;
        return properties.isOrdered();
    }

    public Map<String, EventProperties> getEvents() {
        return events;
    }

    public void setEvents(Map<String, EventProperties> events) {
        this.events = events;
    }

    public StuckRecoveryProperties getStuckRecovery() {
        return stuckRecovery;
    }

    public void setStuckRecovery(StuckRecoveryProperties stuckRecovery) {
        this.stuckRecovery = stuckRecovery;
    }

    public boolean isCleanUpEnabled() {
        return cleanUp.isEnabled();
    }

    public OnceboxProperties.CleanUpProperties getCleanUp() {
        return cleanUp;
    }

    public void setCleanUp(OnceboxProperties.CleanUpProperties cleanUp) {
        this.cleanUp = cleanUp;
    }

    public DlqProperties getDlq() {
        return dlq;
    }

    public void setDlq(DlqProperties dlq) {
        this.dlq = dlq;
    }

    public OnceboxProperties.MetricsProperties getMetrics() {
        return metrics;
    }

    public void setMetrics(OnceboxProperties.MetricsProperties metrics) {
        this.metrics = metrics;
    }

    @Override
    public String toString() {
        return "OutboxProperties{" +
                "enabled=" + enabled +
                ", sender=" + sender +
                ", defaults=" + defaults +
                ", events=" + events +
                ", stuckRecovery=" + stuckRecovery +
                ", cleanUp=" + cleanUp +
                ", dlq=" + dlq +
                ", metrics=" + metrics +
                '}';
    }

    public static final class SenderProperties {

        private static final Duration DEFAULT_EMERGENCY_TIMEOUT = Duration.ofSeconds(120);

        private TransportType type;
        private String beanName;
        private Duration emergencyTimeout;
        private Boolean failOnUnsafeAcks;

        public void applyDefaults() {
            if (type == null) {
                throw new IllegalArgumentException("'sender.type' cannot be null");
            }
            emergencyTimeout = emergencyTimeout == null ? DEFAULT_EMERGENCY_TIMEOUT : emergencyTimeout;
            failOnUnsafeAcks = failOnUnsafeAcks == null || failOnUnsafeAcks;
        }

        public TransportType getType() {
            return type;
        }

        public void setType(TransportType type) {
            this.type = type;
        }

        public String getBeanName() {
            return beanName;
        }

        public void setBeanName(String beanName) {
            this.beanName = beanName;
        }

        public Duration getEmergencyTimeout() {
            return emergencyTimeout;
        }

        public void setEmergencyTimeout(Duration emergencyTimeout) {
            this.emergencyTimeout = emergencyTimeout;
        }

        public Boolean failOnUnsafeAcks() {
            return failOnUnsafeAcks;
        }

        public void setFailOnUnsafeAcks(Boolean failOnUnsafeAcks) {
            this.failOnUnsafeAcks = failOnUnsafeAcks;
        }

        @Override
        public String toString() {
            return "SenderProperties{" +
                    "type=" + type +
                    ", beanName='" + beanName + '\'' +
                    ", emergencyTimeout=" + emergencyTimeout +
                    ", failOnUnsafeAcks=" + failOnUnsafeAcks +
                    '}';
        }
    }

    public static final class BackoffProperties {

        private static final Duration MAX_DELAY_CEILING = Duration.ofDays(365);
        private static final Duration MIN_DELAY = Duration.ofMillis(1);

        private Boolean enabled;
        private Duration delay;
        private Double multiplier;
        private Duration maxDelay;

        public BackoffProperties() {
            this.enabled = true;
        }

        public BackoffProperties(Boolean enabled, Duration delay, Double multiplier, Duration maxDelay) {
            this.enabled = enabled;
            this.delay = delay;
            this.multiplier = multiplier;
            this.maxDelay = maxDelay;
        }

        public void applyDefaults(Defaults defaults, String section) {
            if (enabled != null && !enabled) {
                return;
            }
            enabled = true;
            delay = delay == null ? defaults.delay() : delay;
            if (delay.compareTo(MIN_DELAY) < 0) {
                throw new IllegalArgumentException("'%s.delay' cannot be less than 1 ms".formatted(section));
            }
            multiplier = multiplier == null ? defaults.multiplier() : multiplier;
            if (multiplier < 1 || Double.isNaN(multiplier)) {
                throw new IllegalArgumentException("'%s.multiplier' cannot be less than 1 or NaN".formatted(section));
            }
            maxDelay = maxDelay == null ? defaults.maxDelay() : maxDelay;
            if (maxDelay.compareTo(MIN_DELAY) < 0) {
                throw new IllegalArgumentException("'%s.max-delay' cannot be less than 1 ms".formatted(section));
            }
            if (maxDelay.compareTo(MAX_DELAY_CEILING) > 0) {
                throw new IllegalArgumentException("'%s.max-delay' cannot be greater than %d days"
                        .formatted(section, MAX_DELAY_CEILING.toDays()));
            }
            if (delay.compareTo(maxDelay) > 0) {
                throw new IllegalArgumentException("'%s.delay' (%s) cannot be greater than '%s.max-delay' (%s)"
                        .formatted(section, delay, section, maxDelay));
            }
        }

        public Boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(Boolean enabled) {
            this.enabled = enabled;
        }

        public Duration getDelay() {
            return delay;
        }

        public void setDelay(Duration delay) {
            this.delay = delay;
        }

        public Double getMultiplier() {
            return multiplier;
        }

        public void setMultiplier(Double multiplier) {
            this.multiplier = multiplier;
        }

        public Duration getMaxDelay() {
            return maxDelay;
        }

        public void setMaxDelay(Duration maxDelay) {
            this.maxDelay = maxDelay;
        }

        @Override
        public String toString() {
            return "BackoffProperties{" +
                    "enabled=" + enabled +
                    ", delay=" + delay +
                    ", multiplier=" + multiplier +
                    ", maxDelay=" + maxDelay +
                    '}';
        }

        public record Defaults(
                Duration delay,
                Double multiplier,
                Duration maxDelay
        ) {

            public static Defaults ofBackoffProperties(BackoffProperties backoff) {
                return new Defaults(backoff.getDelay(), backoff.getMultiplier(), backoff.getMaxDelay());
            }
        }
    }

    public static final class EventProperties implements EventPropertiesHolder {

        private String eventType;
        private String topic;
        private boolean ordered;
        private Integer batchSize;
        @NestedConfigurationProperty
        private OnceboxProperties.PollingProperties polling;
        private Integer maxRetries;
        @NestedConfigurationProperty
        private BackoffProperties backoff;

        public void applyDefaults(Defaults defaults) {
            if (eventType == null) {
                throw new IllegalArgumentException("'events' key cannot be null");
            }
            if (eventType.isBlank()) {
                throw new IllegalArgumentException("'events' key cannot be blank");
            }
            if (topic == null) {
                throw new IllegalArgumentException("'events.%s.topic' cannot be null".formatted(eventType));
            }
            if (topic.isBlank()) {
                throw new IllegalArgumentException("'events.%s.topic' cannot be blank".formatted(eventType));
            }
            if (batchSize != null && batchSize <= 0) {
                throw new IllegalArgumentException("'events.%s.batch-size' cannot be negative or 0".formatted(eventType));
            }
            batchSize = batchSize == null ? defaults.getBatchSize() : batchSize;
            polling = polling == null ? defaults.getPolling() : polling;
            polling.applyDefaults(defaults.getPollingDefaults(), "events.%s.polling".formatted(eventType));
            if (maxRetries != null && maxRetries < 0) {
                throw new IllegalArgumentException("'events.%s.max-retries' cannot be negative".formatted(eventType));
            }
            maxRetries = maxRetries == null ? defaults.getMaxRetries() : maxRetries;
            backoff = backoff == null ? defaults.getBackoff() : backoff;
            backoff.applyDefaults(defaults.getBackoffDefaults(), "events.%s.backoff".formatted(eventType));
        }

        @Override
        public String getEventType() {
            return eventType;
        }

        public void setEventType(String eventType) {
            this.eventType = eventType;
        }

        @Override
        public String getTopic() {
            return topic;
        }

        public void setTopic(String topic) {
            this.topic = topic;
        }

        @Override
        public boolean isOrdered() {
            return ordered;
        }

        public void setOrdered(boolean ordered) {
            this.ordered = ordered;
        }

        @Override
        public Integer getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(Integer batchSize) {
            this.batchSize = batchSize;
        }

        public OnceboxProperties.PollingProperties getPolling() {
            return polling;
        }

        public void setPolling(OnceboxProperties.PollingProperties polling) {
            this.polling = polling;
        }

        @Override
        public Integer getMaxRetries() {
            return maxRetries;
        }

        public void setMaxRetries(Integer maxRetries) {
            this.maxRetries = maxRetries;
        }

        public BackoffProperties getBackoff() {
            return backoff;
        }

        public void setBackoff(BackoffProperties backoff) {
            this.backoff = backoff;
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
        public boolean isBackoffEnabled() {
            return backoff.isEnabled();
        }

        @Override
        public Double backoffMultiplier() {
            return backoff.getMultiplier();
        }

        @Override
        public Long backoffDelay() {
            return backoff.getDelay().toMillis();
        }

        @Override
        public Long backoffMaxDelay() {
            return backoff.getMaxDelay().toMillis();
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof EventProperties that)) return false;
            return Objects.equals(eventType, that.eventType)
                    && Objects.equals(topic, that.topic)
                    && ordered == that.ordered
                    && Objects.equals(batchSize, that.batchSize)
                    && Objects.equals(polling, that.polling)
                    && Objects.equals(maxRetries, that.maxRetries)
                    && Objects.equals(backoff, that.backoff);
        }

        @Override
        public int hashCode() {
            return Objects.hash(eventType, topic, ordered, batchSize, polling, maxRetries, backoff);
        }

        @Override
        public String toString() {
            return "EventProperties{" +
                    "eventType='" + eventType + '\'' +
                    ", topic='" + topic + '\'' +
                    ", ordered=" + ordered +
                    ", batchSize=" + batchSize +
                    ", polling=" + polling +
                    ", maxRetries=" + maxRetries +
                    ", backoff=" + backoff +
                    '}';
        }

        public static final class Defaults {

            private static final int DEFAULT_BATCH_SIZE = 200;
            private static final OnceboxProperties.PollingProperties.Defaults POLLING_DEFAULTS = OnceboxProperties.PollingProperties.Defaults.ofAdaptive(
                    PollingType.ADAPTIVE,
                    Duration.ofMinutes(5),
                    Duration.ofMillis(250),
                    Duration.ofMinutes(1),
                    1.5
            );
            private static final int DEFAULT_MAX_RETRY = 3;
            private static final BackoffProperties.Defaults BACKOFF_DEFAULTS = new BackoffProperties.Defaults(
                    Duration.ofSeconds(10), 3.0, Duration.ofDays(7)
            );

            private Integer batchSize;
            @NestedConfigurationProperty
            private OnceboxProperties.PollingProperties polling;
            private Integer maxRetries;
            @NestedConfigurationProperty
            private BackoffProperties backoff;

            public Defaults() {
                batchSize = DEFAULT_BATCH_SIZE;
                polling = new OnceboxProperties.PollingProperties();
                maxRetries = DEFAULT_MAX_RETRY;
                backoff = new BackoffProperties();
            }

            public void applyDefaults() {
                if (batchSize != null && batchSize <= 0) {
                    throw new IllegalArgumentException("'defaults.batch-size' cannot be negative or 0");
                }
                batchSize = batchSize == null ? DEFAULT_BATCH_SIZE : batchSize;
                polling = polling == null ? new OnceboxProperties.PollingProperties() : polling;
                polling.applyDefaults(POLLING_DEFAULTS, "defaults.polling");
                maxRetries = maxRetries == null || maxRetries < 0 ? DEFAULT_MAX_RETRY : maxRetries;
                backoff = backoff == null ? new BackoffProperties() : backoff;
                backoff.applyDefaults(BACKOFF_DEFAULTS, "defaults.backoff");
            }

            public void setBatchSize(Integer batchSize) {
                this.batchSize = batchSize;
            }

            public int getBatchSize() {
                return batchSize;
            }

            public OnceboxProperties.PollingProperties getPolling() {
                return polling;
            }

            public OnceboxProperties.PollingProperties.Defaults getPollingDefaults() {
                return OnceboxProperties.PollingProperties.Defaults.ofPollingProperties(polling);
            }

            public void setPolling(OnceboxProperties.PollingProperties polling) {
                this.polling = polling;
            }

            public int getMaxRetries() {
                return maxRetries;
            }

            public void setMaxRetries(Integer maxRetries) {
                this.maxRetries = maxRetries;
            }

            public BackoffProperties getBackoff() {
                return backoff;
            }

            public BackoffProperties.Defaults getBackoffDefaults() {
                if (!backoff.isEnabled()) {
                    // The delay and multiplier of a disabled backoff are not inherited, only its max delay is
                    Duration maxDelay = backoff.getMaxDelay();
                    return new BackoffProperties.Defaults(
                            BACKOFF_DEFAULTS.delay(),
                            BACKOFF_DEFAULTS.multiplier(),
                            maxDelay == null ? BACKOFF_DEFAULTS.maxDelay() : maxDelay
                    );
                }
                return BackoffProperties.Defaults.ofBackoffProperties(backoff);
            }

            public void setBackoff(BackoffProperties backoff) {
                this.backoff = backoff;
            }

            @Override
            public String toString() {
                return "Defaults{" +
                        "batchSize=" + batchSize +
                        ", polling=" + polling +
                        ", maxRetries=" + maxRetries +
                        ", backoff=" + backoff +
                        '}';
            }
        }
    }

    public static final class StuckRecoveryProperties implements StuckRecoveryPropertiesHolder {

        private static final int DEFAULT_BATCH_SIZE = 500;
        private static final Duration DEFAULT_MAX_BATCH_PROCESSING_TIME = Duration.ofMinutes(5);
        private static final OnceboxProperties.PollingProperties.Defaults POLLING_DEFAULTS = OnceboxProperties.PollingProperties.Defaults.ofAdaptive(
                PollingType.ADAPTIVE,
                Duration.ofMinutes(5),
                Duration.ofSeconds(1),
                Duration.ofMinutes(1),
                4.0
        );

        private Integer batchSize;
        private Duration maxBatchProcessingTime;
        @NestedConfigurationProperty
        private OnceboxProperties.PollingProperties polling;

        public StuckRecoveryProperties() {
            this.batchSize = DEFAULT_BATCH_SIZE;
            this.maxBatchProcessingTime = DEFAULT_MAX_BATCH_PROCESSING_TIME;
            this.polling = new OnceboxProperties.PollingProperties();
        }

        public void applyDefaults() {
            if (batchSize != null && batchSize <= 0) {
                throw new IllegalArgumentException("'stuck-recovery.batch-size' cannot be negative or 0");
            }
            batchSize = batchSize == null ? DEFAULT_BATCH_SIZE : batchSize;
            maxBatchProcessingTime = maxBatchProcessingTime == null ? DEFAULT_MAX_BATCH_PROCESSING_TIME : maxBatchProcessingTime;
            polling = polling == null ? new OnceboxProperties.PollingProperties() : polling;
            polling.applyDefaults(POLLING_DEFAULTS, "stuck-recovery.polling");
        }

        @Override
        public Integer getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(Integer batchSize) {
            this.batchSize = batchSize;
        }

        @Override
        public Duration getMaxBatchProcessingTime() {
            return maxBatchProcessingTime;
        }

        public void setMaxBatchProcessingTime(Duration maxBatchProcessingTime) {
            this.maxBatchProcessingTime = maxBatchProcessingTime;
        }

        public OnceboxProperties.PollingProperties getPolling() {
            return polling;
        }

        public void setPolling(OnceboxProperties.PollingProperties polling) {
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
            return "StuckRecoveryProperties{" +
                    "batchSize=" + batchSize +
                    ", maxBatchProcessingTime=" + maxBatchProcessingTime +
                    ", polling=" + polling +
                    '}';
        }
    }

    public static final class DlqProperties implements DlqPropertiesHolder {

        private static final Defaults DEFAULTS = new Defaults(
                500,
                OnceboxProperties.PollingProperties.Defaults.ofAdaptive(
                        PollingType.ADAPTIVE,
                        Duration.ofMinutes(5),
                        Duration.ofSeconds(1),
                        Duration.ofMinutes(2),
                        10.0
                )
        );

        private Boolean enabled;
        private Integer batchSize;
        @NestedConfigurationProperty
        private OnceboxProperties.PollingProperties polling;
        @NestedConfigurationProperty
        private TransferProperties transferTo;
        @NestedConfigurationProperty
        private TransferProperties transferFrom;
        @NestedConfigurationProperty
        private OnceboxProperties.CleanUpProperties cleanUp;

        public void applyDefaults() {
            if (enabled != null && enabled) {
                enabled = true;

                if (batchSize != null && batchSize <= 0) {
                    throw new IllegalArgumentException("'dlq.batch-size' cannot be negative or 0");
                }
                batchSize = batchSize == null ? DEFAULTS.batchSize() : batchSize;
                polling = polling == null ? new OnceboxProperties.PollingProperties() : polling;
                polling.applyDefaults(DEFAULTS.pollingDefaults(), "dlq.polling");

                Defaults currentDefaults = new Defaults(
                        batchSize,
                        OnceboxProperties.PollingProperties.Defaults.ofPollingProperties(polling)
                );

                transferTo = transferTo == null ? new TransferProperties() : transferTo;
                transferTo.applyDefaults(currentDefaults, "dlq.transfer-to");
                transferFrom = transferFrom == null ? new TransferProperties() : transferFrom;
                transferFrom.applyDefaults(currentDefaults, "dlq.transfer-from");

                if (cleanUp == null) {
                    cleanUp = new OnceboxProperties.CleanUpProperties();
                    cleanUp.setEnabled(true);
                }
                cleanUp.applyDefaults("dlq.clean-up");
            } else {
                enabled = false;
                transferTo = new TransferProperties();
                transferFrom = new TransferProperties();

                cleanUp = new OnceboxProperties.CleanUpProperties();
                cleanUp.setEnabled(false);
                cleanUp.applyDefaults("dlq.clean-up");
            }
        }

        public Boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(Boolean enabled) {
            this.enabled = enabled;
        }

        public Integer getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(Integer batchSize) {
            this.batchSize = batchSize;
        }

        public OnceboxProperties.PollingProperties getPolling() {
            return polling;
        }

        public void setPolling(OnceboxProperties.PollingProperties polling) {
            this.polling = polling;
        }

        @Override
        public TransferProperties getTransferTo() {
            return transferTo;
        }

        public void setTransferTo(TransferProperties transferTo) {
            this.transferTo = transferTo;
        }

        @Override
        public TransferProperties getTransferFrom() {
            return transferFrom;
        }

        public void setTransferFrom(TransferProperties transferFrom) {
            this.transferFrom = transferFrom;
        }

        public OnceboxProperties.CleanUpProperties getCleanUp() {
            return cleanUp;
        }

        public void setCleanUp(OnceboxProperties.CleanUpProperties cleanUp) {
            this.cleanUp = cleanUp;
        }

        @Override
        public String toString() {
            return "DlqProperties{" +
                    "enabled=" + enabled +
                    ", transferTo=" + transferTo +
                    ", transferFrom=" + transferFrom +
                    ", cleanUp=" + cleanUp +
                    '}';
        }

        public record Defaults(
                Integer batchSize,
                OnceboxProperties.PollingProperties.Defaults pollingDefaults
        ) {}

        public static class TransferProperties implements TransferPropertiesHolder {

            private Integer batchSize;
            @NestedConfigurationProperty
            private OnceboxProperties.PollingProperties polling;

            public void applyDefaults(Defaults defaults, String section) {
                if (batchSize != null && batchSize <= 0) {
                    throw new IllegalArgumentException("'%s.batch-size' cannot be negative or 0".formatted(section));
                }
                batchSize = batchSize == null ? defaults.batchSize() : batchSize;
                polling = polling == null ? new OnceboxProperties.PollingProperties() : polling;
                polling.applyDefaults(defaults.pollingDefaults(), "%s.polling".formatted(section));
            }

            @Override
            public Integer getBatchSize() {
                return batchSize;
            }

            public void setBatchSize(Integer batchSize) {
                this.batchSize = batchSize;
            }

            public OnceboxProperties.PollingProperties getPolling() {
                return polling;
            }

            public void setPolling(OnceboxProperties.PollingProperties polling) {
                this.polling = polling;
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
            public Duration getInitialDelay() {
                return polling.getInitialDelay();
            }

            @Override
            public Duration getFixedDelay() {
                return polling.getFixedDelay();
            }

            @Override
            public String toString() {
                return "TransferProperties{" +
                        "batchSize=" + batchSize +
                        ", polling=" + polling +
                        '}';
            }
        }
    }
}