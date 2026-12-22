package io.board.common.outboxmessagerelay;

import io.board.common.event.EventType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MessageRelayTest {

    @InjectMocks
    private MessageRelay messageRelay;

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private MessageRelayCoordinator messageRelayCoordinator;

    @Mock
    private KafkaTemplate<String, String> messageRelayKafkaTemplate;

    @Test
    void keepsOutboxWhenKafkaPublishFails() {
        Outbox outbox = outbox();
        CompletableFuture<SendResult<String, String>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new RuntimeException("kafka unavailable"));
        given(messageRelayKafkaTemplate.send(anyString(), anyString(), anyString()))
                .willReturn(failed);

        ReflectionTestUtils.invokeMethod(messageRelay, "publishEvent", outbox);

        verify(outboxRepository, never()).delete(outbox);
    }

    @Test
    void deletesOutboxOnlyAfterKafkaPublishSucceeds() {
        Outbox outbox = outbox();
        CompletableFuture<SendResult<String, String>> succeeded =
                CompletableFuture.completedFuture(null);
        given(messageRelayKafkaTemplate.send(anyString(), anyString(), anyString()))
                .willReturn(succeeded);

        ReflectionTestUtils.invokeMethod(messageRelay, "publishEvent", outbox);

        verify(outboxRepository).delete(outbox);
    }

    private Outbox outbox() {
        return Outbox.create(
                1L,
                EventType.ARTICLE_CREATED,
                "{\"eventId\":1}",
                0L
        );
    }
}
