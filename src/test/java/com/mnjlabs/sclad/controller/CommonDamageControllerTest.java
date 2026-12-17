package com.mnjlabs.sclad.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The list of common damage remarks through the REST API. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@WithMockUser(username = "admin", roles = "ADMIN")
class CommonDamageControllerTest {

    private static final String URL = "/api/v1/common-damages";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, Map<String, ?> body) throws Exception {
        return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private long create(String text) throws Exception {
        return json.readTree(mvc.perform(body(post(URL), Map.of("text", text))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    @Test
    void theAdminKeepsTheList() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isOk()).andExpect(jsonPath("$[0].text").value("קרטון קרוע"));
        long id = create("  Torn,  wet box ");
        mvc.perform(get(URL)).andExpect(jsonPath("$[-1].text").value("Torn wet box"));        // last, spaces and commas tidied
        mvc.perform(body(post(URL), Map.of("text", "torn wet BOX"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.damage.exists"));
        mvc.perform(body(put(URL + "/{id}", id), Map.of("text", "Torn box", "sortOrder", 5, "active", false)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mvc.perform(get(URL)).andExpect(jsonPath("$[0].text").value("Torn box"));
        mvc.perform(delete(URL + "/{id}", id).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(URL)).andExpect(jsonPath("$[*].id", not(hasItem((int) id))));
        mvc.perform(delete(URL + "/{id}", id).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void everyoneCanAddFromAReportButNothingElse() throws Exception {
        var clerk = user("clerk1").roles("CLERK");
        long id = json.readTree(mvc.perform(body(post(URL + "/from-report").with(clerk), Map.of("text", "Broken corner")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(body(post(URL + "/from-report").with(clerk), Map.of("text", "broken corner")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(id));       // the same one, no twin
        mvc.perform(body(post(URL).with(clerk), Map.of("text", "X"))).andExpect(status().isForbidden());
        mvc.perform(body(put(URL + "/{id}", id).with(clerk), Map.of("text", "X"))).andExpect(status().isForbidden());
        mvc.perform(delete(URL + "/{id}", id).with(clerk).with(csrf())).andExpect(status().isForbidden());
    }

    @Test
    void everyRemarkHasATextPerLanguage() throws Exception {
        mvc.perform(get(URL)).andExpect(jsonPath("$[0].textEn").value("Torn carton")).andExpect(jsonPath("$[0].textRu").value("Коробка порвана"));
        long first = json.readTree(mvc.perform(get(URL)).andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();
        mvc.perform(body(post(URL + "/from-report"), Map.of("text", "torn CARTON", "lang", "en")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(first));   // known in another language: no twin
        mvc.perform(body(post(URL), Map.of("text", "משהו", "textRu", "коробка порвана"))).andExpect(status().isConflict());
        mvc.perform(body(post(URL + "/from-report"), Map.of("text", "Bent corner", "lang", "en"))).andExpect(status().isCreated())
                .andExpect(jsonPath("$.textEn").value("Bent corner")).andExpect(jsonPath("$.textRu").isEmpty());
        mvc.perform(body(put(URL + "/{id}", first), Map.of("text", "קרטון קרוע", "textEn", " Torn,  box ", "textRu", " ")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.textEn").value("Torn box")).andExpect(jsonPath("$.textRu").isEmpty());
        mvc.perform(body(post(URL + "/from-report"), Map.of("text", "X", "lang", "fr"))).andExpect(status().isBadRequest());
    }

    @Test
    void aSwitchedOffRemarkStaysOffAndAnEmptyOneIsRejected() throws Exception {
        long id = create("Old scratch");
        mvc.perform(body(put(URL + "/{id}", id), Map.of("text", "Old scratch", "active", false))).andExpect(status().isOk());
        mvc.perform(body(post(URL + "/from-report"), Map.of("text", "old scratch"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.damage.inactive"));
        mvc.perform(body(post(URL + "/from-report"), Map.of("text", " "))).andExpect(status().isBadRequest());
        mvc.perform(body(post(URL + "/from-report"), Map.of("text", ", ,"))).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("error.damage.text"));
    }
}
