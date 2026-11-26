import {
    apiRequest, buildQuery, escapeHtml, renderEmptyState, renderErrorState, renderLoading, renderPagination
} from './api.js';

const state = {
    search: '',
    repositoryId: '',
    ecosystem: '',
    dependencyType: '',
    page: 0,
    size: 25
};

export async function renderDependencies(container, ctx) {
    container.innerHTML = renderLoading('Loading dependencies...');
    try {
        const [data, reposPage] = await Promise.all([
            apiRequest('/api/dependencies' + buildQuery(state)),
            apiRequest('/api/repositories?size=100&sortBy=name')
        ]);

        const paged = data.dependencies || { content: [], totalElements: 0, totalPages: 0, page: 0 };
        const deps = paged.content || [];
        const ecosystems = data.ecosystems || [];
        const unavailableRepos = data.unavailableRepositories || [];
        const repos = reposPage.content || [];

        const unavailableBanner = unavailableRepos.length > 0 ? `
            <div class="alert-banner alert-warning">
                <div>
                    <strong>Dependency data unavailable for ${unavailableRepos.length} ${unavailableRepos.length === 1 ? 'repository' : 'repositories'}:</strong>
                    <ul style="margin:6px 0 0 18px;padding:0;font-size:12.5px;">
                        ${unavailableRepos.slice(0, 5).map((u) => `
                            <li><a href="#/repositories/${u.repositoryId}"><strong>${escapeHtml(u.fullName)}</strong></a> — ${escapeHtml(u.message)}</li>
                        `).join('')}
                    </ul>
                </div>
            </div>
        ` : '';

        container.innerHTML = `
            <div class="page-header">
                <div>
                    <h2 style="margin:0;font-size:17px;">Dependencies</h2>
                    <p class="page-header-desc">Packages extracted from GitHub Dependency Graph (SBOM) and repository manifests.</p>
                </div>
            </div>

            ${unavailableBanner}

            <div class="card">
                <div class="toolbar">
                    <input type="search" id="dep-search" class="input" style="min-width:210px;flex:1;"
                           placeholder="Search package name or manifest file..." value="${escapeHtml(state.search)}">
                    <select id="dep-repo-filter" class="select">
                        <option value="">All repositories</option>
                        ${repos.map((r) => `<option value="${r.id}" ${String(state.repositoryId) === String(r.id) ? 'selected' : ''}>${escapeHtml(r.fullName)}</option>`).join('')}
                    </select>
                    <select id="dep-eco-filter" class="select">
                        <option value="">All ecosystems</option>
                        ${ecosystems.map((e) => `<option value="${escapeHtml(e)}" ${state.ecosystem === e ? 'selected' : ''}>${escapeHtml(e)}</option>`).join('')}
                    </select>
                    <select id="dep-type-filter" class="select">
                        <option value="">All dependency types</option>
                        <option value="RUNTIME" ${state.dependencyType === 'RUNTIME' ? 'selected' : ''}>Runtime</option>
                        <option value="DEVELOPMENT" ${state.dependencyType === 'DEVELOPMENT' ? 'selected' : ''}>Development</option>
                        <option value="TRANSITIVE" ${state.dependencyType === 'TRANSITIVE' ? 'selected' : ''}>Transitive</option>
                    </select>
                </div>

                ${deps.length === 0
                    ? renderEmptyState(
                        'No dependency data available',
                        'GitHub has not exposed dependency graph data or recognized manifest files for the selected scope.')
                    : `<div class="table-wrap"><table class="table">
                        <thead>
                            <tr>
                                <th>Package</th>
                                <th>Version</th>
                                <th>Ecosystem</th>
                                <th>Repository</th>
                                <th>Manifest</th>
                                <th>Type</th>
                                <th>Vulnerability Status</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${deps.map((d) => `
                                <tr>
                                    <td class="mono"><strong>${escapeHtml(d.packageName)}</strong></td>
                                    <td class="mono">${escapeHtml(d.versionSpec || '—')}</td>
                                    <td><span class="badge badge-neutral">${escapeHtml(d.ecosystem)}</span></td>
                                    <td><a href="#/repositories/${d.repositoryId}">${escapeHtml(d.repositoryFullName)}</a></td>
                                    <td class="mono">${escapeHtml(d.manifestPath)}</td>
                                    <td>${escapeHtml(d.dependencyType)}</td>
                                    <td>
                                        <span class="badge ${d.vulnerabilityStatus === 'VULNERABLE' ? 'badge-danger' : d.vulnerabilityStatus === 'NONE_REPORTED' ? 'badge-success' : 'badge-neutral'}"
                                              title="${escapeHtml(d.vulnerabilitySummary || '')}">
                                            ${escapeHtml(d.vulnerabilityStatus)}
                                        </span>
                                    </td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table></div>`
                }

                ${renderPagination(paged, 'deps')}
            </div>
        `;

        const reload = () => renderDependencies(container, ctx);
        let debounce;
        document.getElementById('dep-search')?.addEventListener('input', (e) => {
            clearTimeout(debounce);
            debounce = setTimeout(() => { state.search = e.target.value; state.page = 0; reload(); }, 280);
        });
        document.getElementById('dep-repo-filter')?.addEventListener('change', (e) => { state.repositoryId = e.target.value; state.page = 0; reload(); });
        document.getElementById('dep-eco-filter')?.addEventListener('change', (e) => { state.ecosystem = e.target.value; state.page = 0; reload(); });
        document.getElementById('dep-type-filter')?.addEventListener('change', (e) => { state.dependencyType = e.target.value; state.page = 0; reload(); });
        container.querySelectorAll('[data-page-prefix="deps"]').forEach((btn) => {
            btn.addEventListener('click', () => { state.page = Number(btn.dataset.page); reload(); });
        });
    } catch (err) {
        container.innerHTML = renderErrorState('Unable to load dependencies', err, 'retry-deps');
        document.getElementById('retry-deps')?.addEventListener('click', () => renderDependencies(container, ctx));
    }
}
