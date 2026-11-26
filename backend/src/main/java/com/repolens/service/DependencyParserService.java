package com.repolens.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.repolens.entity.DependencyEntity;
import com.repolens.entity.RepositoryEntity;
import com.repolens.integration.GithubModels.DependabotAlert;
import com.repolens.integration.GithubModels.SbomWrapper;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

@Service
public class DependencyParserService {

    private static final Logger log = LoggerFactory.getLogger(DependencyParserService.class);
    private static final Pattern REQ_LINE = Pattern.compile("^([A-Za-z0-9_.-]+)\\s*([=<>!~]+\\s*[^;#\\s]+)?");

    private final ObjectMapper objectMapper;

    public DependencyParserService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<DependencyEntity> fromSbom(RepositoryEntity repo, SbomWrapper sbomWrapper) {
        if (sbomWrapper == null || sbomWrapper.sbom() == null || sbomWrapper.sbom().packages() == null) {
            return List.of();
        }
        Map<String, DependencyEntity> dedup = new LinkedHashMap<>();
        String repoRootPurlName = repo.getFullName().toLowerCase();

        for (SbomWrapper.SbomPackage pkg : sbomWrapper.sbom().packages()) {
            if (pkg.name() == null || pkg.name().isBlank()) {
                continue;
            }
            if (pkg.name().toLowerCase().contains(repoRootPurlName)) {
                continue;
            }
            ParsedPurl purl = parsePurl(pkg);
            String ecosystem = purl != null ? purl.ecosystem() : inferEcosystemFromSbomName(pkg.name());
            String pkgName = purl != null ? purl.packageName() : pkg.name();
            String version = pkg.versionInfo() != null && !pkg.versionInfo().isBlank()
                    ? pkg.versionInfo()
                    : (purl != null ? purl.version() : "");
            String manifest = "GitHub Dependency Graph (SBOM)";

            String key = pkgName + "|" + manifest;
            if (!dedup.containsKey(key)) {
                DependencyEntity entity = new DependencyEntity();
                entity.setRepository(repo);
                entity.setPackageName(truncate(pkgName, 290));
                entity.setVersionSpec(truncate(version, 115));
                entity.setEcosystem(truncate(ecosystem, 75));
                entity.setManifestPath(manifest);
                entity.setDependencyType("RUNTIME");
                entity.setVulnerabilityStatus("UNKNOWN");
                dedup.put(key, entity);
            }
        }
        return new ArrayList<>(dedup.values());
    }

    public List<DependencyEntity> parseManifest(RepositoryEntity repo, String path, String base64Content) {
        if (base64Content == null || base64Content.isBlank()) {
            return List.of();
        }
        String cleanBase64 = base64Content.replaceAll("\\s+", "");
        String content = new String(Base64.getDecoder().decode(cleanBase64), StandardCharsets.UTF_8);
        return switch (path) {
            case "package.json" -> parsePackageJson(repo, path, content);
            case "pom.xml" -> parsePomXml(repo, path, content);
            case "requirements.txt" -> parseRequirementsTxt(repo, path, content);
            case "go.mod" -> parseGoMod(repo, path, content);
            case "Cargo.toml" -> parseCargoToml(repo, path, content);
            default -> List.of();
        };
    }

    public void applyDependabotAlerts(List<DependencyEntity> dependencies, List<DependabotAlert> alerts, boolean alertsAccessible) {
        if (!alertsAccessible) {
            for (DependencyEntity dep : dependencies) {
                dep.setVulnerabilityStatus("UNKNOWN");
                dep.setVulnerabilitySummary("Vulnerability status unavailable (GitHub Dependabot alerts not accessible)");
            }
            return;
        }
        Map<String, List<DependabotAlert>> byPackage = new HashMap<>();
        if (alerts != null) {
            for (DependabotAlert alert : alerts) {
                if (alert.dependency() != null && alert.dependency().pkg() != null && alert.dependency().pkg().name() != null) {
                    byPackage.computeIfAbsent(alert.dependency().pkg().name().toLowerCase(), k -> new ArrayList<>())
                            .add(alert);
                }
            }
        }
        for (DependencyEntity dep : dependencies) {
            List<DependabotAlert> matches = byPackage.get(dep.getPackageName().toLowerCase());
            if (matches == null || matches.isEmpty()) {
                dep.setVulnerabilityStatus("NONE_REPORTED");
                dep.setVulnerabilitySummary("No open Dependabot alerts reported");
            } else {
                dep.setVulnerabilityStatus("VULNERABLE");
                DependabotAlert first = matches.get(0);
                String sev = first.securityAdvisory() != null && first.securityAdvisory().severity() != null
                        ? first.securityAdvisory().severity().toUpperCase()
                        : "ALERT";
                String summary = first.securityAdvisory() != null && first.securityAdvisory().summary() != null
                        ? first.securityAdvisory().summary()
                        : "Open Dependabot security advisory";
                dep.setVulnerabilitySummary(truncate(matches.size() + " alert(s) [" + sev + "]: " + summary, 490));
            }
        }
    }

