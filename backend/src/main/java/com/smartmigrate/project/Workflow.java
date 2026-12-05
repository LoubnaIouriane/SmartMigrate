package com.smartmigrate.project;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartmigrate.analysis.SourceAnalyzer;
import com.smartmigrate.decomposition.Planner;
import com.smartmigrate.export.ZipExporter;
import com.smartmigrate.ingestion.Importer;
import com.smartmigrate.project.Models.*;
import com.smartmigrate.transformation.Transformer;
import com.smartmigrate.validation.IsolatedCompiler;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

@Service
public class Workflow {
    private final ProjectRepository repository;
    private final ObjectMapper json;
    private final Importer importer;
    private final SourceAnalyzer analyzer;
    private final Planner planner;
    private final Transformer transformer;
    private final IsolatedCompiler compiler;
    private final Path storage;
    private final Semaphore imports = new Semaphore(2);
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(8));

    public Workflow(ProjectRepository repository, ObjectMapper json, Importer importer, SourceAnalyzer analyzer,
                    Planner planner, Transformer transformer, IsolatedCompiler compiler,
                    @Value("${smartmigrate.storage}") String storage) {
        this.repository = repository;
        this.json = json;
        this.importer = importer;
        this.analyzer = analyzer;
        this.planner = planner;
        this.transformer = transformer;
        this.compiler = compiler;
        this.storage = Path.of(storage).toAbsolutePath().normalize();
    }

    @PostConstruct
    void recover() throws IOException {
        Files.createDirectories(storage);
        for (var row : repository.findAll()) {
            if (row.stage.equals("TRANSFORMING")) {
                Job interrupted = read(row.job, Job.class);
                if (interrupted.runId() != null) Importer.deleteTree(run(row.id, interrupted.runId()));
                finish(row, new Job("FAILED", "Transformation interrompue.", null, List.of(), List.of()), "FAILED");
            } else if (row.stage.equals("VALIDATING")) {
                var job = read(row.job, Job.class);
                finish(row, new Job("GENERATED", "Validation interrompue. Relancez la compilation.",
                        job.runId(), job.services(), job.notes()), "GENERATED");
            }
        }
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }

    @FunctionalInterface
    private interface Ingest { Path save(Path path) throws IOException; }

    public Project upload(String filename, InputStream stream) throws IOException {
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw new IllegalArgumentException("Sélectionnez un fichier ZIP.");
        }
        String title = filename.replaceAll("[\\p{Cntrl}<>:/\\\\]", "_");
        return take(title.substring(0, Math.min(title.length(), 120)), "ZIP", path -> importer.zip(stream, path));
    }

    public Project git(String url) throws IOException {
        String title = url == null ? "" : url.substring(url.lastIndexOf('/') + 1);
        return take(title, "GIT", path -> importer.remote(url, path));
    }

    private Project take(String name, String source, Ingest ingest) throws IOException {
        if (!imports.tryAcquire()) throw unavailable();
        UUID id = UUID.randomUUID();
        Path workspace = storage.resolve(id.toString());
        try {
            Path root = ingest.save(workspace);
            Files.writeString(workspace.resolve("root.txt"), workspace.relativize(root).toString());
            return repository.save(new ProjectRow(id, name, source)).summary();
        } catch (IOException | RuntimeException e) {
            try { Importer.deleteTree(workspace); } catch (IOException cleanup) { e.addSuppressed(cleanup); }
            throw e;
        } finally {
            imports.release();
        }
    }

    public List<Project> list() {
        return repository.findAll().stream().map(ProjectRow::summary).sorted(Comparator.comparing(Project::name).thenComparing(Project::id)).toList();
    }

    public Project get(UUID id) { return row(id).summary(); }
    public Analysis analysis(UUID id) { return read(row(id).analysis, Analysis.class); }
    public Plan plan(UUID id) { return read(row(id).plan, Plan.class); }
    public Job job(UUID id) { return read(row(id).job, Job.class); }
    public Report report(UUID id) { return read(row(id).report, Report.class); }

    public synchronized Analysis analyze(UUID id) throws IOException {
        var row = row(id);
        idle(row);
        if (row.analysis != null) return read(row.analysis, Analysis.class);
        var analysis = analyzer.scan(root(id)).analysis();
        row.analysis = encode(analysis);
        row.stage = "ANALYZED";
        repository.save(row);
        return analysis;
    }

    public synchronized Plan propose(UUID id) {
        var row = row(id);
        editable(row);
        if (row.plan != null) return read(row.plan, Plan.class);
        return savePlan(row, planner.propose(read(row.analysis, Analysis.class)));
    }

    public synchronized Plan edit(UUID id, List<Group> groups, boolean approve) {
        var row = row(id);
        editable(row);
        if (approve) groups = read(row.plan, Plan.class).groups();
        return savePlan(row, planner.validate(read(row.analysis, Analysis.class), groups, approve));
    }

    public synchronized Job transform(UUID id) {
        var row = row(id);
        idle(row);
        var plan = read(row.plan, Plan.class);
        if (!plan.approved()) throw conflict("Validez d’abord le découpage.");
        if (row.stage.equals("GENERATED") || row.stage.equals("VALIDATED")) return read(row.job, Job.class);
        String runId = UUID.randomUUID().toString();
        var queued = new Job("TRANSFORMING", "Génération en cours.", runId, List.of(), List.of());
        if (worker.getQueue().remainingCapacity() == 0) throw unavailable();
        finish(row, queued, "TRANSFORMING");
        worker.execute(() -> generate(id, plan, runId));
        return queued;
    }

    private void generate(UUID id, Plan plan, String runId) {
        Path output = run(id, runId);
        try {
            var result = transformer.generate(analyzer.scan(root(id)), plan, output);
            synchronized (this) {
                finish(row(id), new Job("GENERATED", "Projets générés.", runId, result.services(), result.notes()), "GENERATED");
            }
        } catch (Exception e) {
            try { Importer.deleteTree(output); } catch (IOException ignored) { }
            synchronized (this) {
                finish(row(id), new Job("FAILED", "La génération a échoué.", null, List.of(),
                        List.of("Vérifiez le périmètre Java 17 et l’espace disque disponible.")), "FAILED");
            }
        }
    }

    public synchronized Job validate(UUID id) {
        var row = row(id);
        idle(row);
        var job = read(row.job, Job.class);
        if (job.runId() == null) throw conflict("Générez d’abord les projets.");
        if (worker.getQueue().remainingCapacity() == 0) throw unavailable();
        var pending = new Job("VALIDATING", "Compilation isolée en cours.", job.runId(), job.services(), job.notes());
        row.report = null;
        finish(row, pending, "VALIDATING");
        worker.execute(() -> compile(id, job));
        return pending;
    }

    private void compile(UUID id, Job job) {
        var results = new ArrayList<Build>();
        for (String service : job.services()) {
            if (Thread.currentThread().isInterrupted()) break;
            results.add(compiler.compile(run(id, job.runId()).resolve(service), service));
        }
        synchronized (this) {
            var row = row(id);
            row.report = encode(new Report(results, job.notes()));
            finish(row, new Job("VALIDATED", "Résultats de compilation disponibles.", job.runId(), job.services(), job.notes()), "VALIDATED");
        }
    }

    @FunctionalInterface
    public interface Download {
        void writeTo(OutputStream output) throws IOException;
    }

    public Download download(UUID id) throws IOException {
        var row = row(id);
        if (!row.stage.equals("VALIDATED")) throw conflict("Lancez d’abord la validation.");
        var job = read(row.job, Job.class);
        byte[] report = json.writerWithDefaultPrettyPrinter().writeValueAsBytes(read(row.report, Report.class));
        Path output = run(id, job.runId());
        return stream -> ZipExporter.write(output, report, stream);
    }

    private Plan savePlan(ProjectRow row, Plan plan) {
        row.plan = encode(plan);
        row.job = null;
        row.report = null;
        row.stage = plan.approved() ? "APPROVED" : "PLANNED";
        repository.save(row);
        return plan;
    }

    private void editable(ProjectRow row) {
        idle(row);
        if (row.stage.equals("GENERATED") || row.stage.equals("VALIDATED")) {
            throw conflict("Importez une nouvelle copie pour tester un autre découpage.");
        }
    }

    private void finish(ProjectRow row, Job job, String stage) {
        row.job = encode(job);
        row.stage = stage;
        repository.save(row);
    }

    private void idle(ProjectRow row) {
        if (Set.of("TRANSFORMING", "VALIDATING").contains(row.stage)) throw conflict("Opération déjà en cours.");
    }

    private Path root(UUID id) throws IOException {
        Path workspace = storage.resolve(id.toString());
        return workspace.resolve(Files.readString(workspace.resolve("root.txt")));
    }

    private Path run(UUID id, String runId) { return storage.resolve(id.toString()).resolve("runs").resolve(runId); }
    private ProjectRow row(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Projet introuvable."));
    }
    private String encode(Object value) {
        try { return json.writeValueAsString(value); }
        catch (IOException e) { throw new IllegalStateException(e); }
    }
    private <T> T read(String value, Class<T> type) {
        if (value == null) throw conflict("Étape préalable manquante.");
        try { return json.readValue(value, type); }
        catch (IOException e) { throw new IllegalStateException(e); }
    }
    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Capacité atteinte. Réessayez après les opérations en cours.");
    }
}
