package io.github.dmitriyiliyov.oncebox.starter.inbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.dmitriyiliyov.oncebox.core.OnceboxHeaders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InboxRabbitAutoConfigurationUnitTests {

    private InboxRabbitAutoConfiguration tested;

    @Mock
    private InboxProperties inboxProperties;

    @BeforeEach
    void setUp() {
        tested = new InboxRabbitAutoConfiguration(inboxProperties);
    }

    @Test
    @DisplayName("UT inboxRabbitMessageConverter() when mappings are absent and flag is default should fail naming 'inbox.mappings'")
    void inboxRabbitMessageConverter_whenMappingsAreAbsentAndFlagIsDefault_shouldFailNamingMappings() {
        // given
        when(inboxProperties.getMappingsOrEmpty()).thenReturn(Map.of());
        when(inboxProperties.failOnEmptyMappings()).thenReturn(true);

        // when / then
        assertThatThrownBy(() -> tested.inboxRabbitMessageConverter(new ObjectMapper()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("'inbox.mappings'")
                .hasMessageContaining("'inbox.fail-on-empty-mappings=false'")
                .hasMessageContaining("'inboxRabbitMessageConverter'");
    }

    @Test
    @DisplayName("UT inboxRabbitMessageConverter() when mappings are absent and 'fail-on-empty-mappings=false' should create converter")
    void inboxRabbitMessageConverter_whenMappingsAreAbsentAndFailOnEmptyMappingsIsFalse_shouldCreateConverter() {
        // given
        when(inboxProperties.getMappingsOrEmpty()).thenReturn(Map.of());
        when(inboxProperties.failOnEmptyMappings()).thenReturn(false);

        // when
        MessageConverter result = tested.inboxRabbitMessageConverter(new ObjectMapper());

        // then
        assertThat(result).isInstanceOf(Jackson2JsonMessageConverter.class);
    }

    @Test
    @DisplayName("UT inboxRabbitMessageConverter() when mappings are present should map the event type header to its class")
    void inboxRabbitMessageConverter_whenMappingsArePresent_shouldMapEventTypeToItsClass() {
        // given
        when(inboxProperties.getMappingsOrEmpty()).thenReturn(Map.of("test-event", TestEvent.class));

        // when
        MessageConverter result = tested.inboxRabbitMessageConverter(new ObjectMapper());

        // then
        assertThat(result).isInstanceOf(Jackson2JsonMessageConverter.class);
        Class<?> mapped = ((Jackson2JsonMessageConverter) result).getClassMapper().toClass(eventTypeProperties("test-event"));
        assertThat(mapped).isEqualTo(TestEvent.class);
    }

    private static MessageProperties eventTypeProperties(String eventType) {
        MessageProperties properties = new MessageProperties();
        properties.setHeader(OnceboxHeaders.EVENT_TYPE.getValue(), eventType);
        return properties;
    }
}
