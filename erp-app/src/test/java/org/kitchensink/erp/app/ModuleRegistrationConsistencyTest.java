// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies reactor, application registration, acyclic module graphs and the documented JPMS graph during Maven tests.
 */
class ModuleRegistrationConsistencyTest {
    /** Checks the live reactor, application wiring, and dependency document. */
    @Test
    void currentRegistrationMatchesDocumentedGraph() throws IOException {
        List<String> diagnostics = RegistrationVerifier.verify(readRepositoryFiles(repositoryRoot()));
        assertTrue(diagnostics.isEmpty(), () -> "Module registration is inconsistent:\n"
                + String.join(System.lineSeparator(), diagnostics));
    }

    /** Checks that a consistent module-registration fixture passes. */
    @Test
    void acceptsValidFixture() {
        List<String> diagnostics = RegistrationVerifier.verify(validFixture());
        assertTrue(diagnostics.isEmpty(), () -> String.join(System.lineSeparator(), diagnostics));
    }

    /** Checks that a missing direct application dependency gets a useful diagnostic. */
    @Test
    void reportsMissingApplicationMavenDependency() {
        RegistrationFiles fixture = validFixture();
        String appPom = appPom("erp-platform");
        Map<String, String> modulePoms = new LinkedHashMap<>(fixture.modulePoms());
        modulePoms.put("erp-app", appPom);
        RegistrationFiles missingFoundation = new RegistrationFiles(fixture.reactorPom(), appPom, modulePoms,
                fixture.moduleDescriptors(), fixture.applicationSource(), fixture.dependencyDocumentation());

        List<String> diagnostics = RegistrationVerifier.verify(missingFoundation);
        assertTrue(diagnostics.stream().anyMatch(message -> message.contains("erp-foundation")
                        && message.contains("no direct first-party dependency")),
                () -> String.join(System.lineSeparator(), diagnostics));
    }

    /** Checks that a documented edge omitted from a module descriptor is identified. */
    @Test
    void reportsMismatchedDocumentedEdge() {
        RegistrationFiles fixture = validFixture();
        String incorrectDocumentation = fixture.dependencyDocumentation()
                .replace("| platform | foundation |", "| platform | none |");
        RegistrationFiles mismatched = new RegistrationFiles(fixture.reactorPom(), fixture.appPom(),
                fixture.modulePoms(), fixture.moduleDescriptors(), fixture.applicationSource(), incorrectDocumentation);

        List<String> diagnostics = RegistrationVerifier.verify(mismatched);
        assertTrue(diagnostics.stream().anyMatch(message -> message.contains("platform")
                        && message.contains("docs/module-dependencies.md")),
                () -> String.join(System.lineSeparator(), diagnostics));
    }

    /** Checks that every exported app dependency configuration is imported by the composition root. */
    @Test
    void reportsMissingApplicationConfigurationImport() {
        RegistrationFiles fixture = validFixture();
        String sourceWithoutImport = fixture.applicationSource()
                .replace("@Import({PlatformConfiguration.class})", "@Import({})");
        RegistrationFiles missingConfiguration = new RegistrationFiles(fixture.reactorPom(), fixture.appPom(),
                fixture.modulePoms(), fixture.moduleDescriptors(), sourceWithoutImport,
                fixture.dependencyDocumentation());

        List<String> diagnostics = RegistrationVerifier.verify(missingConfiguration);
        assertTrue(diagnostics.stream().anyMatch(message -> message.contains("PlatformConfiguration")
                        && message.contains("@Import")),
                () -> String.join(System.lineSeparator(), diagnostics));
    }

    /** Checks both live declared dependency graphs independently of documentation consistency. */
    @Test
    void currentMavenAndJpmsGraphsAreAcyclic() throws IOException {
        List<String> diagnostics = RegistrationVerifier.cycleDiagnostics(readRepositoryFiles(repositoryRoot()));
        assertTrue(diagnostics.isEmpty(), () -> String.join(System.lineSeparator(), diagnostics));
    }

