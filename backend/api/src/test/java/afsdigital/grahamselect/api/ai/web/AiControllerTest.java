package afsdigital.grahamselect.api.ai.web;

import afsdigital.grahamselect.api.ai.application.AiDiagnosticService;
import afsdigital.grahamselect.api.common.web.GlobalExceptionHandler;
import afsdigital.grahamselect.common.ai.application.dto.AiDiagnosticResponseDto;
import afsdigital.grahamselect.common.ai.application.dto.AiLocalMetricsDto;
import afsdigital.grahamselect.common.ai.application.service.exceptions.AiDiagnosticNotFoundException;
import afsdigital.grahamselect.common.ai.application.service.exceptions.AiRateLimitExceededException;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticBlocks;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticCacheEntry;
import afsdigital.grahamselect.common.ai.domain.model.AiDiagnosticSource;
import afsdigital.grahamselect.common.ai.domain.model.AiFeedbackRating;
import afsdigital.grahamselect.common.ai.domain.model.AiUsageStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AiControllerTest {

    private static final Long USER_ID = 10L;

    private AiDiagnosticService service;
    private MockMvc mockMvc;
    private UsernamePasswordAuthenticationToken auth;

    @BeforeEach
    void setUp() {
        service = mock(AiDiagnosticService.class);
        ObjectMapper objectMapper = Jackson2ObjectMapperBuilder.json().build();
        mockMvc = MockMvcBuilders.standaloneSetup(new AiController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
                .build();
        auth = new UsernamePasswordAuthenticationToken(String.valueOf(USER_ID), null, List.of());
    }

    @Test
    void getShouldReturn200WithCachedDiagnostic() throws Exception {
        when(service.getCachedDiagnostic(USER_ID)).thenReturn(Optional.of(llmDto(42L, true)));

        mockMvc.perform(get("/api/v1/ai/diagnostic").principal(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diagnosticId").value(42))
                .andExpect(jsonPath("$.source").value("LLM"))
                .andExpect(jsonPath("$.isCached").value(true))
                .andExpect(jsonPath("$.isFreeTier").value(false))
                .andExpect(jsonPath("$.blocks.resumoExecutivo").value("Resumo."))
                .andExpect(jsonPath("$.localMetrics.totalNetWorthBrl").value(420000.00))
                .andExpect(jsonPath("$.localMetrics.zeroSales").value(true))
                .andExpect(jsonPath("$.usage.dailyCallsUsed").value(1))
                .andExpect(jsonPath("$.usage.dailyLimit").value(5));
    }

    @Test
    void getShouldReturn204OnCacheMiss() throws Exception {
        when(service.getCachedDiagnostic(USER_ID)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/ai/diagnostic").principal(auth))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    void getShouldReturn401WithoutNumericPrincipal() throws Exception {
        mockMvc.perform(get("/api/v1/ai/diagnostic"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/ai/diagnostic")
                        .principal(new UsernamePasswordAuthenticationToken("google-sub", null, List.of())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void postShouldReturn200WithDeterministicFallback() throws Exception {
        AiDiagnosticResponseDto fallback = new AiDiagnosticResponseDto(
                null, AiDiagnosticSource.DETERMINISTIC_FALLBACK, false, false, blocks(), metrics(), usage(1), null,
                OffsetDateTime.of(2026, 11, 29, 12, 0, 0, 0, ZoneOffset.UTC)
        );
        when(service.generateDiagnostic(USER_ID)).thenReturn(fallback);

        mockMvc.perform(post("/api/v1/ai/diagnostic").principal(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("DETERMINISTIC_FALLBACK"))
                .andExpect(jsonPath("$.diagnosticId").doesNotExist())
                .andExpect(jsonPath("$.isCached").value(false));
    }

    @Test
    void postShouldReturn200FreeTierPayload() throws Exception {
        AiDiagnosticResponseDto free = new AiDiagnosticResponseDto(
                null, AiDiagnosticSource.DETERMINISTIC_FALLBACK, false, true,
                new AiDiagnosticBlocks("Resumo determinístico.", null, null, null), metrics(), null, null,
                OffsetDateTime.of(2026, 11, 29, 12, 0, 0, 0, ZoneOffset.UTC)
        );
        when(service.generateDiagnostic(USER_ID)).thenReturn(free);

        mockMvc.perform(post("/api/v1/ai/diagnostic").principal(auth))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isFreeTier").value(true))
                .andExpect(jsonPath("$.blocks.resumoExecutivo").value("Resumo determinístico."))
                .andExpect(jsonPath("$.blocks.pontosFortes").doesNotExist());
    }

    @Test
    void postShouldReturn429ProblemDetailWithLatestDiagnosticDto() throws Exception {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        AiDiagnosticCacheEntry latest = new AiDiagnosticCacheEntry(
                77L, USER_ID, "hash", "gemini-2.5-flash", "kerno-ai-v1", "{}", now.minusHours(2), now.plusHours(22)
        );
        when(service.generateDiagnostic(USER_ID))
                .thenThrow(new AiRateLimitExceededException("Limite atingido", latest, 5, 5, 9, 30));
        when(service.toCachedResponse(eq(latest), any())).thenReturn(Optional.of(llmDto(77L, true)));

        mockMvc.perform(post("/api/v1/ai/diagnostic").principal(auth))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.title").value("AI Rate Limit Exceeded"))
                .andExpect(jsonPath("$.dailyCallsUsed").value(5))
                .andExpect(jsonPath("$.dailyLimit").value(5))
                .andExpect(jsonPath("$.latestDiagnostic.diagnosticId").value(77))
                .andExpect(jsonPath("$.latestDiagnostic.isCached").value(true))
                .andExpect(jsonPath("$.latestDiagnostic.userId").doesNotExist());
    }

    @Test
    void feedbackShouldReturn200ForValidOwnedDiagnostic() throws Exception {
        mockMvc.perform(post("/api/v1/ai/diagnostic/feedback")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"diagnosticId\":10,\"rating\":\"USEFUL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.diagnosticId").value(10))
                .andExpect(jsonPath("$.feedbackRating").value("USEFUL"));

        verify(service).submitFeedback(USER_ID, 10L, AiFeedbackRating.USEFUL);
    }

    @Test
    void feedbackShouldReturn400ForInvalidRating() throws Exception {
        mockMvc.perform(post("/api/v1/ai/diagnostic/feedback")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"diagnosticId\":10,\"rating\":\"MAYBE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verify(service, never()).submitFeedback(any(), any(), any());
    }

    @Test
    void feedbackShouldReturn400WhenDiagnosticIdMissing() throws Exception {
        mockMvc.perform(post("/api/v1/ai/diagnostic/feedback")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":\"USEFUL\"}"))
                .andExpect(status().isBadRequest());

        verify(service, never()).submitFeedback(any(), any(), any());
    }

    @Test
    void feedbackShouldReturn404WhenDiagnosticNotOwned() throws Exception {
        doThrow(new AiDiagnosticNotFoundException("not found"))
                .when(service).submitFeedback(USER_ID, 999L, AiFeedbackRating.NOT_USEFUL);

        mockMvc.perform(post("/api/v1/ai/diagnostic/feedback")
                        .principal(auth)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"diagnosticId\":999,\"rating\":\"NOT_USEFUL\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    private static AiDiagnosticResponseDto llmDto(Long id, boolean cached) {
        return new AiDiagnosticResponseDto(
                id, AiDiagnosticSource.LLM, cached, false, blocks(), metrics(), usage(1), null,
                OffsetDateTime.of(2026, 11, 29, 12, 0, 0, 0, ZoneOffset.UTC)
        );
    }

    private static AiDiagnosticBlocks blocks() {
        return new AiDiagnosticBlocks("Resumo.", "Fortes.", "Alertas.", "Racional.");
    }

    private static AiLocalMetricsDto metrics() {
        return new AiLocalMetricsDto(
                new BigDecimal("420000.00"), 18, new BigDecimal("8.1"), new BigDecimal("46200.00"), true
        );
    }

    private static AiUsageStatus usage(int used) {
        return new AiUsageStatus(used, 5, used, 30, LocalDate.of(2026, 11, 29));
    }
}
