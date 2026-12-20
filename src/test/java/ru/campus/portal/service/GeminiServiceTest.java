package ru.campus.portal.service;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class GeminiServiceTest {
    @Test void handlesTextRateLimitsAndProviderBlocks() {
        var builder = RestClient.builder().baseUrl("https://generativelanguage.googleapis.com")
                .defaultHeader("x-goog-api-key", "test-only");
        var server = MockRestServiceServer.bindTo(builder).build();
        var gemini = new GeminiService(builder.build(), true, "gemini-3.5-flash-lite");
        var url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent";
        server.expect(requestTo(url)).andExpect(header("x-goog-api-key","test-only"))
                .andExpect(content().json("{\"contents\":[{\"role\":\"user\",\"parts\":[{\"text\":\"Explain loops\"}]}]}"))
                .andRespond(withSuccess("{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"text\":\"A loop repeats.\"}]}}]}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(url)).andRespond(withSuccess("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withSuccess("{}",MediaType.APPLICATION_JSON));
        server.expect(requestTo(url)).andRespond(withException(new java.net.http.HttpTimeoutException("test timeout")));
        assertThat(gemini.answer(List.of(),"Explain loops").text()).isEqualTo("A loop repeats.");
        assertThat(gemini.answer(List.of(),"Explain loops").status()).isEqualTo(GeminiService.Status.UNAVAILABLE);
        assertThat(gemini.answer(List.of(),"Explain loops").status()).isEqualTo(GeminiService.Status.BLOCKED);
        assertThat(gemini.answer(List.of(),"Explain loops").status()).isEqualTo(GeminiService.Status.UNAVAILABLE);
        assertThat(gemini.answer(List.of(),"Explain loops").status()).isEqualTo(GeminiService.Status.UNAVAILABLE);
        server.verify();
    }
}
