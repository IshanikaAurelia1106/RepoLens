import {
    apiRequest, buildQuery, createChart, escapeHtml, formatDateTime, formatNumber,
    formatRelativeTime, getChartPalette, openModal, renderEmptyState, renderErrorState,
    renderLoading, renderPagination
} from './api.js';

const state = {
    status: 'ALL',
    draft: '',
    repositoryId: '',
    author: '',
    search: '',
    page: 0,
    size: 20
};

export async function renderPullRequests(container, ctx, initialQuery = '') {
    if (initialQuery) {
        state.search = initialQuery;
        state.page = 0;
    }

    container.innerHTML = renderLoading('Loading pull requests...');
    try {
        const [paged, summary, reposPage] = await Promise.all([
            apiRequest('/api/pull-requests' + buildQuery(state)),
            apiRequest('/api/pull-requests/summary'),
            apiRequest('/api/repositories?size=100&sortBy=name')
        ]);

        const prs = paged.content || [];
        const repos = reposPage.content || [];

        container.innerHTML = `
            <div class="page-header">
                <div>
                    <h2 style="margin:0;font-size:17px;">Pull Request Management</h2>
                    <p class="page-header-desc">Review status, merge throughput, and branch activity. Merging remains safely on GitHub.</p>
                </div>
            </div>

            <section class="grid-12">
                <div class="kpi-grid" style="grid-template-columns:repeat(2, minmax(0, 1fr));margin-bottom:0;">
                    <div class="kpi-card"><span class="kpi-label">Total Pull Requests</span><span class="kpi-value">${formatNumber(summary.total)}</span></div>
                    <div class="kpi-card"><span class="kpi-label">Open PRs</span><span class="kpi-value">${formatNumber(summary.open)}</span></div>
                    <div class="kpi-card"><span class="kpi-label">Merged PRs</span><span class="kpi-value">${formatNumber(summary.merged)}</span><span class="kpi-meta">${summary.mergeRatePercent}% merge rate</span></div>
                    <div class="kpi-card"><span class="kpi-label">Closed (Unmerged)</span><span class="kpi-value">${formatNumber(summary.closedUnmerged)}</span></div>
                </div>
                <div class="card">
                    <div class="card-header"><h3 class="card-title">Pull Request Outcomes</h3></div>
                    <div class="chart-box-sm" style="height:155px;"><canvas id="pr-status-chart"></canvas></div>
                </div>
            </section>

            <div class="card">
                <div class="toolbar">
                    <input type="search" id="pr-search" class="input" style="min-width:200px;flex:1;"
                           placeholder="Search PR title, author, or branch..." value="${escapeHtml(state.search)}">
                    <select id="pr-status-filter" class="select">
                        <option value="ALL" ${state.status === 'ALL' ? 'selected' : ''}>All statuses</option>
                        <option value="OPEN" ${state.status === 'OPEN' ? 'selected' : ''}>Open</option>
                        <option value="MERGED" ${state.status === 'MERGED' ? 'selected' : ''}>Merged</option>
                        <option value="CLOSED" ${state.status === 'CLOSED' ? 'selected' : ''}>Closed (Unmerged)</option>
                    </select>
                    <select id="pr-draft-filter" class="select">
                        <option value="">Draft &amp; Ready</option>
                        <option value="true" ${state.draft === 'true' ? 'selected' : ''}>Draft only</option>
                        <option value="false" ${state.draft === 'false' ? 'selected' : ''}>Ready for review</option>
                    </select>
                    <select id="pr-repo-filter" class="select">
                        <option value="">All repositories</option>
                        ${repos.map((r) => `<option value="${r.id}" ${String(state.repositoryId) === String(r.id) ? 'selected' : ''}>${escapeHtml(r.fullName)}</option>`).join('')}
                    </select>
                    <input type="text" id="pr-author-filter" class="input" style="width:140px;"
                           placeholder="Author login..." value="${escapeHtml(state.author)}">
                </div>

                ${prs.length === 0
                    ? renderEmptyState('No pull requests found', 'Adjust filters or synchronize repositories to inspect pull requests.')
                    : `<div class="table-wrap"><table class="table">
                        <thead>
                            <tr>
                                <th>Pull Request</th>
                                <th>Repository</th>
                                <th>Author</th>
                                <th>Status</th>
                                <th>Review Status</th>
                                <th>Created</th>
                                <th>Updated</th>
                                <th>Merged</th>
                                <th>GitHub</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${prs.map((pr) => `
                                <tr data-pr-id="${pr.id}" style="cursor:pointer;">
                                    <td>
                                        <span class="mono text-muted">#${pr.prNumber}</span>
                                        <strong style="margin-left:4px;">${escapeHtml(pr.title)}</strong>
                                        ${pr.draft ? `<span class="badge badge-warning" style="margin-left:4px;">Draft</span>` : ''}
                                        ${pr.headBranch ? `<div class="mono text-muted" style="font-size:11.5px;">${escapeHtml(pr.headBranch)} → ${escapeHtml(pr.baseBranch || 'main')}</div>` : ''}
                                    </td>
                                    <td><a href="#/repositories/${pr.repositoryId}" class="stop-pr-nav">${escapeHtml(pr.repositoryFullName)}</a></td>
                                    <td>${escapeHtml(pr.authorLogin || '—')}</td>
                                    <td><span class="badge ${pr.merged ? 'badge-accent' : pr.state === 'OPEN' ? 'badge-success' : 'badge-neutral'}">${escapeHtml(pr.state)}</span></td>
                                    <td><span class="badge ${pr.reviewStatus === 'APPROVED' ? 'badge-success' : pr.reviewStatus === 'CHANGES_REQUESTED' ? 'badge-danger' : 'badge-neutral'}">${escapeHtml(pr.reviewStatus)}</span></td>
                                    <td>${formatRelativeTime(pr.createdAt)}</td>
                                    <td>${formatRelativeTime(pr.updatedAt)}</td>
                                    <td>${pr.mergedAt ? formatRelativeTime(pr.mergedAt) : '—'}</td>
                                    <td><a href="${escapeHtml(pr.htmlUrl)}" target="_blank" rel="noopener" class="stop-pr-nav">Open ↗</a></td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table></div>`
                }

                ${renderPagination(paged, 'prs')}
            </div>
        `;

        const p = getChartPalette();
        createChart('pr-status-chart', {
            type: 'bar',
            data: {
                labels: ['Open', 'Merged', 'Closed'],
                datasets: [{
                    label: 'Pull Requests',
                    data: [summary.open || 0, summary.merged || 0, summary.closedUnmerged || 0],
                    backgroundColor: [p.success, p.accent, p.info],
                    borderRadius: 4
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                indexAxis: 'y',
                plugins: { legend: { display: false } },
                scales: {
                    x: { beginAtZero: true, grid: { color: p.border }, ticks: { precision: 0, color: p.textMuted } },
                    y: { grid: { display: false }, ticks: { color: p.textMuted } }
                }
            }
        });

        const reload = () => renderPullRequests(container, ctx);
        let debounce;
        document.getElementById('pr-search')?.addEventListener('input', (e) => {
            clearTimeout(debounce);
            debounce = setTimeout(() => { state.search = e.target.value; state.page = 0; reload(); }, 280);
        });
        document.getElementById('pr-author-filter')?.addEventListener('input', (e) => {
            clearTimeout(debounce);
            debounce = setTimeout(() => { state.author = e.target.value; state.page = 0; reload(); }, 300);
        });
        document.getElementById('pr-status-filter')?.addEventListener('change', (e) => { state.status = e.target.value; state.page = 0; reload(); });
        document.getElementById('pr-draft-filter')?.addEventListener('change', (e) => { state.draft = e.target.value; state.page = 0; reload(); });
        document.getElementById('pr-repo-filter')?.addEventListener('change', (e) => { state.repositoryId = e.target.value; state.page = 0; reload(); });
        container.querySelectorAll('[data-page-prefix="prs"]').forEach((btn) => {
            btn.addEventListener('click', () => { state.page = Number(btn.dataset.page); reload(); });
        });
        container.querySelectorAll('[data-pr-id]').forEach((row) => {
            row.addEventListener('click', async (e) => {
                if (e.target.closest('.stop-pr-nav')) return;
                const pr = await apiRequest(`/api/pull-requests/${row.dataset.prId}`);
                openModal(`Pull Request #${pr.prNumber} — ${pr.repositoryFullName}`, `
                    <div style="display:flex;flex-direction:column;gap:10px;">
                        <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;">
                            <span class="badge ${pr.merged ? 'badge-accent' : pr.state === 'OPEN' ? 'badge-success' : 'badge-neutral'}">${escapeHtml(pr.state)}</span>
                            <span class="badge badge-neutral">${escapeHtml(pr.reviewStatus)}</span>
                            <span class="text-muted">by @${escapeHtml(pr.authorLogin || 'unknown')} · ${formatDateTime(pr.createdAt)}</span>
                        </div>
                        <h3 style="margin:0;font-size:15px;">${escapeHtml(pr.title)}</h3>
                        <div class="mono text-secondary">${escapeHtml(pr.headBranch || '')} → ${escapeHtml(pr.baseBranch || '')}</div>
                        <pre class="markdown-pre" style="background:var(--bg-surface-muted);padding:12px;border-radius:6px;">${escapeHtml(pr.body || 'No pull request description provided.')}</pre>
                        <div style="display:flex;justify-content:flex-end;">
                            <a href="${escapeHtml(pr.htmlUrl)}" target="_blank" rel="noopener" class="btn btn-primary">Review on GitHub ↗</a>
                        </div>
                    </div>
                `);
            });
        });
    } catch (err) {
        container.innerHTML = renderErrorState('Unable to load pull requests', err, 'retry-prs');
        document.getElementById('retry-prs')?.addEventListener('click', () => renderPullRequests(container, ctx));
    }
}
