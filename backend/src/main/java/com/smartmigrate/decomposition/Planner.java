package com.smartmigrate.decomposition;

import com.smartmigrate.project.Models.*;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class Planner {
    private static final Set<String> LAYERS = Set.of("controller", "controllers", "service", "services",
            "repository", "repositories", "entity", "entities", "model", "models", "dto", "config", "api", "domain", "infra");

    public Plan propose(Analysis analysis) {
        var components = analysis.components().stream().filter(c -> !c.bootstrap()).toList();
        var groups = new TreeMap<String, List<String>>();
        var unassigned = new ArrayList<Component>();
        var memberships = new HashMap<String, String>();
        for (Component component : components) {
            String domain = domain(component.packageName());
            if (domain.isEmpty()) {
                unassigned.add(component);
            } else {
                groups.computeIfAbsent(domain, key -> new ArrayList<>()).add(component.id());
                memberships.put(component.id(), domain);
            }
        }
        for (Component component : unassigned) {
            var scores = new TreeMap<String, Integer>();
            for (Edge edge : analysis.edges()) {
                String neighbor = edge.from().equals(component.id()) ? edge.to()
                        : edge.to().equals(component.id()) ? edge.from() : null;
                if (neighbor != null && memberships.containsKey(neighbor)) {
                    scores.merge(memberships.get(neighbor), edge.weight(), Integer::sum);
                }
            }
            String group = scores.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("core");
            groups.computeIfAbsent(group, key -> new ArrayList<>()).add(component.id());
        }
        return validate(analysis, groups.entrySet().stream()
                .map(e -> new Group(e.getKey() + "-service", e.getValue())).toList(), false);
    }

    private String domain(String packageName) {
        String[] parts = packageName.split("\\.");
        if (parts.length < 4) return "";
        for (int i = 3; i < parts.length; i++) {
            if (!LAYERS.contains(parts[i])) {
                String label = parts[i].toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
                        .replaceAll("^-|-$", "").replaceFirst("^([0-9])", "domain-$1");
                return label.substring(0, Math.min(35, label.length())).replaceAll("-$", "");
            }
        }
        return "";
    }

    public Plan validate(Analysis analysis, List<Group> groups, boolean approved) {
        if (groups == null || groups.isEmpty() || groups.size() > 32) throw new IllegalArgumentException("De 1 à 32 groupes requis.");
        Set<String> names = new HashSet<>();
        Map<String, String> owners = new HashMap<>();
        Map<String, Component> expected = analysis.components().stream().filter(c -> !c.bootstrap())
                .collect(Collectors.toMap(Component::id, Function.identity()));
        for (Group group : groups) {
            if (group == null || group.name() == null || !group.name().matches("[a-z][a-z0-9]*(?:-[a-z0-9]+)*")
                    || group.name().length() > 48 || !names.add(group.name())
                    || group.components() == null || group.components().isEmpty()) {
                throw new IllegalArgumentException("Groupes non vides et noms uniques en minuscules avec tirets requis.");
            }
            for (String id : group.components()) {
                if (id == null || !expected.containsKey(id) || owners.putIfAbsent(id, group.name()) != null) {
                    throw new IllegalArgumentException("Composant inconnu ou dupliqué: " + id);
                }
            }
        }
        if (!owners.keySet().equals(expected.keySet())) throw new IllegalArgumentException("Chaque composant métier doit être affecté.");
        var assigned = analysis.edges().stream().filter(e -> owners.containsKey(e.from()) && owners.containsKey(e.to())).toList();
        var crossings = assigned.stream().filter(e -> !owners.get(e.from()).equals(owners.get(e.to()))).toList();
        int crossWeight = crossings.stream().mapToInt(Edge::weight).sum();
        return new Plan(groups, approved, crossings, assigned.stream().mapToInt(Edge::weight).sum() - crossWeight, crossWeight);
    }
}
