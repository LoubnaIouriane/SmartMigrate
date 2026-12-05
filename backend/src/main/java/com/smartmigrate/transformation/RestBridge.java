package com.smartmigrate.transformation;

import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.expr.*;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.smartmigrate.analysis.SourceAnalyzer;
import com.smartmigrate.analysis.SourceAnalyzer.Source;
import com.smartmigrate.generation.Scaffold;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

final class RestBridge {
    private static final Set<String> SCALARS = Set.of("String", "boolean", "int", "long", "double");

    record Route(String name, String argument, String response) {}
    record Bridge(String field, List<Route> routes) {}

    static Bridge inspect(Source caller, Source callee, Map<String, Source> sources) {
        if (!Set.of("SERVICE", "REPOSITORY").contains(callee.component().kind())
                || !(callee.declaration() instanceof ClassOrInterfaceDeclaration cls)
                || !cls.isPublic() || cls.isAbstract() || cls.isInterface() || caller.component().interfaceType()
                || callee.declaration().getAnnotations().stream().noneMatch(a ->
                    Set.of("Service", "Repository").contains(a.getName().getIdentifier()))) return null;

        var references = caller.unit().findAll(ClassOrInterfaceType.class).stream()
                .filter(t -> callee.component().id().equals(SourceAnalyzer.resolve(caller, t.getNameWithScope(), sources))).toList();
        if (references.size() != 1) return null;
        var reference = references.get(0);
        var field = reference.findAncestor(FieldDeclaration.class).orElse(null);
        if (field == null || field.isStatic() || field.isFinal() || field.getVariables().size() != 1
                || field.getAnnotations().size() != 1
                || !field.getAnnotations().get(0).getName().getIdentifier().equals("Autowired")) return null;
        var variable = field.getVariable(0);
        if (reference != variable.getType() || variable.getInitializer().isPresent()) return null;
        String name = variable.getNameAsString();
        if (caller.unit().findAll(VariableDeclarator.class).stream().filter(v -> v.getNameAsString().equals(name)).count() != 1
                || caller.unit().findAll(Parameter.class).stream().anyMatch(p -> p.getNameAsString().equals(name))
                || caller.unit().findAll(FieldAccessExpr.class).stream().anyMatch(e -> e.getNameAsString().equals(name))) return null;

        var routes = new TreeMap<String, Route>();
        for (var usage : caller.unit().findAll(NameExpr.class, e -> e.getNameAsString().equals(name))) {
            if (!(usage.getParentNode().orElse(null) instanceof MethodCallExpr call)
                    || call.getScope().orElse(null) != usage || call.getArguments().size() != 1) return null;

            var methods = cls.getMethodsByName(call.getNameAsString());
            if (methods.size() != 1) return null;
            var method = methods.get(0);
            if (!method.isPublic() || method.isStatic() || !method.getTypeParameters().isEmpty()
                    || !method.getThrownExceptions().isEmpty() || method.getParameters().size() != 1
                    || method.getParameter(0).isVarArgs()) return null;
            String arg = method.getParameter(0).getTypeAsString();
            String response = method.getTypeAsString();
            if (!SCALARS.contains(arg) || !SCALARS.contains(response)) return null;
            if ((arg.equals("String") || response.equals("String"))
                    && SourceAnalyzer.resolve(callee, "String", sources) != null) return null;
            routes.put(method.getNameAsString(), new Route(method.getNameAsString(), arg, response));
        }
        return routes.isEmpty() ? null : new Bridge(name, List.copyOf(routes.values()));
    }

    static String emit(Path callerPath, Path calleePath, String callerNs, String calleeNs,
                       String calleeType, String service, int port, int index, Bridge bridge) throws IOException {
        String name = "Bridge" + index;
        String base = "/_migration/" + name;
        String callerPkg = callerNs + ".bridge";
        String calleePkg = calleeNs + ".bridge";
        String dto = records(bridge.routes());

        StringBuilder contract = new StringBuilder();
        StringBuilder client = new StringBuilder();
        StringBuilder endpoint = new StringBuilder();
        for (int i = 0; i < bridge.routes().size(); i++) {
            var route = bridge.routes().get(i);
            contract.append("    %s %s(%s value);\n".formatted(route.response(), route.name(), route.argument()));
            client.append("""
                        public %s %s(%s value) {
                            var response = client.post().uri("%s/%s").body(new Request%d(value)).retrieve().body(Response%d.class);
                            return java.util.Objects.requireNonNull(response, "Réponse HTTP vide").value();
                        }
                    """.formatted(route.response(), route.name(), route.argument(), base, route.name(), i, i));
            endpoint.append("""
                        @org.springframework.web.bind.annotation.PostMapping("%s/%s")
                        public Response%d invoke%d(@org.springframework.web.bind.annotation.RequestBody Request%d request) {
                            return new Response%d(target.%s(request.value()));
                        }
                    """.formatted(base, route.name(), i, i, i, i, route.name()));
        }
        Scaffold.java(callerPath, callerPkg, name, """
                package %s;
                public interface %s {
                %s}
                """.formatted(callerPkg, name, contract));
        Scaffold.java(callerPath, callerPkg, name + "Client", """
                package %s;
                import org.springframework.web.client.RestClient;
                @org.springframework.stereotype.Component
                public class %sClient implements %s {
                    private final RestClient client;
                    public %sClient(@org.springframework.beans.factory.annotation.Value("${migration.remotes.%s:http://localhost:%d}") String url) {
                        var transport = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(3)).build();
                        var factory = new org.springframework.http.client.JdkClientHttpRequestFactory(transport);
                        factory.setReadTimeout(java.time.Duration.ofSeconds(5));
                        client = RestClient.builder().requestFactory(factory).baseUrl(url).build();
                    }
                %s%s}
                """.formatted(callerPkg, name, name, name, service, port, dto, client));
        Scaffold.java(calleePath, calleePkg, name + "Endpoint", """
                package %s;
                @org.springframework.web.bind.annotation.RestController
                public class %sEndpoint {
                    private final %s target;
                    public %sEndpoint(%s target) { this.target = target; }
                %s%s}
                """.formatted(calleePkg, name, calleeType, name, calleeType, dto, endpoint));
        return callerPkg + "." + name;
    }

    private static String records(List<Route> routes) {
        return java.util.stream.IntStream.range(0, routes.size()).mapToObj(i ->
                "    public record Request%d(%s value) {}\n    public record Response%d(%s value) {}\n"
                        .formatted(i, routes.get(i).argument(), i, routes.get(i).response())).collect(Collectors.joining());
    }
}
