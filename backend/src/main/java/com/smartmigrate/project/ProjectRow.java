package com.smartmigrate.project;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
public class ProjectRow {
    @Id UUID id;
    String name;
    String source;
    String stage;
    @Column(columnDefinition = "text") String analysis;
    @Column(columnDefinition = "text") String plan;
    @Column(columnDefinition = "text") String job;
    @Column(columnDefinition = "text") String report;

    protected ProjectRow() {}

    ProjectRow(UUID id, String name, String source) {
        this.id = id;
        this.name = name;
        this.source = source;
        this.stage = "IMPORTED";
    }

    Models.Project summary() {
        return new Models.Project(id, name, source, stage);
    }
}
