package com.mnjlabs.sclad.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The office address: everybody reads it, only an admin changes it. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OfficeEmailTest {

    private static final String URL = "/api/v1/settings/office-email";

    @Autowired
    private MockMvc mvc;

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminChangesTheAddress() throws Exception {
        mvc.perform(get("/api/v1/settings")).andExpect(jsonPath("$.officeEmail").value("ablcl@ashdod-bonded.co.il"));
        mvc.perform(put(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"New@Example.com\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.officeEmail").value("new@example.com"));
        mvc.perform(put(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"nonsense\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "clerk1", roles = "CLERK")
    void clerkCannotChangeIt() throws Exception {
        mvc.perform(put(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"new@example.com\"}"))
                .andExpect(status().isForbidden());
    }
}
