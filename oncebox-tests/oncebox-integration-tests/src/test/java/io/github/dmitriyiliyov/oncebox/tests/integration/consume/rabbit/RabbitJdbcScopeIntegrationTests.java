package io.github.dmitriyiliyov.oncebox.tests.integration.consume.rabbit;

import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ConsumeForm;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ScopeIntegrationVerifier;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.ScopeListeners;
import io.github.dmitriyiliyov.oncebox.tests.integration.consume.shared.TestEventBatchSender;
import io.github.dmitriyiliyov.oncebox.tests.integration.utils.IdExtractor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(RabbitScopeIntegrationTestsConfig.class)
public class RabbitJdbcScopeIntegrationTests extends BaseRabbitIntegrationTests {

    private final ScopeIntegrationVerifier verifier;

    public RabbitJdbcScopeIntegrationTests(
            TestEventBatchSender sender,
            @Qualifier("onceboxJdbcTemplate") JdbcTemplate jdbcTemplate,
            IdExtractor idExtractor,
            @Qualifier("jdbcScopeListeners") ScopeListeners listeners
    ) {
        this.verifier = new ScopeIntegrationVerifier(sender, jdbcTemplate, idExtractor, listeners);
    }

    @BeforeEach
    void cleanUpBefore() {
        verifier.cleanUp();
    }

    @ParameterizedTest
    @EnumSource(ConsumeForm.class)
    @DisplayName("IT consume() when two listeners have different scopes should process event once in each scope")
    void consume_whenListenersHaveDifferentScopes_shouldProcessOnceInEachScope(ConsumeForm form) {
        verifier.consume_whenListenersHaveDifferentScopes_shouldProcessOnceInEachScope(form);
    }

    @ParameterizedTest
    @EnumSource(ConsumeForm.class)
    @DisplayName("IT consume() when two listeners share a scope should process event once between them")
    void consume_whenListenersShareScope_shouldProcessOnceBetweenThem(ConsumeForm form) {
        verifier.consume_whenListenersShareScope_shouldProcessOnceBetweenThem(form);
    }

    @ParameterizedTest
    @EnumSource(value = ConsumeForm.class, names = {"MESSAGES", "IDS"})
    @DisplayName("IT consume() batch when part of it is recorded should skip only what is recorded in its own scope")
    void consume_whenPartOfBatchIsRecorded_shouldSkipOnlyRecordedInOwnScope(ConsumeForm form) {
        verifier.consume_whenPartOfBatchIsRecorded_shouldSkipOnlyRecordedInOwnScope(form);
    }

    @ParameterizedTest
    @EnumSource(ConsumeForm.class)
    @DisplayName("IT consume() when one scope rolls back should keep the other and process redelivery only in that scope")
    void consume_whenOneScopeRollsBack_shouldProcessAgainOnlyInThatScope(ConsumeForm form) {
        verifier.consume_whenOneScopeRollsBack_shouldProcessAgainOnlyInThatScope(form);
    }
}
