package com.mnjlabs.sclad.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.sclad.dto.response.ItemRecognition;
import com.mnjlabs.sclad.dto.response.ItemRecognition.Confidence;
import com.mnjlabs.sclad.dto.response.ItemRecognition.Match;
import com.mnjlabs.sclad.reader.SheetReadException;
import com.mnjlabs.sclad.reader.SheetReader;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** "Which item is this?" by photo. The reading service itself is replaced. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(username = "clerk1", roles = "CLERK")
class ItemRecognitionTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;
    @MockitoBean
    private SheetReader reader;
    private long sheetId;

    @BeforeEach
    void sampleSheet() throws Exception {
        when(reader.enabled()).thenReturn(true);
        sheetId = json.readTree(mvc.perform(post("/api/v1/sheets/demo").with(csrf())).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).at("/sheet/id").asLong();
    }

    private ResultActions recognize(long sheet, byte[] photo) throws Exception {
        return mvc.perform(multipart("/api/v1/sheets/" + sheet + "/recognitions")
                .file(new MockMultipartFile("file", "p.jpg", null, photo)).header("Accept-Language", "ru").with(csrf()));
    }

    private static byte[] photo() throws Exception {
        return new ClassPathResource("demo/sheet-tally-page-1.jpg").getContentAsByteArray();
    }

    @Test
    void thePhotoIsComparedWithTheItemsOfThisSheet() throws Exception {
        when(reader.recognize(any(), any(), any())).thenReturn(new ItemRecognition("KIROSKAY",
                List.of(new Match(2, Confidence.HIGH, "marks"), new Match(5, Confidence.LOW, "shape"))));
        recognize(sheetId, photo()).andExpect(status().isOk()).andExpect(jsonPath("$.seen").value("KIROSKAY"))
                .andExpect(jsonPath("$.matches[*].lineNo").value(Matchers.contains(2, 5)))
                .andExpect(jsonPath("$.matches[0].confidence").value("HIGH"));

        ArgumentCaptor<List<SheetReader.Candidate>> items = ArgumentCaptor.captor();
        verify(reader).recognize(any(), items.capture(), eq(Locale.of("ru")));
        assertThat(items.getValue()).hasSize(7).extracting(SheetReader.Candidate::goods).contains("STC; PIZZA OVEN");
    }

    @Test
    void linesThatDoNotExistAndRepeatedOnesAreDropped() throws Exception {
        when(reader.recognize(any(), any(), any())).thenReturn(new ItemRecognition("", List.of(
                new Match(99, Confidence.HIGH, ""), new Match(1, Confidence.LOW, ""), new Match(1, Confidence.LOW, ""),
                new Match(2, Confidence.LOW, ""), new Match(3, Confidence.LOW, ""), new Match(4, Confidence.LOW, ""))));
        recognize(sheetId, photo()).andExpect(jsonPath("$.matches[*].lineNo").value(Matchers.contains(1, 2, 3)));
    }

    @Test
    void failuresAreToldInTheUsersLanguage() throws Exception {
        when(reader.recognize(any(), any(), any())).thenThrow(new SheetReadException("no", null));
        recognize(sheetId, photo()).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("вручную")));
    }

    @Test
    void onlyPhotosOfKnownSheetsReachTheService() throws Exception {
        recognize(sheetId, "%PDF-1.7 x".getBytes()).andExpect(status().isUnprocessableEntity());
        recognize(999_999, photo()).andExpect(status().isNotFound());
        when(reader.enabled()).thenReturn(false);
        recognize(sheetId, photo()).andExpect(status().isUnprocessableEntity());
        mvc.perform(multipart("/api/v1/sheets/" + sheetId + "/recognitions").file(new MockMultipartFile("file", photo()))
                .with(anonymous()).with(csrf())).andExpect(status().isUnauthorized());
        verify(reader, never()).recognize(any(), any(), any());
    }
}
