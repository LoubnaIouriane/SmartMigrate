package com.smartmigrate.ingestion;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.eclipse.jgit.internal.storage.dfs.DfsRepositoryDescription;
import org.eclipse.jgit.internal.storage.dfs.InMemoryRepository;
import org.eclipse.jgit.transport.TagOpt;
import org.springframework.stereotype.Service;
import org.w3c.dom.Element;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipInputStream;

@Service
public class Importer {
    private static final long MAX_BYTES = 48L * 1024 * 1024;
    private static final int MAX_FILES = 3000;

    public Path zip(InputStream source, Path workspace) throws IOException {
        Path original = Files.createDirectories(workspace.resolve("original"));
        Budget budget = new Budget();
        int entries = 0;
        try (var zip = new ZipInputStream(source)) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (++entries > MAX_FILES) throw new IOException("Archive trop volumineuse.");
                Path target = safe(original, entry.getName(), entry.isDirectory());
                if (entry.isDirectory()) {
                    if (zip.read() != -1) throw new IOException("Entrée de répertoire non vide.");
                    Files.createDirectories(target);
                } else {
                    budget.write(zip, target);
                }
                zip.closeEntry();
            }
        }
        return validate(original);
    }

    public Path remote(String url, Path workspace) throws IOException {
        if (url == null || !url.matches("https://github\\.com/[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_.-]{1,100}")
                || url.endsWith("/.") || url.endsWith("/..")) {
            throw new IOException("Adresse attendue: https://github.com/organisation/depot (dépôt public).");
        }
        return git(url, workspace);
    }

    Path git(String url, Path workspace) throws IOException {
        Path original = Files.createDirectories(workspace.resolve("original"));
        Budget budget = new Budget();
        try (var repo = new InMemoryRepository.Builder()
                .setRepositoryDescription(new DfsRepositoryDescription("smartmigrate-import"))
                .setFS(org.eclipse.jgit.util.FS.DETECTED).build()) {
            Git.wrap(repo).fetch().setRemote(url).setRefSpecs("+HEAD:refs/heads/imported")
                    .setTagOpt(TagOpt.NO_TAGS).setDepth(1).setTimeout(20)
                    .setTransportConfigCallback(new GithubTransport()::configure).call();
            try (var reader = repo.newObjectReader(); var walk = new TreeWalk(repo, reader)) {
                var head = repo.resolve("refs/heads/imported^{tree}");
                if (head == null) throw new IOException("Dépôt vide.");
                walk.addTree(head);
                walk.setRecursive(true);
                while (walk.next()) {
                    if (walk.getFileMode(0).getObjectType() != org.eclipse.jgit.lib.Constants.OBJ_BLOB
                            || walk.getFileMode(0).equals(org.eclipse.jgit.lib.FileMode.SYMLINK)) {
                        throw new IOException("Dépôt avec lien symbolique ou sous-module.");
                    }
                    Path target = safe(original, walk.getPathString(), false);
                    try (var input = reader.open(walk.getObjectId(0)).openStream()) {
                        budget.write(input, target);
                    }
                }
            }
        } catch (GitAPIException e) {
            throw new IOException("Impossible de cloner le dépôt public.");
        }
        return validate(original);
    }

    static Path safe(Path root, String name, boolean directory) throws IOException {
        String clean = directory && name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        for (String part : clean.split("/", -1)) {
            if (part.isBlank() || part.length() > 150 || clean.length() > 400
                    || part.matches("(?i)(con|prn|aux|nul|com[0-9¹²³]|lpt[0-9¹²³])(\\..*)?")
                    || part.endsWith(".") || part.endsWith(" ")
                    || part.chars().anyMatch(c -> c < 32 || "\\:\"<>|?*".indexOf(c) >= 0)) {
                throw new IOException("Chemin d’entrée interdit.");
            }
        }
        Path target = root.resolve(clean).normalize();
        if (!target.startsWith(root) || target.equals(root)) throw new IOException("Chemin hors archive.");
        return target;
    }

    private static class Budget {
        long remaining = MAX_BYTES;
        int files;
        void write(InputStream input, Path target) throws IOException {
            if (++files > MAX_FILES) throw new IOException("Trop de fichiers.");
            Files.createDirectories(target.getParent());
            try (var output = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
                byte[] buffer = new byte[8192];
                long file = 0;
                for (int read; (read = input.read(buffer)) != -1;) {
                    remaining -= read;
                    file += read;
                    if (remaining < 0 || file > 8L * 1024 * 1024) throw new IOException("Taille décompressée dépassée.");
                    output.write(buffer, 0, read);
                }
            }
        }
    }

    Path validate(Path original) throws IOException {
        List<Path> candidates;
        try (var files = Files.walk(original, 3)) {
            candidates = files.filter(p -> p.getFileName().toString().equals("pom.xml"))
                    .map(Path::getParent).filter(p -> Files.isDirectory(p.resolve("src/main/java"))).toList();
        }
        if (candidates.size() != 1) throw new IOException("Un projet Maven unique avec src/main/java est requis.");
        var root = candidates.get(0);
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            var pom = factory.newDocumentBuilder().parse(root.resolve("pom.xml").toFile());
            var artifactIds = pom.getElementsByTagName("artifactId");
            boolean boot = false;
            for (int i = 0; i < artifactIds.getLength(); i++) {
                var artifact = artifactIds.item(i);
                if (artifact.getTextContent().trim().startsWith("spring-boot-")
                        && artifact.getParentNode() instanceof Element parent
                        && parent.getElementsByTagName("groupId").getLength() > 0
                        && parent.getElementsByTagName("groupId").item(0).getTextContent().trim().equals("org.springframework.boot")) {
                    boot = true;
                }
            }
            if (!boot || pom.getElementsByTagName("modules").getLength() > 0) {
                throw new IOException("Projet Maven Spring Boot monomodule requis.");
            }
        } catch (javax.xml.parsers.ParserConfigurationException | org.xml.sax.SAXException e) {
            throw new IOException("POM XML invalide.");
        }
        return root;
    }

    public static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root)) return;
        try (var paths = Files.walk(root)) {
            for (var path : paths.sorted(Comparator.reverseOrder()).toList()) {
                if (System.getProperty("os.name").startsWith("Windows") && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    var dos = Files.getFileAttributeView(path, java.nio.file.attribute.DosFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
                    if (dos != null && dos.readAttributes().isReadOnly()) dos.setReadOnly(false);
                }
                Files.deleteIfExists(path);
            }
        }
    }
}
