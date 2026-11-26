package com.repolens.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "dependencies")
public class DependencyEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "repository_id", nullable = false)
    private RepositoryEntity repository;

    @Column(name = "package_name", nullable = false, length = 300)
    private String packageName;

    @Column(name = "version_spec", length = 120)
    private String versionSpec;

    @Column(name = "ecosystem", nullable = false, length = 80)
    private String ecosystem;

    @Column(name = "manifest_path", nullable = false, length = 400)
    private String manifestPath;

    @Column(name = "dependency_type", nullable = false, length = 40)
    private String dependencyType = "RUNTIME";

    @Column(name = "vulnerability_status", nullable = false, length = 40)
    private String vulnerabilityStatus = "UNKNOWN";

    @Column(name = "vulnerability_summary", length = 500)
    private String vulnerabilitySummary;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public RepositoryEntity getRepository() {
        return repository;
    }

    public void setRepository(RepositoryEntity repository) {
        this.repository = repository;
    }

    public String getPackageName() {
        return packageName;
    }

    public void setPackageName(String packageName) {
        this.packageName = packageName;
    }

    public String getVersionSpec() {
        return versionSpec;
    }

    public void setVersionSpec(String versionSpec) {
        this.versionSpec = versionSpec;
    }

    public String getEcosystem() {
        return ecosystem;
    }

    public void setEcosystem(String ecosystem) {
        this.ecosystem = ecosystem;
    }

    public String getManifestPath() {
        return manifestPath;
    }

    public void setManifestPath(String manifestPath) {
        this.manifestPath = manifestPath;
    }

    public String getDependencyType() {
        return dependencyType;
    }

    public void setDependencyType(String dependencyType) {
        this.dependencyType = dependencyType;
    }

    public String getVulnerabilityStatus() {
        return vulnerabilityStatus;
    }

    public void setVulnerabilityStatus(String vulnerabilityStatus) {
        this.vulnerabilityStatus = vulnerabilityStatus;
    }

    public String getVulnerabilitySummary() {
        return vulnerabilitySummary;
    }

    public void setVulnerabilitySummary(String vulnerabilitySummary) {
        this.vulnerabilitySummary = vulnerabilitySummary;
    }
}
