package com.repolens.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.repolens.entity.DependencyEntity;
import com.repolens.entity.RepositoryEntity;
import com.repolens.integration.GithubModels.DependabotAlert;
import com.repolens.integration.GithubModels.SbomWrapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DependencyParserServiceTest {

    private DependencyParserService parser;
    private RepositoryEntity repo;

    @BeforeEach
    void setUp() {
        parser = new DependencyParserService(new ObjectMapper());
        repo = new RepositoryEntity();
        repo.setFullName("acme/web-app");
    }

    @Test
    void parsesPackageJsonAndAppliesDependabotAlerts() {
        String pkgJson = """
                {
                  "dependencies": { "chart.js": "^4.4.4" },
                  "devDependencies": { "eslint": "^9.0.0" }
                }
                """;
        String b64 = Base64.getEncoder().encodeToString(pkgJson.getBytes(StandardCharsets.UTF_8));
        List<DependencyEntity> deps = parser.parseManifest(repo, "package.json", b64);

        assertThat(deps).hasSize(2);
        assertThat(deps).extracting(DependencyEntity::getEcosystem).containsOnly("npm");
        assertThat(deps).extracting(DependencyEntity::getDependencyType).containsExactlyInAnyOrder("RUNTIME", "DEVELOPMENT");

        DependabotAlert alert = new DependabotAlert(
                1, "open",
                new DependabotAlert.DependencyRef(new DependabotAlert.PackageRef("npm", "chart.js"), "package.json"),
                new DependabotAlert.SecurityAdvisory("high", "Prototype pollution"));
        parser.applyDependabotAlerts(deps, List.of(alert), true);

        DependencyEntity chartDep = deps.stream().filter(d -> d.getPackageName().equals("chart.js")).findFirst().orElseThrow();
        DependencyEntity eslintDep = deps.stream().filter(d -> d.getPackageName().equals("eslint")).findFirst().orElseThrow();
        assertThat(chartDep.getVulnerabilityStatus()).isEqualTo("VULNERABLE");
        assertThat(eslintDep.getVulnerabilityStatus()).isEqualTo("NONE_REPORTED");
    }

    @Test
    void parsesSbomPurlPackages() {
        SbomWrapper sbom = new SbomWrapper(new SbomWrapper.SbomDocument(List.of(
                new SbomWrapper.SbomPackage("com.acme:root", "1.0.0",
                        List.of(Map.of("referenceType", "purl", "referenceLocator", "pkg:maven/org.springframework.boot/spring-boot-starter-web@3.3.5")))
        )));
        List<DependencyEntity> deps = parser.fromSbom(repo, sbom);
        assertThat(deps).hasSize(1);
        assertThat(deps.get(0).getEcosystem()).isEqualTo("Maven");
        assertThat(deps.get(0).getPackageName()).isEqualTo("org.springframework.boot/spring-boot-starter-web");
    }
}
