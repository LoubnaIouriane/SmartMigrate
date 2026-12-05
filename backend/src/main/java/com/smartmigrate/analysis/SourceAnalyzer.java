package com.smartmigrate.analysis;

import com.github.javaparser.*;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.expr.*;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.smartmigrate.project.Models.*;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class SourceAnalyzer {
    public record Source(Component component, CompilationUnit unit, TypeDeclaration<?> declaration) {}
    public record Scan(Analysis analysis, Map<String, Source> sources) {}

    public Scan scan(Path root) throws IOException {
        JavaParser parser = new JavaParser(new ParserConfiguration()
                .setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_17));
        List<Path> files;
        try (var paths = Files.walk(root.resolve("src/main/java"))) {
            files = paths.filter(Files::isRegularFile).filter(p -> p.toString().endsWith(".java"))
                    .sorted().limit(601).toList();
        }
        if (files.size() > 600 || files.isEmpty()) throw new IOException("Le projet doit contenir entre 1 et 600 fichiers Java.");
        long bytes = 0;
        Map<String, Source> sources = new LinkedHashMap<>();
        List<String> notes = new ArrayList<>();
        for (var file : files) {
            bytes += Files.size(file);
            if (Files.size(file) > 384_000 || bytes > 6_000_000) throw new IOException("Volume de code Java dépassé.");
            String relative = root.relativize(file).toString().replace('\\', '/');
            ParseResult<CompilationUnit> parsed = parser.parse(file);
            if (!parsed.isSuccessful() || parsed.getResult().isEmpty()) {
                throw new IOException("Source Java 17 non analysable: " + relative);
            }
            var unit = parsed.getResult().orElseThrow();
            if (unit.getTypes().size() != 1 || unit.getPackageDeclaration().isEmpty()) {
                throw new IOException("Un type de premier niveau et un package sont requis: " + relative);
            }
            var type = unit.getType(0);
            var pkg = unit.getPackageDeclaration().orElseThrow().getNameAsString();
            var name = type.getNameAsString();
            var annotations = type.getAnnotations().stream().map(a -> a.getName().getIdentifier()).sorted().toList();
            boolean interfaceType = type instanceof ClassOrInterfaceDeclaration cls && cls.isInterface();
            String kind = kind(annotations, type);
            var component = new Component(pkg + "." + name, name, pkg, kind, relative, annotations,
                    unit.getImports().stream().map(i -> i.getNameAsString() + (i.isAsterisk() ? ".*" : "")).toList(),
                    annotations.contains("SpringBootApplication"), interfaceType);
            if (sources.putIfAbsent(component.id(), new Source(component, unit, type)) != null) {
                throw new IOException("Type dupliqué: " + component.id());
            }
        }
        List<Edge> edges = edges(sources);
        if (edges.size() > 4000) throw new IOException("Plus de 4 000 relations internes.");
        return new Scan(new Analysis(sources.values().stream().map(Source::component).toList(), edges, notes), sources);
    }

    private static String kind(List<String> annotations, TypeDeclaration<?> type) {
        if (annotations.contains("Controller") || annotations.contains("RestController")) return "CONTROLLER";
        if (annotations.contains("Service")) return "SERVICE";
        if (annotations.contains("Repository") || type instanceof ClassOrInterfaceDeclaration cls
                && cls.getExtendedTypes().stream().anyMatch(t -> t.getNameAsString().endsWith("Repository"))) return "REPOSITORY";
        if (annotations.contains("Entity")) return "ENTITY";
        if (annotations.contains("Configuration")) return "CONFIGURATION";
        return "TYPE";
    }

    private List<Edge> edges(Map<String, Source> sources) {
        List<Edge> result = new ArrayList<>();
        for (Source source : sources.values()) {
            var targets = new TreeMap<String, Integer>();
            for (var type : source.unit().findAll(ClassOrInterfaceType.class)) {
                add(targets, resolve(source, type.getNameWithScope(), sources), 3);
            }
            for (var annotation : source.unit().findAll(AnnotationExpr.class)) {
                add(targets, resolve(source, annotation.getNameAsString(), sources), 2);
            }
            for (var call : source.unit().findAll(MethodCallExpr.class)) {
                call.getScope().ifPresent(scope -> {
                    String target = resolve(source, scope.toString(), sources);
                    if (target == null && (scope.isNameExpr() || scope.isFieldAccessExpr() && scope.asFieldAccessExpr().getScope().isThisExpr())) {
                        String name = scope.isNameExpr() ? scope.asNameExpr().getNameAsString() : scope.asFieldAccessExpr().getNameAsString();
                        target = source.declaration().getFieldByName(name).flatMap(f -> f.getVariables().stream()
                                .filter(v -> v.getNameAsString().equals(name) && v.getType().isClassOrInterfaceType()).findFirst())
                                .map(v -> resolve(source, v.getType().asClassOrInterfaceType().getNameWithScope(), sources)).orElse(null);
                    }
                    add(targets, target, 2);
                });
            }
            for (var imp : source.unit().getImports()) {
                if (!imp.isAsterisk() || imp.isStatic()) {
                    add(targets, owner(imp.getNameAsString(), sources), 1);
                }
            }
            targets.remove(source.component().id());
            targets.forEach((id, weight) -> result.add(new Edge(source.component().id(), id, "REFERENCE", weight)));
        }
        return result;
    }

    private static void add(Map<String, Integer> targets, String target, int weight) {
        if (target != null) targets.merge(target, weight, Integer::sum);
    }

    public static String owner(String name, Map<String, Source> sources) {
        for (String candidate = name; !candidate.isEmpty();) {
            if (sources.containsKey(candidate)) return candidate;
            int dot = candidate.lastIndexOf('.');
            if (dot < 0) break;
            candidate = candidate.substring(0, dot);
        }
        return null;
    }

    public static String resolve(Source source, String name, Map<String, Source> sources) {
        if (sources.containsKey(name)) return name;
        int dot = name.indexOf('.');
        String simple = dot == -1 ? name : name.substring(0, dot);
        for (var imp : source.unit().getImports()) {
            if (!imp.isStatic() && !imp.isAsterisk() && imp.getName().getIdentifier().equals(simple)) {
                return sources.containsKey(imp.getNameAsString()) ? imp.getNameAsString() : null;
            }
        }
        String local = source.component().packageName() + "." + simple;
        if (sources.containsKey(local)) return local;
        var candidates = source.unit().getImports().stream().filter(i -> i.isAsterisk() && !i.isStatic())
                .map(i -> i.getNameAsString() + "." + simple).filter(sources::containsKey).collect(Collectors.toSet());
        return candidates.size() == 1 ? candidates.iterator().next() : null;
    }
}
