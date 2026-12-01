package afsdigital.grahamselect.api.upload.infrastructure.messaging;

import afsdigital.grahamselect.api.upload.infrastructure.parser.FastExcelB3TradeRowParser;
import afsdigital.grahamselect.api.upload.infrastructure.parser.SinacorPdfTradeParser;
import afsdigital.grahamselect.common.upload.application.usecase.ProcessB3FileUseCase;
import afsdigital.grahamselect.common.upload.domain.events.FileUploadedEvent;
import afsdigital.grahamselect.common.user.application.repository.PurgedSubjectPort;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KafkaB3FileUploadedConsumerTest {

    @Mock
    private FastExcelB3TradeRowParser tradeRowParser;
    @Mock
    private SinacorPdfTradeParser sinacorPdfTradeParser;
    @Mock
    private ProcessB3FileUseCase processB3FileUseCase;
    @Mock
    private PurgedSubjectPort purgedSubjectPort;

    @TempDir
    Path storage;

    private ObjectMapper objectMapper;
    private KafkaB3FileUploadedConsumer consumer;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        consumer = new KafkaB3FileUploadedConsumer(
                objectMapper, tradeRowParser, sinacorPdfTradeParser, processB3FileUseCase, purgedSubjectPort);
        ReflectionTestUtils.setField(consumer, "baseStoragePath", storage.toString());
    }

    @Test
    void shouldDiscardUploadAndDeleteRawFileWhenUserWasPurged() throws Exception {
        Path file = Files.writeString(storage.resolve("b3.xlsx"), "raw");
        when(purgedSubjectPort.isUserPurged("user-1")).thenReturn(true);

        consumer.consume(payload("user-1", null, file));

        verify(processB3FileUseCase, never()).startProcessing(any());
        assertThat(file).doesNotExist();
    }

    @Test
    void shouldDiscardUploadAndDeleteRawFileWhenOnlyProfileWasPurged() throws Exception {
        Path file = Files.writeString(storage.resolve("b3.xlsx"), "raw");
        String profileId = UUID.randomUUID().toString();
        when(purgedSubjectPort.isUserPurged("user-1")).thenReturn(false);
        when(purgedSubjectPort.isProfilePurged(profileId)).thenReturn(true);

        consumer.consume(payload("user-1", profileId, file));

        verify(processB3FileUseCase, never()).startProcessing(any());
        assertThat(file).doesNotExist();
    }

    private String payload(String userId, String profileId, Path file) throws Exception {
        FileUploadedEvent event = FileUploadedEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .userId(userId)
                .profileId(profileId)
                .fileName("b3.xlsx")
                .storagePath(file.toString())
                .correlationId("corr-1")
                .version("v1")
                .build();
        return objectMapper.writeValueAsString(event);
    }
}
