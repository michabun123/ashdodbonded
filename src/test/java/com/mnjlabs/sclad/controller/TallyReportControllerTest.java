package com.mnjlabs.sclad.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.sclad.TestData;
import com.mnjlabs.sclad.dto.request.TallyReportRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Full stack (Flyway + JPA + H2 in PostgreSQL mode) through the REST API. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@org.springframework.security.test.context.support.WithMockUser(username = "clerk1", roles = "CLERK")
class TallyReportControllerTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    @Test
    void fullLifecycle() throws Exception {
        String body = mvc.perform(post("/api/v1/tally-reports").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(TestData.validRequest())))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.totalPackages").value(32))
                .andExpect(jsonPath("$.createdBy").value("clerk1"))
                .andExpect(jsonPath("$.lines[0].counts.length()").value(3))
                .andExpect(jsonPath("$.lines[0].packageType").value("CASE"))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(body).get("id").asLong();

        // update replaces line 2 by line 3 and edits line 1 in place (unique key must not break)
        TallyReportRequest update = TestData.request(TestData.validRequest().startTime(), TestData.validRequest().endTime(),
                "Yossi", List.of(TestData.line(1, 2, 2), TestData.line(3, 9)));
        mvc.perform(put("/api/v1/tally-reports/{id}", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPackages").value(13))
                .andExpect(jsonPath("$.lines[1].lineNo").value(3));

        mvc.perform(get("/api/v1/tally-reports").param("q", "MSKU"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].containerNumber").value("MSKU1234567"));
        mvc.perform(get("/api/v1/tally-reports"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/tally-reports/{id}/close", id).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        mvc.perform(put("/api/v1/tally-reports/{id}", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(update)))
                .andExpect(status().isConflict());
        mvc.perform(delete("/api/v1/tally-reports/{id}", id).with(csrf()))
                .andExpect(status().isConflict());

        // without a sheet tally it can be opened again, with its numbers, and changed
        mvc.perform(post("/api/v1/tally-reports/{id}/reopen", id).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.totalPackages").value(13));
        mvc.perform(put("/api/v1/tally-reports/{id}", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(update)))
                .andExpect(status().isOk());
    }

    @Test
    void validationErrorsAreReportedPerField() throws Exception {
        JsonNode req = json.valueToTree(TestData.validRequest());
        ((com.fasterxml.jackson.databind.node.ObjectNode) req).put("containerNumber", "");
        mvc.perform(post("/api/v1/tally-reports").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(req.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.containerNumber").exists());
    }

    @Test
    void unknownReportIs404() throws Exception {
        mvc.perform(get("/api/v1/tally-reports/{id}", 999_999)).andExpect(status().isNotFound());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "he, דוח טאלי 999999 לא נמצא",
            "en, Tally report 999999 not found",
            "ru, Отчёт 999999 не найден",
            "fr, דוח טאלי 999999 לא נמצא"   // unsupported language falls back to Hebrew
    })
    void errorsAreTranslatedByAcceptLanguage(String language, String expected) throws Exception {
        mvc.perform(get("/api/v1/tally-reports/{id}", 999_999).header("Accept-Language", language))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(expected))
                .andExpect(jsonPath("$.code").value("error.report.notFound"));
    }

    @Test
    void fieldValidationMessagesAreTranslated() throws Exception {
        JsonNode req = json.valueToTree(TestData.validRequest());
        ((com.fasterxml.jackson.databind.node.ObjectNode) req).put("containerNumber", "");
        mvc.perform(post("/api/v1/tally-reports").with(csrf()).header("Accept-Language", "ru")
                        .contentType(MediaType.APPLICATION_JSON).content(req.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Некоторые поля заполнены неверно"))
                .andExpect(jsonPath("$.errors.containerNumber").value("Обязательное поле"));
    }
}