    /** Checks that deterministic acyclic Maven and JPMS graph fixtures are accepted. */
    @Test
    void acceptsAcyclicMavenAndJpmsFixtures() {
        assertTrue(RegistrationVerifier.cycleDiagnostics(validFixture()).isEmpty());
    }

    /** Checks that a Maven POM dependency cycle reports the involved artifacts. */
    @Test
    void reportsMavenDependencyCycleFixture() {
        RegistrationFiles fixture = validFixture();
        Map<String, String> modulePoms = new LinkedHashMap<>(fixture.modulePoms());
        modulePoms.put("erp-platform", appPom("erp-foundation", "erp-app"));
        RegistrationFiles cyclic = new RegistrationFiles(fixture.reactorPom(), fixture.appPom(), modulePoms,
                fixture.moduleDescriptors(), fixture.applicationSource(), fixture.dependencyDocumentation());

        List<String> diagnostics = RegistrationVerifier.cycleDiagnostics(cyclic);
        assertTrue(diagnostics.stream().anyMatch(message -> message.contains("Maven dependency cycle")
                        && message.contains("erp-app") && message.contains("erp-platform")),
                () -> String.join(System.lineSeparator(), diagnostics));
    }

    /** Checks that a JPMS requires cycle reports the involved named modules. */
    @Test
    void reportsJpmsRequiresCycleFixture() {
        RegistrationFiles fixture = validFixture();
        Map<String, String> descriptors = new LinkedHashMap<>(fixture.moduleDescriptors());
        descriptors.put("erp-platform", """
                module org.kitchensink.erp.platform {
                    requires org.kitchensink.erp.foundation;
                    requires org.kitchensink.erp.app;
                    exports org.kitchensink.erp.platform.api;
                    exports org.kitchensink.erp.platform.config;
                }
                """);
        String documentation = fixture.dependencyDocumentation()
                .replace("| platform | foundation |", "| platform | app, foundation |");
        RegistrationFiles cyclic = new RegistrationFiles(fixture.reactorPom(), fixture.appPom(),
                fixture.modulePoms(), descriptors, fixture.applicationSource(), documentation);

        List<String> diagnostics = RegistrationVerifier.cycleDiagnostics(cyclic);
        assertTrue(diagnostics.stream().anyMatch(message -> message.contains("JPMS requires cycle")
                        && message.contains("erp-app") && message.contains("erp-platform")),
                () -> String.join(System.lineSeparator(), diagnostics));
    }

    private static RegistrationFiles readRepositoryFiles(Path root) throws IOException {
        String reactorPom = read(root.resolve("pom.xml"));
        Map<String, String> poms = new LinkedHashMap<>();
        Map<String, String> descriptors = new LinkedHashMap<>();
        for (String module : RegistrationVerifier.reactorModules(reactorPom)) {
            Path pom = root.resolve(module).resolve("pom.xml");
            poms.put(module, Files.isRegularFile(pom) ? read(pom) : "");
            Path descriptor = root.resolve(module).resolve("src/main/java/module-info.java");
            descriptors.put(module, Files.isRegularFile(descriptor) ? read(descriptor) : "");
        }
        return new RegistrationFiles(reactorPom, read(root.resolve("erp-app/pom.xml")), poms, descriptors,
                read(root.resolve("erp-app/src/main/java/org/kitchensink/erp/app/KitchenSinkApplication.java")),
                read(root.resolve("docs/module-dependencies.md")));
    }

