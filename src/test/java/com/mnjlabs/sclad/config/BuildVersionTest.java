package com.mnjlabs.sclad.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The React build in {@code static/} must be complete and from one release: the page and the service worker carry the
 * same number, and every script and style of the page exists and is kept for offline use.
 */
class BuildVersionTest {

    @Test
    void pageAssetsAndServiceWorkerAreTheSameRelease() throws IOException {
        String page = read("static/index.html");
        String worker = read("static/sw.js");
        assertThat(find(worker, "const VERSION = '(v\\d+)-[0-9a-f]+';")).isEqualTo(find(page, "name=\"sclad-build\" content=\"(v\\d+)\""));

        List<String> assets = find(page, "\"(/assets/[^\"]+)\"");
        assertThat(assets).hasSizeGreaterThanOrEqualTo(2).allSatisfy(asset -> {
            assertThat(new ClassPathResource("static" + asset).exists()).as(asset).isTrue();
            assertThat(worker).contains("'" + asset + "'");
        });
    }

    private static String read(String path) throws IOException {
        return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
    }

    private static List<String> find(String text, String regex) {
        List<String> found = Pattern.compile(regex).matcher(text).results().map(m -> m.group(1)).toList();
        assertThat(found).as(regex).isNotEmpty();
        return found;
    }
}
