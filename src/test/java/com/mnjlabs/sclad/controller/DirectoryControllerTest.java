package com.mnjlabs.sclad.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.sclad.TestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Employees, job roles and package types through the REST API (Flyway seed + H2). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(username = "admin", roles = "ADMIN")
class DirectoryControllerTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper json;

    private String body(Object o) throws Exception {
        return json.writeValueAsString(o);
    }

    @Test
    void unknownApiPathIsNotFoundNotServerError() throws Exception {
        mvc.perform(get("/api/v1/no-such-thing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.notFound"));
    }

    @Test
    void seededRolesAndPackageTypesAreThere() throws Exception {
        mvc.perform(get("/api/v1/job-roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.name == 'מלגזן')].reportField").value("FORKLIFT_OPERATORS"))
                .andExpect(jsonPath("$[?(@.name == 'מלגזן')].icon").value("forklift"));
        mvc.perform(get("/api/v1/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.packageTypes[0].code").value("CASE"))
                .andExpect(jsonPath("$.packageTypes[1].code").value("CTN"))         // V6, sorted after CASE
                .andExpect(jsonPath("$.packageTypes[1].name").value("קרטון"))
                .andExpect(jsonPath("$.packageTypes[?(@.code == 'CRADLE')].name").value("עריסה"))   // V7
                .andExpect(jsonPath("$.packageTypes[1].nameEn").value("Carton"))                     // V8
                .andExpect(jsonPath("$.packageTypes[1].nameRu").value("Коробка"))
                .andExpect(jsonPath("$.maxPhotos").value(30));
    }

    @Test
    void employeeWithSeveralRolesCanBeAddedChangedAndDeleted() throws Exception {
        long forklift = createRole("מלגזן לילה", "FORKLIFT_OPERATORS");
        long worker = createRole("פועל חוץ", "WORKERS");

        String created = mvc.perform(post("/api/v1/employees").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("fullName", "  משה,  כהן ", "phone", "050-1234567", "roleIds", List.of(forklift, worker)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("משה כהן"))        // comma removed: names are joined with ", "
                .andExpect(jsonPath("$.roleIds.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).get("id").asLong();

        mvc.perform(post("/api/v1/employees").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("fullName", "משה כהן"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.employee.exists"));

        mvc.perform(put("/api/v1/employees/{id}", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("fullName", "משה כהן", "roleIds", List.of(worker), "active", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roleIds[0]").value(worker))
                .andExpect(jsonPath("$.active").value(false));

        // deleting a role keeps the employee and his other roles
        mvc.perform(delete("/api/v1/job-roles/{id}", forklift).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/employees"))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].roleIds[0]").value((int) worker));

        mvc.perform(delete("/api/v1/employees/{id}", id).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/employees/{id}", id).with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.employee.notFound"));
    }

    @Test
    void unknownRoleAndBadIconAreRejected() throws Exception {
        mvc.perform(post("/api/v1/employees").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("fullName", "Avi", "roleIds", List.of(99_999)))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("error.jobRole.notFound"));
        mvc.perform(post("/api/v1/job-roles").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("name", "X", "icon", "<script>"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.icon").exists());
    }

    @Test
    void packageTypeLifecycleAndInUseProtection() throws Exception {
        String created = mvc.perform(post("/api/v1/package-types").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("code", "drum", "name", "חבית", "nameEn", "Drum", "nameRu", "Бочка",
                                "icon", "propane_tank"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("DRUM"))
                .andExpect(jsonPath("$.nameEn").value("Drum"))
                .andExpect(jsonPath("$.nameRu").value("Бочка"))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(created).get("id").asLong();

        mvc.perform(post("/api/v1/package-types").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("code", "DRUM"))))
                .andExpect(status().isConflict());

        // a report line uses DRUM -> it can be deactivated, not deleted
        var req = TestData.request(TestData.validRequest().startTime(), TestData.validRequest().endTime(), "Yossi",
                List.of(new com.mnjlabs.sclad.dto.request.TallyLineRequest(1, "drum", "X", List.of(4), 1)));
        mvc.perform(post("/api/v1/tally-reports").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.lines[0].packageType").value("DRUM"));
        mvc.perform(delete("/api/v1/package-types/{id}", id).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.packageType.inUse"));

        mvc.perform(put("/api/v1/package-types/{id}", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("code", "IGNORED", "name", "חבית", "active", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("DRUM"))
                .andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/api/v1/settings"))
                .andExpect(jsonPath("$.packageTypes[?(@.code == 'DRUM')]").isEmpty());
    }

    @Test
    void clerksCanReadButNotChangeTheDirectory() throws Exception {
        var clerk = user("clerk1").roles("CLERK");
        mvc.perform(get("/api/v1/employees").with(clerk)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/job-roles").with(clerk)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/package-types").with(clerk)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/employees").with(clerk).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("fullName", "Hacker"))))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/package-types/1").with(clerk).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void everyUserCanAddAPersonToTheRoleOfAReportField() throws Exception {
        var clerk = user("clerk1").roles("CLERK");
        String path = "/api/v1/employees/from-report";
        String added = mvc.perform(post(path).with(clerk).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("fullName", " Igor,  Levin ", "reportField", "FORKLIFT_OPERATORS"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("Igor Levin"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.roleIds.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        long id = json.readTree(added).get("id").asLong();

        // the same person in another field: one employee with two roles, not two employees
        mvc.perform(post(path).with(clerk).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("fullName", "igor levin", "reportField", "WORKERS"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.roleIds.length()").value(2));

        // switched off by the admin: a clerk cannot bring the person back
        mvc.perform(put("/api/v1/employees/{id}", id).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("fullName", "Igor Levin", "active", false)))).andExpect(status().isOk());
        mvc.perform(post(path).with(clerk).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("fullName", "Igor Levin", "reportField", "WORKERS"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("error.employee.inactive"));

        for (Map<String, String> bad : List.of(Map.of("fullName", " ", "reportField", "WORKERS"), Map.of("fullName", "Avi"))) {
            mvc.perform(post(path).with(clerk).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body(bad)))
                    .andExpect(status().isBadRequest());
        }
    }

    private long createRole(String name, String field) throws Exception {
        String res = mvc.perform(post("/api/v1/job-roles").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(body(Map.of("name", name, "icon", "badge", "reportField", field))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }
}
