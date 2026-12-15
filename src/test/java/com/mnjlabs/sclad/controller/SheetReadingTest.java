package com.mnjlabs.sclad.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.sclad.dto.response.SheetDraft;
import com.mnjlabs.sclad.reader.SheetReadException;
import com.mnjlabs.sclad.reader.SheetReader;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Reading a sheet from files: several files, several formats, errors. The reading service itself is replaced. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(username = "clerk1", roles = "CLERK")
class SheetReadingTest {

    private static final String URL = "/api/v1/sheets/readings";
    private static final String CAGE_1 = "15d12366724d10a38e638f912ec304f530665c7cd3ad5055251115a151748b3f";
    private static final String CAGE_2 = "4914a478a6fafc8437655bdc53dbf26b041e00fa303ad958ff73cd22bc2095b0";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @MockitoBean
    private SheetReader reader;

    private static MockMultipartFile file(String name, byte[] data) {
        return new MockMultipartFile("file", name, null, data);
    }

    private static byte[] photo() throws Exception {
        return new ClassPathResource("demo/sheet-tally-page-1.jpg").getContentAsByteArray();
    }

    private static SheetDraft draft() {
        return new SheetDraft("MSCU1234567", "40", null, null, null, null, null, null, null, null, null, null, null, null, List.of());
    }

    private String start(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        String body = mvc.perform(request.with(csrf())).andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asText();
    }

    private String finished(String id) throws Exception {
        for (int i = 0; i < 100; i++) {
            String body = mvc.perform(get(URL + "/" + id)).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);
            if (!body.contains("\"READING\"")) {
                return body;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("The reading did not finish");
    }

    @Test
    void severalFilesOfDifferentFormatsAreReadTogether() throws Exception {
        when(reader.enabled()).thenReturn(true);
        when(reader.read(any())).thenReturn(draft());
        ByteArrayOutputStream excel = new ByteArrayOutputStream();
        try (XSSFWorkbook book = new XSSFWorkbook()) {
            book.createSheet().createRow(0).createCell(0).setCellValue("PIZZA OVEN");
            book.write(excel);
        }
        String id = start(multipart(URL).file(file("p.jpg", photo())).file(file("a.pdf", "%PDF-1.7 x".getBytes()))
                .file(file("b.xlsx", excel.toByteArray())).file(file("c.csv", "סוג;כמות".getBytes("windows-1255"))));
        assertThat(json.readTree(finished(id)).at("/sheet/containerNumber").asText()).isEqualTo("MSCU1234567");

        ArgumentCaptor<List<SheetReader.Page>> pages = ArgumentCaptor.captor();
        verify(reader).read(pages.capture());
        assertThat(pages.getValue()).extracting(SheetReader.Page::contentType)
                .containsExactly("image/jpeg", "application/pdf", "text/plain", "text/plain");
        assertThat(new String(pages.getValue().get(2).data(), StandardCharsets.UTF_8)).contains("PIZZA OVEN");
        assertThat(new String(pages.getValue().get(3).data(), StandardCharsets.UTF_8)).isEqualTo("סוג;כמות");
        mvc.perform(get(URL + "/" + id).with(user("somebody"))).andExpect(status().isNotFound());
    }

    @Test
    void theTwoSampleFilesNeedNoReadingService() throws Exception {
        when(reader.enabled()).thenReturn(false);
        String id = start(multipart(URL).file(file("cage2.jpg", photo())).file(file("cage1.jpg", photo()))
                .param("sha256", CAGE_2, CAGE_1));
        assertThat(json.readTree(finished(id)).at("/sheet/items").size()).isEqualTo(7);
        verify(reader, never()).read(any());
    }

    @Test
    void failuresAreToldInTheUsersLanguage() throws Exception {
        when(reader.enabled()).thenReturn(true);
        when(reader.read(any())).thenThrow(new SheetReadException("no", null));
        String id = start(multipart(URL).file(file("p.jpg", photo())));
        assertThat(json.readTree(finished(id)).get("status").asText()).isEqualTo("FAILED");
        mvc.perform(get(URL + "/" + id).header("Accept-Language", "ru"))
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("вручную")));
        mvc.perform(multipart(URL).file(file("x.exe", new byte[]{'M', 'Z', 0, 1, 2})).with(csrf()))
                .andExpect(status().isUnprocessableEntity());
        when(reader.enabled()).thenReturn(false);
        mvc.perform(multipart(URL).file(file("p.jpg", photo())).with(csrf())).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void samplePagesAreServedToEveryDevice() throws Exception {
        mvc.perform(get("/api/v1/sheets/samples/2")).andExpect(status().isOk()).andExpect(content().contentType("image/jpeg"));
        mvc.perform(get("/api/v1/sheets/samples/3")).andExpect(status().isNotFound());
    }
}
