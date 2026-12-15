package com.mnjlabs.sclad.reader;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** {@code sheet-reader.*}: where Claude is reached. {@code off} hides the automatic reading; typing always works. */
@ConfigurationProperties("sheet-reader")
public record SheetReaderProperties(
        @DefaultValue("off") Provider provider,
        @DefaultValue("claude-opus-5-5") String model,
        String apiKey) {

    public enum Provider { OFF, API, BEDROCK }
}
