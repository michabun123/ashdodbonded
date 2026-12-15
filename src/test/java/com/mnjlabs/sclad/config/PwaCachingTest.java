package com.mnjlabs.sclad.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regression: the container image dates every file 1970-01-01, so a "modified since?" check always said 304 and
 * phones kept an old page with new scripts. The shell is now validated by a hash of its content.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PwaCachingTest {

    private static final String EPOCH = "Thu, 01 Jan 1970 00:00:01 GMT";

    @Autowired
    private MockMvc mvc;

    @Test
    void pageIsNotTreatedAsUnchangedByDate() throws Exception {
        String etag = mvc.perform(get("/index.html").header("If-Modified-Since", EPOCH))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Last-Modified"))
                .andExpect(header().string("Cache-Control", "no-cache"))
                .andExpect(header().exists("ETag"))
                .andReturn().getResponse().getHeader("ETag");

        // same content -> 304, a different (older) version's tag -> the full page
        mvc.perform(get("/index.html").header("If-None-Match", etag)).andExpect(status().isNotModified());
        mvc.perform(get("/index.html").header("If-None-Match", "\"0older\"")).andExpect(status().isOk());
    }

    @Test
    void serviceWorkerAndScriptsAreRevalidatedByContent() throws Exception {
        for (String path : new String[]{"/sw.js", "/theme-init.js"}) {
            var res = mvc.perform(get(path).header("If-Modified-Since", EPOCH))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist("Last-Modified"))
                    .andReturn().getResponse();
            assertThat(res.getHeader("ETag")).as(path).isNotBlank();
        }
    }
}
