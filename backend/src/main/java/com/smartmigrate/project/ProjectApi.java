package com.smartmigrate.project;

import com.smartmigrate.project.Models.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.util.*;

@RestController
@RequestMapping("/api/projects")
public class ProjectApi {
    private final Workflow workflow;

    public ProjectApi(Workflow workflow) { this.workflow = workflow; }

    public record GitRequest(@NotBlank @Size(max = 200) String url) {}
    public record PlanRequest(@NotNull @Size(min = 1, max = 32) List<Group> groups) {}

    @GetMapping({"", "/"}) public List<Project> list() { return workflow.list(); }
    @GetMapping("/{id}") public Project get(@PathVariable UUID id) { return workflow.get(id); }

    @PostMapping(path = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Project upload(@RequestPart MultipartFile file) throws IOException {
        try (var in = file.getInputStream()) { return workflow.upload(file.getOriginalFilename(), in); }
    }

    @PostMapping("/import-git")
    @ResponseStatus(HttpStatus.CREATED)
    public Project git(@Valid @RequestBody GitRequest request) throws IOException {
        return workflow.git(request.url());
    }

    @PostMapping("/{id}/analyze") public Analysis analyze(@PathVariable UUID id) throws IOException { return workflow.analyze(id); }
    @GetMapping("/{id}/analysis") public Analysis analysis(@PathVariable UUID id) { return workflow.analysis(id); }
    @GetMapping("/{id}/dependencies") public List<Edge> dependencies(@PathVariable UUID id) { return workflow.analysis(id).edges(); }
    @PostMapping("/{id}/decomposition") public Plan propose(@PathVariable UUID id) { return workflow.propose(id); }
    @GetMapping("/{id}/decomposition") public Plan plan(@PathVariable UUID id) { return workflow.plan(id); }
    @PutMapping("/{id}/decomposition") public Plan edit(@PathVariable UUID id, @Valid @RequestBody PlanRequest request) {
        return workflow.edit(id, request.groups(), false);
    }
    @PostMapping("/{id}/decomposition/validate") public Plan approve(@PathVariable UUID id) { return workflow.edit(id, null, true); }

    @PostMapping("/{id}/transform")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Job transform(@PathVariable UUID id) { return workflow.transform(id); }
    @GetMapping("/{id}/transformation") public Job job(@PathVariable UUID id) { return workflow.job(id); }
    @PostMapping("/{id}/validate")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Job validate(@PathVariable UUID id) { return workflow.validate(id); }
    @GetMapping("/{id}/report") public Report report(@PathVariable UUID id) { return workflow.report(id); }

    @GetMapping(path = "/{id}/download", produces = "application/zip")
    public ResponseEntity<StreamingResponseBody> download(@PathVariable UUID id) throws IOException {
        var export = workflow.download(id);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=migration-" + id + ".zip")
                .contentType(MediaType.parseMediaType("application/zip")).body(export::writeTo);
    }
}
