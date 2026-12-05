package com.smartmigrate.project;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import com.smartmigrate.validation.IsolatedCompiler;
import com.smartmigrate.project.Models.Build;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:workflow")
@AutoConfigureMockMvc
@TestExecutionListeners(listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS)
class WorkflowHttpTest {
    @TempDir static Path storage;
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) {
        registry.add("smartmigrate.storage", () -> storage.toString());
    }

    @Autowired MockMvc http;
    @Autowired ObjectMapper json;

    @TestConfiguration
    static class BuildFixture {
        @Bean @Primary IsolatedCompiler fixtureCompiler() {
            return new IsolatedCompiler("smartmigrate-compiler:local") {
                @Override public Build compile(Path project, String service) {
                    return new Build(service, "UNAVAILABLE", "Double de test du compilateur.");
                }
            };
        }
    }

    @Test void importsAnalyzesApprovesGeneratesReportsAndExports() throws Exception {
        var added = http.perform(multipart("/api/projects/upload")
                .file(new MockMultipartFile("file", "postal.zip", "application/zip", archive())))
                .andExpect(status().isCreated()).andReturn();
        String path = "/api/projects/" + json.readTree(added.getResponse().getContentAsString()).get("id").asText();
        http.perform(post(path + "/analyze")).andExpect(status().isOk());
        http.perform(post(path + "/decomposition")).andExpect(status().isOk());
        http.perform(post(path + "/transform")).andExpect(status().isConflict());
        http.perform(post(path + "/decomposition/validate")).andExpect(jsonPath("$.approved").value(true));
        http.perform(post(path + "/transform")).andExpect(status().isAccepted());
        waitFor(path, "GENERATED");
        http.perform(post(path + "/validate")).andExpect(status().isAccepted());
        waitFor(path, "VALIDATED");
        http.perform(get(path + "/report")).andExpect(jsonPath("$.builds.length()").value(2))
                .andExpect(jsonPath("$.builds[0].status").value("UNAVAILABLE"));
        var result = http.perform(get(path + "/download")).andExpect(request().asyncStarted()).andReturn();
        var download = http.perform(asyncDispatch(result)).andExpect(status().isOk()).andReturn();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(download.getResponse().getContentAsByteArray()))) {
            var names = new java.util.ArrayList<String>();
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) names.add(entry.getName());
            assertThat(names).contains("rapport-migration.json", "services/billing-service/pom.xml", "services/shipment-service/pom.xml");
        }
    }

    private void waitFor(String path, String expected) throws Exception {
        for (int i = 0; i < 100; i++) {
            var result = http.perform(get(path + "/transformation")).andExpect(status().isOk()).andReturn();
            if (json.readTree(result.getResponse().getContentAsString()).get("status").asText().equals(expected)) return;
            Thread.sleep(50);
        }
        fail("État non atteint: " + expected);
    }

    private byte[] archive() throws IOException {
        Path demo = Path.of("..", "demo", "smart-postal-demo");
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes); var files = Files.walk(demo)) {
            for (var file : files.filter(Files::isRegularFile).filter(p -> !p.startsWith(demo.resolve("target"))).toList()) {
                zip.putNextEntry(new ZipEntry(demo.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, zip);
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
}
