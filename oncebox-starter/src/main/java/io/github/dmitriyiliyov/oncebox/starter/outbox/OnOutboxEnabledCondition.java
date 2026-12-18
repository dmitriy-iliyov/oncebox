package io.github.dmitriyiliyov.oncebox.starter.outbox;

import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.ConfigurationPropertyState;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

public class OnOutboxEnabledCondition extends SpringBootCondition {

    private static final ConfigurationPropertyName OUTBOX_PROPERTY = ConfigurationPropertyName.of("oncebox.outbox");

    public static boolean isOutboxEnabled(Environment environment) {
        Boolean enabled = environment.getProperty("oncebox.outbox.enabled", Boolean.class);
        if (enabled != null) {
            return enabled;
        }
        for (ConfigurationPropertySource source : ConfigurationPropertySources.get(environment)) {
            if (source.containsDescendantOf(OUTBOX_PROPERTY) == ConfigurationPropertyState.PRESENT) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
        Environment environment = context.getEnvironment();
        Boolean enabled = environment.getProperty("oncebox.outbox.enabled", Boolean.class);
        if (enabled != null) {
            return enabled
                    ? ConditionOutcome.match("'outbox.enabled' is true")
                    : ConditionOutcome.noMatch("'outbox.enabled' is false");
        }
        return isOutboxEnabled(environment)
                ? ConditionOutcome.match("an 'outbox' property is set")
                : ConditionOutcome.noMatch("no 'outbox' property is set");
    }
}
