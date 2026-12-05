package com.smartmigrate.validation;

import com.smartmigrate.project.Models.Build;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
public class IsolatedCompiler {
    private final String image;

    public IsolatedCompiler(@Value("${smartmigrate.compiler-image}") String image) {
        if (!image.matches("[a-zA-Z0-9][a-zA-Z0-9/_.:@-]*")) throw new IllegalArgumentException("Image Docker invalide.");
        this.image = image;
    }

    public Build compile(Path project, String name) {
        if (!Files.isRegularFile(project.resolve("pom.xml"))
                || !Files.isRegularFile(project.resolve("src/main/resources/application.yml"))
                || !Files.isDirectory(project.resolve("src/main/java"))) {
            return new Build(name, "FAILED", "Structure générée incomplète.");
        }
        String container = "smartmigrate-" + UUID.randomUUID();
        String source = project.toAbsolutePath().normalize().toString();
        if (source.contains(",") || source.contains("\"")) return new Build(name, "UNAVAILABLE", "Chemin Docker incompatible.");
        Process process = null;
        var log = new ByteArrayOutputStream();
        try {
            if (!imageAvailable()) {
                return new Build(name, "UNAVAILABLE", "Moteur Docker ou image de compilation indisponible.");
            }
            process = new ProcessBuilder("docker", "run", "--rm", "--name", container, "--pull=never",
                    "--network=none", "--read-only", "--memory=768m", "--memory-swap=768m", "--cpus=1",
                    "--pids-limit=128", "--cap-drop=ALL", "--security-opt=no-new-privileges",
                    "--user=65532:65532", "--hostname=compiler", "--tmpfs", "/tmp:rw,nosuid,nodev,size=256m",
                    "--mount", "type=bind,source=" + source + ",target=/input,readonly",
                    image).redirectErrorStream(true).start();
            Process active = process;
            var drain = new Thread(() -> {
                try (var in = active.getInputStream()) {
                    byte[] buffer = new byte[4096];
                    for (int count; (count = in.read(buffer)) != -1;) {
                        log.write(buffer, 0, Math.min(count, 40_000 - log.size()));
                    }
                } catch (IOException ignored) { }
            }, "compiler-output");
            drain.setDaemon(true);
            drain.start();
            if (!process.waitFor(120, TimeUnit.SECONDS)) {
                return new Build(name, "TIMEOUT", "Délai de 120 secondes dépassé.");
            }
            drain.join(2000);
            String output = log.toString(StandardCharsets.UTF_8).replace(source, "<service>");
            int code = process.exitValue();
            return new Build(name, code == 0 && !drain.isAlive() ? "PASSED" : code == 125 ? "UNAVAILABLE" : "FAILED", output);
        } catch (IOException e) {
            return new Build(name, "UNAVAILABLE", "Docker CLI indisponible.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Build(name, "UNAVAILABLE", "Compilation interrompue.");
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
                try {
                    var cleanup = new ProcessBuilder("docker", "rm", "-f", container)
                            .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
                    if (!cleanup.waitFor(5, TimeUnit.SECONDS)) cleanup.destroyForcibly();
                } catch (IOException ignored) {
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    private boolean imageAvailable() throws IOException, InterruptedException {
        Process check = new ProcessBuilder("docker", "image", "inspect", image)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try {
            return check.waitFor(10, TimeUnit.SECONDS) && check.exitValue() == 0;
        } finally {
            if (check.isAlive()) check.destroyForcibly();
        }
    }
}
