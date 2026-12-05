package com.smartmigrate.transformation;

import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.expr.*;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.smartmigrate.analysis.SourceAnalyzer;
import com.smartmigrate.analysis.SourceAnalyzer.Source;
import com.smartmigrate.generation.Scaffold;
import com.smartmigrate.project.Models.*;
import org.springframework.stereotype.Service;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

@Service
public class Transformer {
    private record Destination(String name, String ns, Path path, int port) {}
    public record Result(List<String> services, List<String> notes) {}

    public Result generate(SourceAnalyzer.Scan scan, Plan plan, Path output) throws IOException {
        if (!plan.approved()) throw new IllegalArgumentException("Le découpage doit être validé.");
        List<String> notes = new ArrayList<>();
        Map<String, Destination> owners = new HashMap<>();
        Map<String, String> replacements = new HashMap<>();
        int port = 9001;
        for (var group : plan.groups()) {
            String ns = "migrated.service_" + group.name().replace('-', '_');
            Path path = output.resolve(group.name());
            var destination = new Destination(group.name(), ns, path, port++);
            Scaffold.create(path, group.name(), ns, destination.port());
            for (var id : group.components()) {
                var source = scan.sources().get(id).component();
                owners.put(id, destination);
                replacements.put(id, ns + "." + source.id());
            }
        }
        Map<String, Map<String, String>> bridges = new HashMap<>();
        int sequence = 0;
        for (var edge : plan.crossings()) {
            var caller = scan.sources().get(edge.from());
            var callee = scan.sources().get(edge.to());
            var bridge = RestBridge.inspect(caller, callee, scan.sources());
            if (bridge == null) {
                notes.add("À corriger | " + edge.from() + " → " + edge.to()
                        + " | conversion REST limitée aux champs @Autowired et méthodes publiques à un argument scalaire.");
                continue;
            }
            var from = owners.get(edge.from());
            var to = owners.get(edge.to());
            String type = RestBridge.emit(from.path(), to.path(), from.ns(), to.ns(), replacements.get(edge.to()),
                    to.name(), to.port(), ++sequence, bridge);
            bridges.computeIfAbsent(edge.from(), key -> new HashMap<>()).put(edge.to(), type);
            notes.add("REST | " + edge.from() + " → " + edge.to() + " | " + bridge.routes().stream().map(RestBridge.Route::name).toList());
        }
        for (var edge : scan.analysis().edges()) {
            if (owners.containsKey(edge.from()) && !owners.containsKey(edge.to())) {
                notes.add("À corriger | " + edge.from() + " référence la classe de démarrage " + edge.to());
            }
        }
        for (var source : scan.sources().values()) {
            var c = source.component();
            var destination = owners.get(c.id());
            if (destination == null) continue;
            String pkg = destination.ns() + "." + c.packageName();
            rewrite(source, scan.sources(), replacements, bridges.getOrDefault(c.id(), Map.of()), pkg, notes);
            Scaffold.java(destination.path(), pkg, c.name(), source.unit().toString());
        }
        notes.add("Les ressources, tests et configurations du monolithe restent dans l’original. Vérifier les réglages et les données avant exécution.");
        return new Result(plan.groups().stream().map(Group::name).toList(), notes);
    }

    private void rewrite(Source source, Map<String, Source> sources, Map<String, String> replacements,
                         Map<String, String> bridges, String pkg, List<String> notes) {
        var unit = source.unit();
        for (var type : unit.findAll(ClassOrInterfaceType.class)) {
            String spelling = type.getNameWithScope();
            String target = SourceAnalyzer.resolve(source, spelling, sources);
            if (target == null) continue;
            if (bridges.containsKey(target)) {
                setType(type, bridges.get(target));
            } else if (spelling.equals(target) && replacements.containsKey(target)) {
                setType(type, replacements.get(target));
            }
        }
        for (var annotation : unit.findAll(AnnotationExpr.class)) {
            String spelling = annotation.getNameAsString();
            if (replacements.containsKey(spelling)) annotation.setName(replacements.get(spelling));
        }
        for (var expression : unit.findAll(FieldAccessExpr.class)) {
            String spelling = expression.toString();
            if (replacements.containsKey(spelling)) {
                expression.replace(qualifiedExpression(replacements.get(spelling)));
            }
        }
        Set<String> importedWildcardPackages = new TreeSet<>();
        for (var imp : List.copyOf(unit.getImports())) {
            String name = imp.getNameAsString();
            if (imp.isAsterisk() && !imp.isStatic()) {
                if (sources.values().stream().anyMatch(s -> s.component().packageName().equals(name))) {
                    imp.remove();
                    importedWildcardPackages.add(name);
                }
                continue;
            }
            String owner = SourceAnalyzer.owner(name, sources);
            if (owner == null || !replacements.containsKey(owner)) continue;
            if (bridges.containsKey(owner) && name.equals(owner) && !imp.isStatic()) {
                imp.remove();
            } else {
                imp.setName(replacements.get(owner) + name.substring(owner.length()));
            }
        }
        for (String name : importedWildcardPackages) {
            sources.values().stream().filter(s -> s.component().packageName().equals(name))
                    .map(s -> s.component().id()).filter(replacements::containsKey).filter(id -> !bridges.containsKey(id))
                    .map(replacements::get).map(id -> id.substring(0, id.lastIndexOf('.'))).distinct()
                    .filter(p -> !p.equals(pkg) && p.startsWith(pkg.substring(0, pkg.indexOf('.', "migrated.".length())) + "."))
                    .forEach(p -> unit.getImports().add(new ImportDeclaration(p, false, true)));
        }
        unit.setPackageDeclaration(pkg);
        if (source.component().kind().equals("CONFIGURATION")) {
            notes.add("À vérifier | configuration Spring recopiée: " + source.component().id());
        }
    }

    private static void setType(ClassOrInterfaceType node, String fqcn) {
        var parts = fqcn.split("\\.");
        ClassOrInterfaceType scope = null;
        for (int i = 0; i < parts.length - 1; i++) scope = new ClassOrInterfaceType(scope, parts[i]);
        node.setScope(scope);
        node.setName(parts[parts.length - 1]);
    }

    private static Expression qualifiedExpression(String name) {
        String[] parts = name.split("\\.");
        Expression expression = new NameExpr(parts[0]);
        for (int i = 1; i < parts.length; i++) expression = new FieldAccessExpr(expression, parts[i]);
        return expression;
    }
}
