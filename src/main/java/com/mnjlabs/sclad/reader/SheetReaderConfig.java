package com.mnjlabs.sclad.reader;

import com.anthropic.bedrock.backends.BedrockMantleBackend;
import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.sclad.dto.response.ItemRecognition;
import com.mnjlabs.sclad.dto.response.SheetDraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

@Configuration
@EnableConfigurationProperties(SheetReaderProperties.class)
public class SheetReaderConfig {

    private static final Logger log = LoggerFactory.getLogger(SheetReaderConfig.class);
    /** Below the 180 s the page waits. One retry at most, so a clerk is never left waiting for many minutes. */
    private static final Duration TIMEOUT = Duration.ofSeconds(85);

    @Bean
    public SheetReader sheetReader(SheetReaderProperties p, ObjectMapper json) {
        boolean noKey = p.apiKey() == null || p.apiKey().isBlank();
        if (p.provider() == SheetReaderProperties.Provider.OFF || p.provider() == SheetReaderProperties.Provider.API && noKey) {
            log.info("Automatic sheet reading: off");
            return new Off();
        }
        AnthropicOkHttpClient.Builder b = AnthropicOkHttpClient.builder().timeout(TIMEOUT).maxRetries(1);
        boolean bedrock = p.provider() == SheetReaderProperties.Provider.BEDROCK;
        AnthropicClient client = bedrock ? b.backend(BedrockMantleBackend.fromEnv()).build() : b.apiKey(p.apiKey().strip()).build();
        String model = bedrock && !p.model().startsWith("anthropic.") ? "anthropic." + p.model() : p.model();
        log.info("Automatic sheet reading: on ({}, {})", p.provider(), model);
        return new ClaudeSheetReader(client, model, json);
    }

    private static final class Off implements SheetReader {
        @Override
        public boolean enabled() {
            return false;
        }

        @Override
        public SheetDraft read(List<Page> pages) {
            throw new SheetReadException("Automatic reading is switched off", null);
        }

        @Override
        public ItemRecognition recognize(Page photo, List<Candidate> items, Locale locale) {
            throw new SheetReadException("Automatic reading is switched off", null);
        }
    }
}
