package com.mnjlabs.sclad.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithAnonymousUser;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Loading a sheet fills the report; counting in the report moves the sheet; both are deleted together. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(username = "clerk1", roles = "CLERK")
class SheetTallyControllerTest {

    private static final String REPORTS = "/api/v1/tally-reports";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    @Test
    void demoSheetFillsTheReport() throws Exception {
        mvc.perform(post("/api/v1/sheets/demo").with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.containerNumber").value("MSNU-533852/0"))
                .andExpect(jsonPath("$.vesselName").value("MSC ATHENS / 643"))
                .andExpect(jsonPath("$.containerSize").value("40'"))
                .andExpect(jsonPath("$.seal1").value("HOL009275"))
                .andExpect(jsonPath("$.manifest").value("268367"))
                .andExpect(jsonPath("$.customer").value("AVI-RAM"))
                .andExpect(jsonPath("$.startTime").isEmpty())
                .andExpect(jsonPath("$.lines.length()").value(7))
                .andExpect(jsonPath("$.lines[1].marks").value(startsWith("KIROSKAY")))
                .andExpect(jsonPath("$.sheet.items.length()").value(7))
                .andExpect(jsonPath("$.sheet.items[4].declared").value(9))
                .andExpect(jsonPath("$.sheet.items[4].actual").value(0));
    }

    @Test
    void countingInTheReportMovesTheSheet() throws Exception {
        JsonNode created = demo();
        long id = created.get("id").asLong();
        ObjectNode body = editable(created);
        ((ObjectNode) body.get("lines").get(0)).putArray("counts").add(1).add(2);        // item 1: 3 of 3
        ((ObjectNode) body.get("lines").get(4)).putArray("counts").add(4);               // item 5: 4 of 9

        mvc.perform(put(REPORTS + "/{id}", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sheet.items[0].actual").value(3))
                .andExpect(jsonPath("$.sheet.items[4].actual").value(4));
        String list = mvc.perform(get(REPORTS).param("q", "msnu-533852").param("size", "100"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode mine = null;
        for (JsonNode r : json.readTree(list).get("content")) {
            if (r.get("id").asLong() == id) mine = r.get("sheet");
        }
        org.assertj.core.api.Assertions.assertThat(mine).isEqualTo(
                json.readTree("{\"items\":7,\"completedItems\":0,\"declared\":27,\"actual\":7}"));      // counted, not approved yet
    }

    @Test
    void anItemIsCompletedByItsApprovalAndOnlyWhileTheCountIsRight() throws Exception {
        JsonNode created = demo();
        long id = created.get("id").asLong();
        ObjectNode body = editable(created);
        ObjectNode first = (ObjectNode) body.get("lines").get(0), second = (ObjectNode) body.get("lines").get(1);
        first.put("approved", true).put("labelsPrinted", 3).put("note", " stands at gate 4 ").putArray("counts").add(3);      // 3 of 3
        second.put("approved", true).put("labelsPrinted", 3).putArray("counts").add(3);                                       // 3 of 4: refused
        JsonNode saved = save(id, body);
        org.assertj.core.api.Assertions.assertThat(saved.get("lines").get(0).get("approved").asBoolean()).isTrue();
        org.assertj.core.api.Assertions.assertThat(saved.get("lines").get(0).get("approvedBy").asText()).isEqualTo("clerk1");
        org.assertj.core.api.Assertions.assertThat(saved.get("lines").get(0).get("note").asText()).isEqualTo("stands at gate 4");
        org.assertj.core.api.Assertions.assertThat(saved.get("lines").get(1).get("approved").asBoolean()).isFalse();
        mvc.perform(get(REPORTS).param("q", "msnu-533852").param("size", "100"))
                .andExpect(jsonPath("$.content[?(@.id == " + id + ")].sheet.completedItems").value(1));

        first.putArray("counts").add(2);                                  // changed afterwards
        saved = save(id, body);
        org.assertj.core.api.Assertions.assertThat(saved.get("lines").get(0).get("approved").asBoolean()).isFalse();
        org.assertj.core.api.Assertions.assertThat(saved.get("lines").get(0).get("approvedBy").isNull()).isTrue();
    }

    @Test
    void anItemWithARecordedProblemIsNeverApproved() throws Exception {
        JsonNode created = demo();
        long id = created.get("id").asLong();
        ObjectNode body = editable(created);
        ObjectNode first = (ObjectNode) body.get("lines").get(0);
        first.put("issue", true).put("approved", true).put("labelsPrinted", 3).put("note", "two boxes are wet").putArray("counts").add(3);   // 3 of 3
        JsonNode line = save(id, body).get("lines").get(0);
        org.assertj.core.api.Assertions.assertThat(line.get("issue").asBoolean()).isTrue();
        org.assertj.core.api.Assertions.assertThat(line.get("approved").asBoolean()).isFalse();

        first.put("issue", false);                                        // solved: now it can be approved
        line = save(id, body).get("lines").get(0);
        org.assertj.core.api.Assertions.assertThat(line.get("issue").asBoolean()).isFalse();
        org.assertj.core.api.Assertions.assertThat(line.get("approved").asBoolean()).isTrue();
    }

    @Test
    void approvalNeedsLabelsForExactlyTheCountedPackages() throws Exception {
        JsonNode created = demo();
        long id = created.get("id").asLong();
        ObjectNode body = editable(created);
        ObjectNode first = (ObjectNode) body.get("lines").get(0);
        first.put("approved", true).putArray("counts").add(3);                          // 3 of 3, nothing printed
        org.assertj.core.api.Assertions.assertThat(save(id, body).get("lines").get(0).get("approved").asBoolean()).isFalse();
        first.put("labelsPrinted", 2);
        org.assertj.core.api.Assertions.assertThat(save(id, body).get("lines").get(0).get("approved").asBoolean()).isFalse();
        first.put("labelsPrinted", 3);
        org.assertj.core.api.Assertions.assertThat(save(id, body).get("lines").get(0).get("approved").asBoolean()).isTrue();
        first.remove("labelsPrinted");                                                  // an app opened before the release
        org.assertj.core.api.Assertions.assertThat(save(id, body).get("lines").get(0).get("approved").asBoolean()).isTrue();
    }

    @Test
    void partiallyDoneNeedsANoteAndLabelsAndCountsAsFinished() throws Exception {
        JsonNode created = demo();
        long id = created.get("id").asLong();
        ObjectNode body = editable(created);
        ObjectNode second = (ObjectNode) body.get("lines").get(1);
        second.put("partial", true).put("labelsPrinted", 3).putArray("counts").add(3);  // 3 of 4, no note
        org.assertj.core.api.Assertions.assertThat(save(id, body).get("lines").get(1).get("partial").asBoolean()).isFalse();
        second.put("note", "one did not arrive");
        JsonNode line = save(id, body).get("lines").get(1);
        org.assertj.core.api.Assertions.assertThat(line.get("partial").asBoolean()).isTrue();
        org.assertj.core.api.Assertions.assertThat(line.get("approvedBy").asText()).isEqualTo("clerk1");
        mvc.perform(get(REPORTS).param("q", "msnu-533852").param("size", "100"))
                .andExpect(jsonPath("$.content[?(@.id == " + id + ")].sheet.completedItems").value(1));
        second.put("labelsPrinted", 4).putArray("counts").add(4);                       // complete: not partial any more
        org.assertj.core.api.Assertions.assertThat(save(id, body).get("lines").get(1).get("partial").asBoolean()).isFalse();
    }

    @Test
    void aSheetTallyIsNotOpenedAgain() throws Exception {
        mvc.perform(post(REPORTS + "/{id}/reopen", demo().get("id").asLong()).with(csrf()))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("error.reopen.sheet"));
    }

    private JsonNode save(long id, ObjectNode body) throws Exception {
        return json.readTree(mvc.perform(put(REPORTS + "/{id}", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void originalPagesAreStoredAndServed() throws Exception {
        long sheet = demo().get("sheet").get("id").asLong();
        String docs = mvc.perform(get("/api/v1/sheets/{id}/documents", sheet))
                .andExpect(jsonPath("$.length()").value(2)).andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/v1/sheets/{id}/documents/{d}", sheet, json.readTree(docs).get(0).get("id").asLong()))
                .andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));

        mvc.perform(multipart("/api/v1/sheets/{id}/documents", sheet)
                        .file(new MockMultipartFile("file", "../גיליון.pdf", "x/y", "%PDF-1.4 test".getBytes())).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.fileName").value(".._גיליון.pdf"));
        mvc.perform(multipart("/api/v1/sheets/{id}/documents", sheet)
                        .file(new MockMultipartFile("file", "a.pdf", "application/pdf", new byte[]{77, 90, 0, 3})).with(csrf()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("error.sheet.documentType"));
    }

    @Test
    void deletingTheReportDeletesTheSheet() throws Exception {
        JsonNode created = demo();
        mvc.perform(delete(REPORTS + "/{id}", created.get("id").asLong()).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/sheets/{id}/documents", created.get("sheet").get("id").asLong()))
                .andExpect(status().isNotFound());
    }

    @Test
    void invalidSheetsAreRejected() throws Exception {
        for (String bad : new String[]{
                "{\"containerNumber\":\"MSCU1234567\",\"items\":[]}",
                "{\"containerNumber\":\" \",\"items\":[{\"declared\":1}]}",
                "{\"containerNumber\":\"MSCU1234567\",\"items\":[{\"declared\":0}]}"}) {
            mvc.perform(post("/api/v1/sheets").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(bad))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void smallestSheetStillGivesEveryItemAReportLine() throws Exception {
        mvc.perform(post("/api/v1/sheets").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"containerNumber\":\"mscu1234567\",\"items\":[{\"declared\":5},{\"declared\":2,\"goods\":\"CHAIRS\"}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.containerNumber").value("MSCU1234567"))
                .andExpect(jsonPath("$.lines[0].marks").value("#1"))
                .andExpect(jsonPath("$.lines[1].marks").value("CHAIRS"));
    }

    @Test
    @WithAnonymousUser
    void needsSignIn() throws Exception {
        mvc.perform(post("/api/v1/sheets/demo").with(csrf())).andExpect(status().isUnauthorized());
    }

    /** The paper form is one page, also with the long marks a sheet brings. */
    @Test
    void prefilledReportPrintsOnOnePage() throws Exception {
        byte[] pdf = mvc.perform(get(REPORTS + "/{id}/export", demo().get("id").asLong()).header("Accept-Language", "he"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (com.lowagie.text.pdf.PdfReader reader = new com.lowagie.text.pdf.PdfReader(pdf)) {
            org.assertj.core.api.Assertions.assertThat(reader.getNumberOfPages()).isEqualTo(1);
        }
    }

    private JsonNode demo() throws Exception {
        return json.readTree(mvc.perform(post("/api/v1/sheets/demo").with(csrf())).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private static ObjectNode editable(JsonNode report) {
        return ((ObjectNode) report.deepCopy()).without(java.util.List.of("sheet"));
    }
}
