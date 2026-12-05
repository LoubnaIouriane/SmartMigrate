package com.smartmigrate.ingestion;

import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.Map;
import java.util.zip.*;
import static org.assertj.core.api.Assertions.*;

class ImporterTest {
    @TempDir Path temp;
    private final Importer importer = new Importer();
    private static final String POM = """
            <project><parent><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-parent</artifactId></parent></project>
            """;

    @Test void extractsWrappedMavenProject() throws IOException {
        var root = importer.zip(zip(Map.of("demo/pom.xml", POM, "demo/src/main/java/Test.java", "class Test {}")), temp);
        assertThat(root.resolve("pom.xml")).hasContent(POM.strip());
    }

    @Test void rejectsBrokenArchive() {
        assertThatThrownBy(() -> importer.zip(new ByteArrayInputStream(new byte[]{1, 2, 3}), temp))
                .isInstanceOf(IOException.class);
    }

    @Test void rejectsUnsafeArchivePath() {
        assertThatThrownBy(() -> importer.zip(zip(Map.of("../unsafe.txt", "data")), temp)).isInstanceOf(IOException.class);
        assertThat(temp.resolve("unsafe.txt")).doesNotExist();
    }

    @Test void rejectsIncompatibleProject() {
        assertThatThrownBy(() -> importer.zip(zip(Map.of("pom.xml", "<project/>", "src/main/java/Test.java", "class Test {}")), temp))
                .isInstanceOf(IOException.class).hasMessageContaining("Spring Boot");
    }

    @Test void importsRepositoryHead() throws Exception {
        var local = Files.createDirectory(temp.resolve("local"));
        try (var git = Git.init().setDirectory(local.toFile()).call()) {
            Files.writeString(local.resolve("pom.xml"), POM);
            Files.createDirectories(local.resolve("src/main/java"));
            Files.writeString(local.resolve("src/main/java/Test.java"), "class Test {}");
            git.add().addFilepattern(".").call();
            git.commit().setAuthor("Test", "test@example.invalid").setCommitter("Test", "test@example.invalid")
                    .setMessage("Fixture").call();
        }
        Path root = importer.git(local.toUri().toString(), temp.resolve("import"));
        assertThat(root.resolve("src/main/java/Test.java")).isRegularFile();
        assertThat(temp.resolve("import/git-import")).doesNotExist();
    }

    static InputStream zip(Map<String, String> files) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }
}