    private List<DependencyEntity> parsePackageJson(RepositoryEntity repo, String path, String content) {
        List<DependencyEntity> list = new ArrayList<>();
        try {
            JsonNode root = objectMapper.readTree(content);
            readJsonDepSection(repo, path, root.get("dependencies"), "RUNTIME", list);
            readJsonDepSection(repo, path, root.get("devDependencies"), "DEVELOPMENT", list);
        } catch (Exception ex) {
            log.debug("Failed to parse package.json for {}: {}", repo.getFullName(), ex.getMessage());
        }
        return list;
    }

    private void readJsonDepSection(RepositoryEntity repo, String path, JsonNode node, String depType, List<DependencyEntity> out) {
        if (node == null || !node.isObject()) {
            return;
        }
        node.fields().forEachRemaining(entry -> {
            DependencyEntity dep = new DependencyEntity();
            dep.setRepository(repo);
            dep.setPackageName(truncate(entry.getKey(), 290));
            dep.setVersionSpec(truncate(entry.getValue().asText(""), 115));
            dep.setEcosystem("npm");
            dep.setManifestPath(path);
            dep.setDependencyType(depType);
            dep.setVulnerabilityStatus("UNKNOWN");
            out.add(dep);
        });
    }

    private List<DependencyEntity> parsePomXml(RepositoryEntity repo, String path, String content) {
        List<DependencyEntity> list = new ArrayList<>();
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setExpandEntityReferences(false);

            Document doc = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));
            NodeList depNodes = doc.getElementsByTagName("dependency");
            Map<String, DependencyEntity> dedup = new LinkedHashMap<>();
            for (int i = 0; i < depNodes.getLength(); i++) {
                if (!(depNodes.item(i) instanceof Element el)) {
                    continue;
                }
                String groupId = childText(el, "groupId");
                String artifactId = childText(el, "artifactId");
                if (groupId == null || artifactId == null) {
                    continue;
                }
                String version = childText(el, "version");
                String scope = childText(el, "scope");
                String pkgName = groupId + ":" + artifactId;
                if (!dedup.containsKey(pkgName)) {
                    DependencyEntity dep = new DependencyEntity();
                    dep.setRepository(repo);
                    dep.setPackageName(truncate(pkgName, 290));
                    dep.setVersionSpec(truncate(version != null ? version : "managed", 115));
                    dep.setEcosystem("Maven");
                    dep.setManifestPath(path);
                    dep.setDependencyType("test".equalsIgnoreCase(scope) ? "DEVELOPMENT" : "RUNTIME");
                    dep.setVulnerabilityStatus("UNKNOWN");
                    dedup.put(pkgName, dep);
                }
            }
            list.addAll(dedup.values());
        } catch (Exception ex) {
            log.debug("Failed to parse pom.xml for {}: {}", repo.getFullName(), ex.getMessage());
        }
        return list;
    }

    private String childText(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagName(tag);
        if (nodes.getLength() == 0) {
            return null;
        }
        String text = nodes.item(0).getTextContent();
        return text != null && !text.isBlank() ? text.trim() : null;
    }

    private List<DependencyEntity> parseRequirementsTxt(RepositoryEntity repo, String path, String content) {
        Map<String, DependencyEntity> dedup = new LinkedHashMap<>();
        for (String rawLine : content.split("\\R")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("-")) {
                continue;
            }
            Matcher matcher = REQ_LINE.matcher(line);
            if (matcher.find()) {
                String name = matcher.group(1);
                String ver = matcher.group(2) != null ? matcher.group(2).trim() : "";
                if (!dedup.containsKey(name)) {
                    DependencyEntity dep = new DependencyEntity();
                    dep.setRepository(repo);
                    dep.setPackageName(truncate(name, 290));
                    dep.setVersionSpec(truncate(ver, 115));
                    dep.setEcosystem("PyPI");
                    dep.setManifestPath(path);
                    dep.setDependencyType("RUNTIME");
                    dep.setVulnerabilityStatus("UNKNOWN");
                    dedup.put(name, dep);
                }
            }
        }
        return new ArrayList<>(dedup.values());
    }

    private List<DependencyEntity> parseGoMod(RepositoryEntity repo, String path, String content) {
        Map<String, DependencyEntity> dedup = new LinkedHashMap<>();
        boolean inRequireBlock = false;
        for (String rawLine : content.split("\\R")) {
            String line = rawLine.trim();
            if (line.startsWith("require (")) {
                inRequireBlock = true;
                continue;
            }
            if (inRequireBlock && line.equals(")")) {
                inRequireBlock = false;
                continue;
            }
            if (line.startsWith("require ") && !line.contains("(")) {
                line = line.substring("require ".length()).trim();
            } else if (!inRequireBlock) {
                continue;
            }
            if (line.isEmpty() || line.startsWith("//")) {
                continue;
            }
            String[] parts = line.split("\\s+");
            if (parts.length >= 2) {
                String name = parts[0];
                String version = parts[1];
                boolean indirect = line.contains("// indirect");
                if (!dedup.containsKey(name)) {
                    DependencyEntity dep = new DependencyEntity();
                    dep.setRepository(repo);
                    dep.setPackageName(truncate(name, 290));
                    dep.setVersionSpec(truncate(version, 115));
                    dep.setEcosystem("Go");
                    dep.setManifestPath(path);
                    dep.setDependencyType(indirect ? "TRANSITIVE" : "RUNTIME");
                    dep.setVulnerabilityStatus("UNKNOWN");
                    dedup.put(name, dep);
                }
            }
        }
        return new ArrayList<>(dedup.values());
    }

    private List<DependencyEntity> parseCargoToml(RepositoryEntity repo, String path, String content) {
        Map<String, DependencyEntity> dedup = new LinkedHashMap<>();
        String section = "";
        for (String rawLine : content.split("\\R")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("[")) {
                section = line;
                continue;
            }
            if (!"[dependencies]".equals(section) && !"[dev-dependencies]".equals(section)) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq > 0) {
                String name = line.substring(0, eq).trim();
                String ver = line.substring(eq + 1).trim().replace("\"", "");
                if (ver.startsWith("{")) {
                    ver = "table-spec";
                }
                if (!dedup.containsKey(name)) {
                    DependencyEntity dep = new DependencyEntity();
                    dep.setRepository(repo);
                    dep.setPackageName(truncate(name, 290));
                    dep.setVersionSpec(truncate(ver, 115));
                    dep.setEcosystem("Cargo");
                    dep.setManifestPath(path);
                    dep.setDependencyType("[dev-dependencies]".equals(section) ? "DEVELOPMENT" : "RUNTIME");
                    dep.setVulnerabilityStatus("UNKNOWN");
                    dedup.put(name, dep);
                }
            }
        }
        return new ArrayList<>(dedup.values());
    }

    private ParsedPurl parsePurl(SbomWrapper.SbomPackage pkg) {
        if (pkg.externalRefs() == null) {
            return null;
        }
        for (Map<String, Object> ref : pkg.externalRefs()) {
            if ("purl".equals(ref.get("referenceType")) && ref.get("referenceLocator") instanceof String locator) {
                // pkg:ecosystem/namespace/name@version
                if (locator.startsWith("pkg:")) {
                    String withoutPrefix = locator.substring(4);
                    int slash = withoutPrefix.indexOf('/');
                    if (slash > 0) {
                        String rawEco = withoutPrefix.substring(0, slash);
                        String rest = withoutPrefix.substring(slash + 1);
                        int q = rest.indexOf('?');
                        if (q >= 0) {
                            rest = rest.substring(0, q);
                        }
                        String ver = "";
                        int at = rest.lastIndexOf('@');
                        if (at > 0) {
                            ver = rest.substring(at + 1);
                            rest = rest.substring(0, at);
                        }
                        rest = rest.replace("%40", "@");
                        return new ParsedPurl(normalizeEcosystem(rawEco), rest, ver);
                    }
                }
            }
        }
        return null;
    }

    private String inferEcosystemFromSbomName(String name) {
        if (name.contains(":")) {
            String prefix = name.substring(0, name.indexOf(':'));
            return normalizeEcosystem(prefix);
        }
        return "Other";
    }

    private String normalizeEcosystem(String raw) {
        return switch (raw.toLowerCase()) {
            case "npm" -> "npm";
            case "maven" -> "Maven";
            case "pypi" -> "PyPI";
            case "golang", "go" -> "Go";
            case "cargo" -> "Cargo";
            case "nuget" -> "NuGet";
            case "rubygems", "gem" -> "RubyGems";
            case "composer" -> "Composer";
            case "actions", "githubactions" -> "GitHub Actions";
            default -> raw;
        };
    }

    private String truncate(String val, int max) {
        if (val == null) {
            return "";
        }
        return val.length() > max ? val.substring(0, max) : val;
    }

    private record ParsedPurl(String ecosystem, String packageName, String version) {}
}
