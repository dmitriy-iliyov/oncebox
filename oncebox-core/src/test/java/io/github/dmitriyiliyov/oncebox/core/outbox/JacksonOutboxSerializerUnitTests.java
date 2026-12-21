package io.github.dmitriyiliyov.oncebox.core.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JacksonOutboxSerializerUnitTests {

    private static final UUID ID_1 = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa1");
    private static final UUID ID_2 = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa2");

    @Mock
    private ObjectMapper mapper;

    @Mock
    private UuidGenerator uuidGenerator;

    @InjectMocks
    private JacksonOutboxSerializer tested;

    @Test
    @DisplayName("UT constructor when mapper is null should throw NullPointerException")
    void constructor_whenMapperIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new JacksonOutboxSerializer(null, uuidGenerator))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("mapper cannot be null");
    }

    @Test
    @DisplayName("UT constructor when uuidGenerator is null should throw NullPointerException")
    void constructor_whenUuidGeneratorIsNull_shouldThrowNullPointerException() {
        assertThatThrownBy(() -> new JacksonOutboxSerializer(mapper, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("uuidGenerator cannot be null");
    }

    @Test
    @DisplayName("UT serialize() when the event is serialized should return a new pending event without times")
    void serialize_whenEventIsSerialized_shouldReturnNewPendingEventWithoutTimes() throws Exception {
        // given
        TestEvent event = new TestEvent("test");
        when(uuidGenerator.generate()).thenReturn(ID_1);
        when(mapper.writeValueAsString(event)).thenReturn("{\"value\":\"test\"}");

        // when
        OutboxEvent result = tested.serialize("type", event);

        // then
        assertThat(result.getId()).isEqualTo(ID_1);
        assertThat(result.getStatus()).isEqualTo(EventStatus.PENDING);
        assertThat(result.getEventType()).isEqualTo("type");
        assertThat(result.getPayloadType()).isEqualTo(TestEvent.class.getName());
        assertThat(result.getPayload()).isEqualTo("{\"value\":\"test\"}");
        assertThat(result.getCreatedAt()).isNull();
        assertThat(result.getNextRetryAt()).isNull();
    }

    @Test
    @DisplayName("UT serialize() when Jackson fails should throw OutboxSerializationException")
    void serialize_whenJacksonFails_shouldThrowOutboxSerializationException() throws Exception {
        // given
        TestEvent event = new TestEvent("fail");
        when(uuidGenerator.generate()).thenReturn(ID_1);
        when(mapper.writeValueAsString(event)).thenThrow(JsonProcessingException.class);

        // when / then
        assertThatThrownBy(() -> tested.serialize("type", event))
                .isInstanceOf(OutboxSerializationException.class)
                .hasCauseInstanceOf(JsonProcessingException.class);
    }

    @Test
    @DisplayName("UT serialize() when the id generator fails should let its exception through")
    void serialize_whenUuidGeneratorFails_shouldLetExceptionThrough() {
        // given
        when(uuidGenerator.generate()).thenThrow(new IllegalStateException("UUID error"));

        // when / then
        assertThatThrownBy(() -> tested.serialize("type", new TestEvent("error")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("UUID error");
    }

    @Test
    @DisplayName("UT serialize() without an aggregate key should return an event without a key")
    void serialize_whenNoAggregateKeyIsGiven_shouldReturnEventWithoutKey() throws Exception {
        // given
        TestEvent event = new TestEvent("test");
        when(uuidGenerator.generate()).thenReturn(ID_1);
        when(mapper.writeValueAsString(event)).thenReturn("{\"value\":\"test\"}");

        // when
        OutboxEvent result = tested.serialize("type", event);

        // then
        assertThat(result.getAggregateKey()).isNull();
    }

    @Test
    @DisplayName("UT serialize(key) should return a new pending event carrying the key as a string")
    void serializeWithKey_whenEventIsSerialized_shouldReturnPendingEventCarryingKey() throws Exception {
        // given
        TestEvent event = new TestEvent("test");
        when(uuidGenerator.generate()).thenReturn(ID_1);
        when(mapper.writeValueAsString(event)).thenReturn("{\"value\":\"test\"}");

        // when
        OutboxEvent result = tested.serialize("type", "order-1", event);

        // then
        assertThat(result.getId()).isEqualTo(ID_1);
        assertThat(result.getStatus()).isEqualTo(EventStatus.PENDING);
        assertThat(result.getEventType()).isEqualTo("type");
        assertThat(result.getAggregateKey()).isEqualTo("order-1");
        assertThat(result.getPayloadType()).isEqualTo(TestEvent.class.getName());
        assertThat(result.getPayload()).isEqualTo("{\"value\":\"test\"}");
        assertThat(result.getCreatedAt()).isNull();
        assertThat(result.getNextRetryAt()).isNull();
    }

    @Test
    @DisplayName("UT serialize(key) when the key is a UUID should store its canonical string form")
    void serializeWithKey_whenKeyIsUuid_shouldStoreItsCanonicalString() throws Exception {
        // given
        TestEvent event = new TestEvent("test");
        when(uuidGenerator.generate()).thenReturn(ID_1);
        when(mapper.writeValueAsString(event)).thenReturn("{}");

        // when
        OutboxEvent result = tested.serialize("type", ID_2, event);

        // then
        assertThat(result.getAggregateKey()).isEqualTo("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaa2");
    }

    @Test
    @DisplayName("UT serialize(key) when the key is a Long should store its decimal form")
    void serializeWithKey_whenKeyIsLong_shouldStoreItsDecimalForm() throws Exception {
        // given
        TestEvent event = new TestEvent("test");
        when(uuidGenerator.generate()).thenReturn(ID_1);
        when(mapper.writeValueAsString(event)).thenReturn("{}");

        // when
        OutboxEvent result = tested.serialize("type", 42L, event);

        // then
        assertThat(result.getAggregateKey()).isEqualTo("42");
    }

    @Test
    @DisplayName("UT serialize(key) when Jackson fails should throw OutboxSerializationException")
    void serializeWithKey_whenJacksonFails_shouldThrowOutboxSerializationException() throws Exception {
        // given
        TestEvent event = new TestEvent("fail");
        when(uuidGenerator.generate()).thenReturn(ID_1);
        when(mapper.writeValueAsString(event)).thenThrow(JsonProcessingException.class);

        // when / then
        assertThatThrownBy(() -> tested.serialize("type", "order-1", event))
                .isInstanceOf(OutboxSerializationException.class)
                .hasMessage("Error serializing outbox event, eventType=type")
                .hasCauseInstanceOf(JsonProcessingException.class);
    }

    @Test
    @DisplayName("UT serialize(key) when the key is null should throw NPE instead of storing the string null")
    void serializeWithKey_whenKeyIsNull_shouldThrowNullPointerException() {
        // when / then
        assertThatThrownBy(() -> tested.serialize("type", null, new TestEvent("test")))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("aggregateKey cannot be null");
        verifyNoInteractions(uuidGenerator, mapper);
    }

    record TestEvent(String value) {}
}
