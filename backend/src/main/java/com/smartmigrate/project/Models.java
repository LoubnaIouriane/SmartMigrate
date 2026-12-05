package com.smartmigrate.project;

import java.util.List;
import java.util.UUID;

public final class Models {
    private Models() {}

    public record Component(String id, String name, String packageName, String kind, String file,
                            List<String> annotations, List<String> imports, boolean bootstrap, boolean interfaceType) {}
    public record Edge(String from, String to, String relation, int weight) {}
    public record Analysis(List<Component> components, List<Edge> edges, List<String> notes) {}
    public record Group(String name, List<String> components) {}
    public record Plan(List<Group> groups, boolean approved, List<Edge> crossings,
                       int internalWeight, int crossWeight) {}
    public record Project(UUID id, String name, String source, String stage) {}
    public record Job(String status, String message, String runId, List<String> services, List<String> notes) {}
    public record Build(String service, String status, String log) {}
    public record Report(List<Build> builds, List<String> notes) {}
}
