package io.github.dmitriyiliyov.oncebox.starter;

import io.github.dmitriyiliyov.oncebox.starter.outbox.OnOutboxEnabledCondition;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

public class OnAnyCleanUpEnabledCondition extends SpringBootCondition {

    @Override
    public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
        Environment environment = context.getEnvironment();
        if (OnOutboxEnabledCondition.isOutboxEnabled(environment)) {
            Boolean isOutboxCleanUpEnabled = environment.getProperty("oncebox.outbox.clean-up.enabled", Boolean.class);
            if (isOutboxCleanUpEnabled == null || isOutboxCleanUpEnabled) {
                return ConditionOutcome.match();
            }

            Boolean isDlqCleanUpEnabled = environment.getProperty("oncebox.outbox.dlq.clean-up.enabled", Boolean.class);
            Boolean isDlqEnabled = environment.getProperty("oncebox.outbox.dlq.enabled", Boolean.class);
            if (isDlqEnabled != null && isDlqEnabled && (isDlqCleanUpEnabled == null || isDlqCleanUpEnabled)) {
                return ConditionOutcome.match();
            }
        }

        Boolean isInboxCleanUpEnabled = environment.getProperty("oncebox.inbox.clean-up.enabled", Boolean.class);
        Boolean isInboxEnabled = environment.getProperty("oncebox.inbox.enabled", Boolean.class);
        if (isInboxCleanUpEnabled != null && isInboxCleanUpEnabled) {
            return ConditionOutcome.match();
        }
        if (isInboxCleanUpEnabled == null && isInboxEnabled != null && isInboxEnabled) {
            return ConditionOutcome.match();
        }
        return ConditionOutcome.noMatch("Nobody has the clean-up function enabled");
    }
}
