package com.smartmigrate.export;

import java.io.*;
import java.nio.file.*;
import java.util.zip.*;

public final class ZipExporter {
    private ZipExporter() {}

    public static void write(Path root, byte[] report, OutputStream output) throws IOException {
        try (var zip = new ZipOutputStream(output); var paths = Files.walk(root)) {
            for (Path file : paths.filter(Files::isRegularFile).sorted().toList()) {
                String name = root.relativize(file).toString().replace('\\', '/');
                zip.putNextEntry(new ZipEntry("services/" + name));
                Files.copy(file, zip);
                zip.closeEntry();
            }
            zip.putNextEntry(new ZipEntry("rapport-migration.json"));
            zip.write(report);
            zip.closeEntry();
        }
    }
}
