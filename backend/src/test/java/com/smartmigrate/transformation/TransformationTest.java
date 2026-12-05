package com.smartmigrate.transformation;

import com.smartmigrate.analysis.SourceAnalyzer;
import com.smartmigrate.decomposition.Planner;
import com.smartmigrate.project.Models.Group;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class TransformationTest {
    @TempDir Path out;
    private final Path demo = Path.of("..", "demo", "smart-postal-demo");
    private final SourceAnalyzer analyzer = new SourceAnalyzer();
    private final Planner planner = new Planner();

    @Test void classifiesComponentsAndFindsCrossDomainDependency() throws Exception {
        var scan = analyzer.scan(demo);
        assertThat(scan.analysis().components()).extracting(c -> c.kind())
                .contains("CONTROLLER", "SERVICE", "REPOSITORY", "ENTITY");
        var proposal = planner.propose(scan.analysis());
        assertThat(proposal.groups()).extracting(Group::name).containsExactly("billing-service", "shipment-service");
        assertThat(proposal.crossings()).singleElement().satisfies(edge -> {
            assertThat(edge.from()).endsWith("BillingService");
            assertThat(edge.to()).endsWith("ShipmentLookup");
        });
        assertThat(proposal.crossWeight()).isPositive();
    }

    @Test void validatesChangedNamesAndMembershipsAndRejectsDuplicates() throws Exception {
        var analysis = analyzer.scan(demo).analysis();
        var groups = planner.propose(analysis).groups();
        var billing = new ArrayList<>(groups.get(0).components());
        var shipment = new ArrayList<>(groups.get(1).components());
        shipment.add(billing.remove(0));
        var changed = List.of(new Group("invoice-service", billing), new Group("delivery-service", shipment));
        assertThat(planner.validate(analysis, changed, true).approved()).isTrue();
        assertThatThrownBy(() -> planner.validate(analysis, List.of(groups.get(0), groups.get(0)), true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void generatesIndependentProjectsWithRewrittenAstAndRestBridge() throws Exception {
        var scan = analyzer.scan(demo);
        var plan = planner.validate(scan.analysis(), planner.propose(scan.analysis()).groups(), true);
        var result = new Transformer().generate(scan, plan, out);
        assertThat(result.services()).containsExactly("billing-service", "shipment-service");
        assertThat(result.notes()).anyMatch(n -> n.startsWith("REST |"));
        for (String name : result.services()) {
            assertThat(out.resolve(name).resolve("pom.xml")).isRegularFile();
            assertThat(out.resolve(name).resolve("src/main/resources/application.yml")).isRegularFile();
        }
        var base = out.resolve("billing-service/src/main/java/migrated/service_billing_service");
        String billing = Files.readString(base.resolve("com/smartpostal/demo/billing/BillingService.java"));
        assertThat(billing).contains("package migrated.service_billing_service.com.smartpostal.demo.billing;",
                "migrated.service_billing_service.bridge.Bridge1 shipments").doesNotContain("import com.smartpostal.demo.shipment");
        assertThat(base.resolve("bridge/Bridge1Client.java")).isRegularFile();
        String lookup = Files.readString(out.resolve("shipment-service/src/main/java/migrated/service_shipment_service/com/smartpostal/demo/shipment/ShipmentService.java"));
        assertThat(lookup).contains("import migrated.service_shipment_service.com.smartpostal.demo.shipment.model.Shipment;");
        assertThat(Files.readString(demo.resolve("src/main/java/com/smartpostal/demo/billing/BillingService.java")))
                .contains("import com.smartpostal.demo.shipment.persistence.ShipmentLookup;");
    }

    @Test void distinguishesUnsupportedRepositoryReference() throws Exception {
        var scan = analyzer.scan(demo);
        var groups = planner.propose(scan.analysis()).groups();
        var billing = new ArrayList<>(groups.get(0).components());
        var shipment = new ArrayList<>(groups.get(1).components());
        String repository = shipment.stream().filter(c -> c.endsWith(".ShipmentJpaRepository")).findFirst().orElseThrow();
        shipment.remove(repository);
        billing.add(repository);
        var plan = planner.validate(scan.analysis(), List.of(new Group("billing-service", billing),
                new Group("shipment-service", shipment)), true);
        var result = new Transformer().generate(scan, plan, out);
        assertThat(result.notes()).anyMatch(n -> n.startsWith("À corriger") && n.contains(repository));
    }
}