    private static Path repositoryRoot() {
        Path current = Path.of("").toAbsolutePath().normalize();
        while (current != null) {
            if (Files.isRegularFile(current.resolve("pom.xml"))
                    && Files.isRegularFile(current.resolve("erp-app/pom.xml"))
                    && Files.isRegularFile(current.resolve("docs/module-dependencies.md"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Could not locate the KitchenSink repository root from the Maven test directory");
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static RegistrationFiles validFixture() {
        String reactorPom = """
                <project><modules>
                  <module>erp-app</module>
                  <module>erp-acceptance-tests</module>
                  <module>erp-platform</module>
                  <module>erp-foundation</module>
                </modules></project>
                """;
        Map<String, String> descriptors = Map.of(
                "erp-foundation", """
                        module org.kitchensink.erp.foundation {
                            exports org.kitchensink.erp.foundation.api;
                        }
                        """,
                "erp-platform", """
                        module org.kitchensink.erp.platform {
                            requires org.kitchensink.erp.foundation;
                            exports org.kitchensink.erp.platform.api;
                            exports org.kitchensink.erp.platform.config;
                        }
                        """,
                "erp-app", """
                        module org.kitchensink.erp.app {
                            requires org.kitchensink.erp.foundation;
                            requires org.kitchensink.erp.platform;
                        }
                        """,
                "erp-acceptance-tests", """
                        module org.kitchensink.erp.acceptance.tests {
                            requires org.kitchensink.erp.app;
                        }
                        """);
        String applicationSource = """
                import org.kitchensink.erp.platform.config.PlatformConfiguration;
                import org.springframework.context.annotation.Import;
                @Import({PlatformConfiguration.class})
                class KitchenSinkApplication {}
                """;
        String dependencyDocumentation = """
                ## Registered runtime graph
                | Module | Direct first-party dependencies |
                | --- | --- |
                | foundation | none |
                | platform | foundation |
                | app | foundation, platform |
                | acceptance-tests | app |
                ## Standalone modules
                """;
        Map<String, String> poms = Map.of(
                "erp-foundation", appPom(),
                "erp-platform", appPom("erp-foundation"),
                "erp-app", appPom("erp-foundation", "erp-platform"),
                "erp-acceptance-tests", appPom("erp-app"));
        return new RegistrationFiles(reactorPom, appPom("erp-foundation", "erp-platform"), poms, descriptors,
                applicationSource, dependencyDocumentation);
    }

    private static String appPom(String... dependencies) {
        StringBuilder pom = new StringBuilder("<project><dependencies>");
        for (String dependency : dependencies) {
            pom.append("<dependency><groupId>org.kitchensink.erp</groupId><artifactId>")
                    .append(dependency)
                    .append("</artifactId></dependency>");
        }
        return pom.append("</dependencies></project>").toString();
    }

    private record RegistrationFiles(String reactorPom, String appPom, Map<String, String> modulePoms,
                                     Map<String, String> moduleDescriptors, String applicationSource,
                                     String dependencyDocumentation) {
    }

    private static final class RegistrationVerifier {
        private static final String FIRST_PARTY_MODULE_PREFIX = "org.kitchensink.erp.";
        private static final Pattern REACTOR_MODULE = Pattern.compile("<module\\s*>\\s*([^<]+?)\\s*</module>");
        private static final Pattern MODULE_DECLARATION = Pattern.compile(
                "(?m)^\\s*module\\s+([A-Za-z0-9_.]+)\\s*\\{");
        private static final Pattern MODULE_REQUIRE = Pattern.compile(
                "(?m)^\\s*requires(?:\\s+(?:transitive|static))*\\s+([A-Za-z0-9_.]+)\\s*;");
        private static final Pattern PACKAGE_EXPORT = Pattern.compile(
                "(?m)^\\s*exports\\s+([A-Za-z0-9_.]+)\\s*;");
        private static final Pattern DEPENDENCY_BLOCK = Pattern.compile("<dependency\\s*>(.*?)</dependency>",
                Pattern.DOTALL);
        private static final Pattern DOCUMENTATION_ROW = Pattern.compile(
                "(?m)^\\s*\\|\\s*([^|]+?)\\s*\\|\\s*([^|]+?)\\s*\\|\\s*$");
        private static final Pattern CONFIG_IMPORT = Pattern.compile(
                "(?m)^\\s*import\\s+(org\\.kitchensink\\.erp\\.[A-Za-z0-9_]+\\.config)\\."
                        + "([A-Za-z_$][A-Za-z0-9_$]*);\\s*$");
        private static final Pattern SPRING_IMPORT = Pattern.compile(
                "@Import\\s*\\(\\s*\\{([^}]*)}\\s*\\)");
        private static final Pattern IMPORTED_CLASS = Pattern.compile("([A-Za-z_$][A-Za-z0-9_$]*)\\s*\\.class");

        private RegistrationVerifier() {
        }

        private static List<String> reactorModules(String reactorPom) {
            List<String> modules = new ArrayList<>();
            Matcher matcher = REACTOR_MODULE.matcher(reactorPom);
            while (matcher.find()) {
                modules.add(matcher.group(1).trim());
            }
            return modules;
        }

        private static List<String> verify(RegistrationFiles files) {
            List<String> diagnostics = new ArrayList<>();
            List<String> reactorModules = reactorModules(files.reactorPom());
            if (reactorModules.isEmpty()) {
                diagnostics.add("Root `pom.xml` has no Maven reactor `<module>` entries.");
            }

            Set<String> reactorProjects = new TreeSet<>();
            Map<String, String> moduleNamesByProject = new TreeMap<>();
            Map<String, String> projectsByModuleName = new TreeMap<>();
            Map<String, String> descriptorsByProject = new TreeMap<>();
            Map<String, Set<String>> dependenciesByProject = new TreeMap<>();
            Map<String, Set<String>> configPackagesByProject = new TreeMap<>();
            Set<String> uniqueModulePaths = new TreeSet<>();

            for (String modulePath : reactorModules) {
                if (!uniqueModulePaths.add(modulePath)) {
                    diagnostics.add("Root `pom.xml` registers Maven module path `" + modulePath + "` more than once.");
                    continue;
                }
                String project = projectName(modulePath, diagnostics);
                if (project.isEmpty()) {
                    continue;
                }
                reactorProjects.add(project);
                String descriptor = files.moduleDescriptors().get(modulePath);
                if (descriptor == null || descriptor.isBlank()) {
                    diagnostics.add("Registered reactor module `" + modulePath
                            + "` is missing `src/main/java/module-info.java`.");
                    continue;
                }
                Matcher declaration = MODULE_DECLARATION.matcher(descriptor);
                if (!declaration.find()) {
                    diagnostics.add("Registered reactor module `" + modulePath
                            + "` has no parseable JPMS `module` declaration.");
                    continue;
                }
                String moduleName = declaration.group(1);
                String priorProject = projectsByModuleName.putIfAbsent(moduleName, project);
                if (priorProject != null) {
                    diagnostics.add("JPMS module `" + moduleName + "` is declared by both `erp-" + priorProject
                            + "` and `" + modulePath + "`.");
                }
                moduleNamesByProject.put(project, moduleName);
                descriptorsByProject.put(project, descriptor);
            }

            for (Map.Entry<String, String> module : descriptorsByProject.entrySet()) {
                String project = module.getKey();
                String descriptor = module.getValue();
                String moduleName = moduleNamesByProject.get(project);
                Set<String> dependencies = new TreeSet<>();
                Matcher requirement = MODULE_REQUIRE.matcher(descriptor);
                while (requirement.find()) {
                    String requiredModule = requirement.group(1);
                    if (!requiredModule.startsWith(FIRST_PARTY_MODULE_PREFIX)) {
                        continue;
                    }
                    String dependencyProject = projectsByModuleName.get(requiredModule);
                    if (dependencyProject == null) {
                        diagnostics.add("JPMS module `" + moduleName + "` requires first-party module `"
                                + requiredModule + "`, which is not registered in the root reactor.");
                    } else {
                        dependencies.add(dependencyProject);
                    }
                }
                dependenciesByProject.put(project, dependencies);

                Set<String> configPackages = new TreeSet<>();
                Matcher exportedPackage = PACKAGE_EXPORT.matcher(descriptor);
                while (exportedPackage.find()) {
                    String packageName = exportedPackage.group(1);
                    if (packageName.endsWith(".config")) {
                        configPackages.add(packageName);
                    }
                }
                configPackagesByProject.put(project, configPackages);
            }

            diagnostics.addAll(cycleDiagnostics(files));

            if (!"org.kitchensink.erp.app".equals(moduleNamesByProject.get("app"))) {
                diagnostics.add("Root project `erp-app` must declare JPMS module `org.kitchensink.erp.app`.");
            }

            for (String descriptorPath : files.moduleDescriptors().keySet()) {
                if (!uniqueModulePaths.contains(descriptorPath)) {
                    diagnostics.add("JPMS descriptor `" + descriptorPath
                            + "` is supplied for a module not registered in root `pom.xml`.");
                }
            }

            Map<String, Set<String>> documentedGraph = documentedGraph(files.dependencyDocumentation(), diagnostics);
            for (String project : reactorProjects) {
                if (!documentedGraph.containsKey(project)) {
                    diagnostics.add("Registered Maven module `erp-" + project
                            + "` has no row in `docs/module-dependencies.md`.");
                    continue;
                }
                Set<String> declaredDependencies = dependenciesByProject.getOrDefault(project, Set.of());
                Set<String> documentedDependencies = documentedGraph.get(project);
                reportEdgeDifference(project, declaredDependencies, documentedDependencies, diagnostics);
            }
            for (String documentedProject : documentedGraph.keySet()) {
                if (!reactorProjects.contains(documentedProject)) {
                    diagnostics.add("`docs/module-dependencies.md` documents module `" + documentedProject
                            + "`, but it is not registered in the root Maven reactor.");
                }
                for (String dependency : documentedGraph.get(documentedProject)) {
                    if (!reactorProjects.contains(dependency)) {
                        diagnostics.add("`docs/module-dependencies.md` lists `erp-" + documentedProject
                                + "` -> `erp-" + dependency + "`, but that dependency is not registered in the root reactor.");
                    }
                }
            }

            Set<String> appMavenDependencies = appDependencies(files.appPom(), diagnostics);
            for (String dependency : appMavenDependencies) {
                if (!reactorProjects.contains(dependency)) {
                    diagnostics.add("`erp-app/pom.xml` directly depends on `erp-" + dependency
                            + "`, which is not registered in the root Maven reactor.");
                }
            }
            Set<String> appModuleDependencies = dependenciesByProject.getOrDefault("app", Set.of());
            for (String dependency : difference(appModuleDependencies, appMavenDependencies)) {
                diagnostics.add("App `module-info.java` requires `" + moduleNamesByProject.getOrDefault(dependency,
                        FIRST_PARTY_MODULE_PREFIX + dependency) + "` (`erp-" + dependency
                        + "`), but `erp-app/pom.xml` has no direct first-party dependency.");
            }
            for (String dependency : difference(appMavenDependencies, appModuleDependencies)) {
                diagnostics.add("`erp-app/pom.xml` declares first-party dependency `erp-" + dependency
                        + "`, but app `module-info.java` does not require its JPMS module.");
            }

            verifyConfigurationImports(files.applicationSource(), reactorProjects, appMavenDependencies,
                    appModuleDependencies, documentedGraph.getOrDefault("app", Set.of()),
                    configPackagesByProject, diagnostics);

            return List.copyOf(new TreeSet<>(diagnostics));
        }

        private static String projectName(String modulePath, List<String> diagnostics) {
            if (!modulePath.startsWith("erp-") || modulePath.length() == "erp-".length()
                    || modulePath.contains("/")) {
                diagnostics.add("Root Maven module path `" + modulePath + "` must use the `erp-<module>` naming convention.");
                return "";
            }
            return modulePath.substring("erp-".length());
        }

        private static Map<String, Set<String>> documentedGraph(String documentation, List<String> diagnostics) {
            String heading = "## Registered runtime graph";
            int start = documentation.indexOf(heading);
            if (start < 0) {
                diagnostics.add("`docs/module-dependencies.md` is missing the `Registered runtime graph` section.");
                return Map.of();
            }
            int nextSection = documentation.indexOf("\n## ", start + heading.length());
            String section = documentation.substring(start, nextSection < 0 ? documentation.length() : nextSection);
            Map<String, Set<String>> graph = new TreeMap<>();
            Matcher row = DOCUMENTATION_ROW.matcher(section);
            while (row.find()) {
                String project = row.group(1).trim();
                if (project.equalsIgnoreCase("Module") || project.matches("-+")) {
                    continue;
                }
                Set<String> dependencies = new TreeSet<>();
                String cell = row.group(2).trim();
                if (!cell.equalsIgnoreCase("none") && !cell.isEmpty()) {
                    for (String dependency : cell.split(",")) {
                        String name = dependency.trim();
                        if (!name.isEmpty() && !dependencies.add(name)) {
                            diagnostics.add("`docs/module-dependencies.md` repeats dependency `" + name
                                    + "` in the `" + project + "` row.");
                        }
                    }
                }
                if (graph.putIfAbsent(project, dependencies) != null) {
                    diagnostics.add("`docs/module-dependencies.md` has more than one graph row for `" + project + "`.");
                }
            }
            return graph;
        }

        private static void reportEdgeDifference(String project, Set<String> declared,
                                                 Set<String> documented, List<String> diagnostics) {
            for (String dependency : difference(declared, documented)) {
                diagnostics.add("JPMS module `erp-" + project + "` requires `erp-" + dependency
                        + "`, but that edge is missing from `docs/module-dependencies.md`.");
            }
            for (String dependency : difference(documented, declared)) {
                diagnostics.add("`docs/module-dependencies.md` lists `erp-" + project + "` -> `erp-"
                        + dependency + "`, but the module descriptor does not require it.");
            }
        }

        private static Set<String> appDependencies(String appPom, List<String> diagnostics) {
            Set<String> dependencies = new TreeSet<>();
            Matcher dependencyBlock = DEPENDENCY_BLOCK.matcher(appPom);
            while (dependencyBlock.find()) {
                String block = dependencyBlock.group(1);
                String groupId = element("groupId", block);
                String artifactId = element("artifactId", block);
                if (!"org.kitchensink.erp".equals(groupId)) {
                    continue;
                }
                if (!artifactId.startsWith("erp-") || artifactId.length() == "erp-".length()) {
                    diagnostics.add("`erp-app/pom.xml` has an invalid first-party artifactId `" + artifactId + "`.");
                    continue;
                }
                String project = artifactId.substring("erp-".length());
                if (!dependencies.add(project)) {
                    diagnostics.add("`erp-app/pom.xml` declares first-party dependency `" + artifactId + "` more than once.");
                }
            }
            return dependencies;
        }

        private static List<String> cycleDiagnostics(RegistrationFiles files) {
            List<String> diagnostics = new ArrayList<>();
            List<String> modulePaths = reactorModules(files.reactorPom());
            Set<String> projects = new TreeSet<>();
            Map<String, String> projectsByModuleName = new TreeMap<>();
            Map<String, String> descriptorsByProject = new TreeMap<>();
            Map<String, Set<String>> mavenGraph = new TreeMap<>();

            for (String modulePath : modulePaths) {
                String project = modulePath.startsWith("erp-")
                        ? modulePath.substring("erp-".length()) : "";
                if (project.isEmpty()) {
                    continue;
                }
                projects.add(project);
                String descriptor = files.moduleDescriptors().get(modulePath);
                if (descriptor != null && !descriptor.isBlank()) {
                    Matcher declaration = MODULE_DECLARATION.matcher(descriptor);
                    if (declaration.find()) {
                        String moduleName = declaration.group(1);
                        projectsByModuleName.put(moduleName, project);
                        descriptorsByProject.put(project, descriptor);
                    }
                }
                String pom = files.modulePoms().get(modulePath);
                mavenGraph.put(project, projectDependencies(pom));
            }

            Map<String, Set<String>> jpmsGraph = new TreeMap<>();
            for (String project : projects) {
                Set<String> dependencies = new TreeSet<>();
                String descriptor = descriptorsByProject.get(project);
                if (descriptor != null) {
                    Matcher requirement = MODULE_REQUIRE.matcher(descriptor);
                    while (requirement.find()) {
                        String moduleName = requirement.group(1);
                        if (!moduleName.startsWith(FIRST_PARTY_MODULE_PREFIX)) {
                            continue;
                        }
                        String dependency = projectsByModuleName.get(moduleName);
                        if (dependency != null) {
                            dependencies.add(dependency);
                        }
                    }
                }
                jpmsGraph.put(project, dependencies);
            }

            List<String> mavenCycle = dependencyCycle(mavenGraph);
            if (!mavenCycle.isEmpty()) {
                diagnostics.add("Maven dependency cycle: " + artifactCycle(mavenCycle));
            }
            List<String> jpmsCycle = dependencyCycle(jpmsGraph);
            if (!jpmsCycle.isEmpty()) {
                diagnostics.add("JPMS requires cycle: " + artifactCycle(jpmsCycle));
            }
            return List.copyOf(diagnostics);
        }

        private static Set<String> projectDependencies(String pom) {
            Set<String> dependencies = new TreeSet<>();
            if (pom == null || pom.isBlank()) {
                return dependencies;
            }
            Matcher dependencyBlock = DEPENDENCY_BLOCK.matcher(pom);
            while (dependencyBlock.find()) {
                String block = dependencyBlock.group(1);
                String groupId = element("groupId", block);
                String artifactId = element("artifactId", block);
                if (("org.kitchensink.erp".equals(groupId) || groupId.isBlank())
                        && artifactId.startsWith("erp-") && artifactId.length() > "erp-".length()) {
                    dependencies.add(artifactId.substring("erp-".length()));
                }
            }
            return dependencies;
        }

        private static List<String> dependencyCycle(Map<String, Set<String>> graph) {
            Map<String, Integer> state = new TreeMap<>();
            List<String> stack = new ArrayList<>();
            for (String project : new TreeSet<>(graph.keySet())) {
                List<String> cycle = new ArrayList<>();
                if (visit(project, graph, state, stack, cycle)) {
                    return cycle;
                }
            }
            return List.of();
        }

        private static boolean visit(String project, Map<String, Set<String>> graph,
                                     Map<String, Integer> state, List<String> stack, List<String> cycle) {
            state.put(project, 1);
            stack.add(project);
            for (String dependency : new TreeSet<>(graph.getOrDefault(project, Set.of()))) {
                if (!graph.containsKey(dependency)) {
                    continue;
                }
                Integer dependencyState = state.get(dependency);
                if (dependencyState != null && dependencyState == 1) {
                    int cycleStart = stack.indexOf(dependency);
                    cycle.addAll(stack.subList(cycleStart, stack.size()));
                    cycle.add(dependency);
                    return true;
                }
                if (dependencyState == null && visit(dependency, graph, state, stack, cycle)) {
                    return true;
                }
            }
            stack.remove(stack.size() - 1);
            state.put(project, 2);
            return false;
        }

        private static String artifactCycle(List<String> cycle) {
            return String.join(" -> ", cycle.stream().map(project -> "erp-" + project).toList());
        }

        private static String element(String name, String xml) {
            Pattern element = Pattern.compile("<" + name + "\\s*>\\s*([^<]+?)\\s*</" + name + "\\s*>");
            Matcher matcher = element.matcher(xml);
            return matcher.find() ? matcher.group(1).trim() : "";
        }

        private static void verifyConfigurationImports(String applicationSource, Set<String> reactorProjects,
                                                        Set<String> appMavenDependencies,
                                                        Set<String> appModuleDependencies,
                                                        Set<String> appDocumentedDependencies,
                                                        Map<String, Set<String>> configPackagesByProject,
                                                        List<String> diagnostics) {
            Map<String, String> importedConfigurations = new TreeMap<>();
            Matcher configurationImport = CONFIG_IMPORT.matcher(applicationSource);
            while (configurationImport.find()) {
                String packageName = configurationImport.group(1);
                String className = configurationImport.group(2);
                String previousPackage = importedConfigurations.putIfAbsent(className, packageName);
                if (previousPackage != null) {
                    diagnostics.add("Application configuration type `" + className
                            + "` is imported from more than one package.");
                }
            }

            Matcher springImport = SPRING_IMPORT.matcher(applicationSource);
            if (!springImport.find()) {
                diagnostics.add("`KitchenSinkApplication` is missing an explicit Spring `@Import({...})` configuration list.");
                return;
            }
            Set<String> importedTypes = new TreeSet<>();
            Matcher importedType = IMPORTED_CLASS.matcher(springImport.group(1));
            while (importedType.find()) {
                importedTypes.add(importedType.group(1));
            }
            while (springImport.find()) {
                diagnostics.add("`KitchenSinkApplication` has multiple Spring `@Import({...})` declarations; "
                        + "keep module configuration in one explicit list.");
            }

            for (String className : importedConfigurations.keySet()) {
                if (!importedTypes.contains(className)) {
                    diagnostics.add("Application configuration type `" + className
                            + "` is imported in Java but missing from `KitchenSinkApplication @Import`.");
                }
            }

            Map<String, String> packageOwners = new TreeMap<>();
            for (Map.Entry<String, Set<String>> module : configPackagesByProject.entrySet()) {
                for (String packageName : module.getValue()) {
                    String previousOwner = packageOwners.putIfAbsent(packageName, module.getKey());
                    if (previousOwner != null) {
                        diagnostics.add("Configuration package `" + packageName + "` is exported by both `erp-"
                                + previousOwner + "` and `erp-" + module.getKey() + "`.");
                    }
                }
            }

            Set<String> importedModules = new TreeSet<>();
            for (String className : importedTypes) {
                String packageName = importedConfigurations.get(className);
                if (packageName == null) {
                    diagnostics.add("`KitchenSinkApplication @Import` references `" + className
                            + "`, but no matching first-party configuration import exists.");
                    continue;
                }
                String project = packageOwners.get(packageName);
                if (project == null) {
                    diagnostics.add("Application configuration type `" + className + "` comes from `" + packageName
                            + "`, which is not exported by a registered reactor module.");
                    continue;
                }
                importedModules.add(project);
                if (!reactorProjects.contains(project)) {
                    diagnostics.add("Application imports configuration from unregistered module `erp-" + project + "`.");
                }
                if (!appMavenDependencies.contains(project)) {
                    diagnostics.add("Application imports `" + className + "` from `erp-" + project
                            + "`, but `erp-app/pom.xml` has no direct dependency.");
                }
                if (!appModuleDependencies.contains(project)) {
                    diagnostics.add("Application imports `" + className + "` from `erp-" + project
                            + "`, but app `module-info.java` does not require it.");
                }
                if (!appDocumentedDependencies.contains(project)) {
                    diagnostics.add("Application imports `" + className + "` from `erp-" + project
                            + "`, but the `app` row in `docs/module-dependencies.md` omits it.");
                }
            }

            Set<String> expectedConfigurationModules = new TreeSet<>();
            for (String dependency : appModuleDependencies) {
                if (!configPackagesByProject.getOrDefault(dependency, Set.of()).isEmpty()) {
                    expectedConfigurationModules.add(dependency);
                }
            }
            for (String missing : difference(expectedConfigurationModules, importedModules)) {
                diagnostics.add("App registers `erp-" + missing + "`, which exports a configuration package, "
                        + "but `KitchenSinkApplication @Import` does not include that module configuration.");
            }
            for (String extra : difference(importedModules, expectedConfigurationModules)) {
                diagnostics.add("`KitchenSinkApplication @Import` includes configuration from `erp-" + extra
                        + "`, but the app module does not declare it as a dependency with an exported config package.");
            }
        }

        private static Set<String> difference(Set<String> left, Set<String> right) {
            Set<String> result = new TreeSet<>(left);
            result.removeAll(right);
            return result;
        }
    }
}