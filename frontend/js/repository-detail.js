import {
    apiRequest, buildQuery, createChart, escapeHtml, formatDateTime, formatNumber,
    formatRelativeTime, getChartPalette, renderEmptyState, renderErrorState, renderLoading, showToast
} from './api.js';

const TABS = [
    { id: 'overview', label: 'Overview' },
    { id: 'commits', label: 'Commits' },
    { id: 'contributors', label: 'Contributors' },
    { id: 'issues', label: 'Issues' },
    { id: 'pull-requests', label: 'Pull Requests' },
    { id: 'releases', label: 'Releases' },
    { id: 'dependencies', label: 'Dependencies' },
    { id: 'analytics', label: 'Analytics' }
];

export async function renderRepositoryDetail(container, ctx, repoId, activeTab = 'overview') {
    container.innerHTML = renderLoading('Loading repository details...');
    try {
        const detail = await apiRequest(`/api/repositories/${repoId}`);
        const r = detail.repository;

        container.innerHTML = `
            <div style="margin-bottom:10px;">
                <a href="#/repositories" class="text-secondary" style="font-size:12.5px;">← Back to Repositories</a>
            </div>
            <div class="page-header">
                <div>
                    <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
                        <h2 style="margin:0;font-size:19px;">${escapeHtml(r.fullName)}</h2>
                        <span class="badge badge-neutral">${r.isPrivate ? 'Private' : 'Public'}</span>
                        ${r.language ? `<span class="badge badge-accent">${escapeHtml(r.language)}</span>` : ''}
                        ${r.isArchived ? `<span class="badge badge-warning">Archived</span>` : ''}
                    </div>
                    <p class="page-header-desc">${escapeHtml(r.description || 'No description provided.')}</p>
                </div>
                <div style="display:flex;gap:8px;flex-wrap:wrap;">
                    <a href="${escapeHtml(r.htmlUrl)}" target="_blank" rel="noopener" class="btn">Open on GitHub ↗</a>
                    <button type="button" id="detail-sync-repo-btn" class="btn btn-primary">Sync Repository</button>
                </div>
            </div>

            <div class="tabs" role="tablist">
                ${TABS.map((t) => `
                    <button type="button" class="tab-btn ${activeTab === t.id ? 'active' : ''}" data-tab="${t.id}">
                        ${escapeHtml(t.label)}
                    </button>
                `).join('')}
            </div>

            <div id="repo-tab-panel"></div>
        `;

        document.getElementById('detail-sync-repo-btn').addEventListener('click', async (e) => {
            const btn = e.currentTarget;
            btn.disabled = true;
            btn.textContent = 'Syncing...';
            try {
                const res = await apiRequest(`/api/repositories/${repoId}/sync`, { method: 'POST' });
                showToast(res.message || 'Repository synchronized', 'success');
                await ctx.refreshHeader();
                renderRepositoryDetail(container, ctx, repoId, activeTab);
            } catch (err) {
                showToast(err.message, 'error');
                btn.disabled = false;
                btn.textContent = 'Sync Repository';
            }
        });

        container.querySelectorAll('.tab-btn').forEach((btn) => {
            btn.addEventListener('click', () => {
                renderRepositoryDetail(container, ctx, repoId, btn.dataset.tab);
            });
        });

        const panel = document.getElementById('repo-tab-panel');
        await renderTabContent(panel, repoId, detail, activeTab);
    } catch (err) {
        container.innerHTML = renderErrorState('Repository unavailable', err, 'retry-repo-detail');
        document.getElementById('retry-repo-detail')?.addEventListener('click', () =>
            renderRepositoryDetail(container, ctx, repoId, activeTab));
    }
}

async function renderTabContent(panel, repoId, detail, tab) {
    const r = detail.repository;
    if (tab === 'overview') {
        panel.innerHTML = `
            <section class="kpi-grid">
                <div class="kpi-card"><span class="kpi-label">Stars</span><span class="kpi-value">${formatNumber(r.starsCount)}</span></div>
                <div class="kpi-card"><span class="kpi-label">Forks</span><span class="kpi-value">${formatNumber(r.forksCount)}</span></div>
                <div class="kpi-card"><span class="kpi-label">Watchers</span><span class="kpi-value">${formatNumber(r.watchersCount)}</span></div>
                <div class="kpi-card"><span class="kpi-label">Open Issues</span><span class="kpi-value">${formatNumber(detail.openIssuesCount)}</span><span class="kpi-meta">${formatNumber(detail.closedIssuesCount)} closed</span></div>
                <div class="kpi-card"><span class="kpi-label">Commits / PRs</span><span class="kpi-value">${formatNumber(detail.commitsCount)}</span><span class="kpi-meta">${formatNumber(detail.mergedPullRequestsCount)} / ${formatNumber(detail.totalPullRequestsCount)} PRs merged</span></div>
            </section>

            <section class="grid-12">
                <div class="card">
                    <div class="card-header">
                        <div>
                            <h3 class="card-title">Recent Commit Activity (30 Days)</h3>
                            <p class="card-subtitle">Default branch: <code class="mono">${escapeHtml(r.defaultBranch)}</code> · Last sync: ${r.lastSyncedAt ? formatDateTime(r.lastSyncedAt) : 'Never'}</p>
                        </div>
                    </div>
                    <div class="chart-box"><canvas id="repo-overview-chart"></canvas></div>
                </div>

                <div class="card">
                    <div class="card-header">
                        <div>
                            <h3 class="card-title">Contribution Statistics</h3>
                            <p class="card-subtitle">${formatNumber(detail.contributorsCount)} contributors · ${formatNumber(detail.releasesCount)} releases · ${formatNumber(detail.dependenciesCount)} deps</p>
                        </div>
                    </div>
                    ${detail.topContributors?.length
                        ? `<div class="activity-list">${detail.topContributors.slice(0, 6).map((c) => `
                            <div class="activity-item">
                                <img src="${escapeHtml(c.avatarUrl || 'assets/logo.svg')}" alt="" class="avatar-sm">
                                <div class="activity-body">
                                    <a href="#/contributors/${c.id}"><strong>${escapeHtml(c.fullName || c.username)}</strong></a>
                                    <div class="activity-sub">${formatNumber(c.commitsCount)} commits · ${formatNumber(c.pullRequestsCount)} PRs · ${formatNumber(c.issuesCount)} issues</div>
                                </div>
                            </div>
                        `).join('')}</div>`
                        : `<p class="text-muted">No contributor statistics synced yet.</p>`
                    }
                </div>
            </section>
        `;
        const p = getChartPalette();
        createChart('repo-overview-chart', {
            type: 'bar',
            data: {
                labels: (detail.recentActivity || []).map((pt) => pt.date.slice(5)),
                datasets: [{
                    label: 'Commits',
                    data: (detail.recentActivity || []).map((pt) => pt.commits),
                    backgroundColor: p.accent,
                    borderRadius: 3
                }]
            },
            options: {
                responsive: true,
                maintainAspectRatio: false,
                plugins: { legend: { display: false } },
                scales: {
                    x: { grid: { display: false }, ticks: { color: p.textMuted, maxTicksLimit: 8 } },
                    y: { beginAtZero: true, grid: { color: p.border }, ticks: { color: p.textMuted, precision: 0 } }
                }
            }
        });
        return;
    }

    panel.innerHTML = renderLoading(`Loading ${tab}...`);

    if (tab === 'commits') {
        const data = await apiRequest(`/api/repositories/${repoId}/commits?size=30`);
        const rows = data.content || [];
        panel.innerHTML = `<div class="card">${rows.length ? `
            <div class="table-wrap"><table class="table">
                <thead><tr><th>SHA</th><th>Message</th><th>Author</th><th>Branch</th><th>Date</th><th>Link</th></tr></thead>
                <tbody>${rows.map((c) => `
                    <tr>
                        <td class="mono">${escapeHtml(c.shortSha)}</td>
                        <td>${escapeHtml(c.message.split('\n')[0])}</td>
                        <td>${escapeHtml(c.authorLogin || c.authorName || 'Unknown')}</td>
                        <td class="mono">${escapeHtml(c.branchName || r.defaultBranch)}</td>
                        <td>${formatRelativeTime(c.committedAt)}</td>
                        <td>${c.htmlUrl ? `<a href="${escapeHtml(c.htmlUrl)}" target="_blank" rel="noopener">GitHub ↗</a>` : '—'}</td>
                    </tr>
                `).join('')}</tbody>
            </table></div>` : renderEmptyState('No commits synced', 'Synchronize this repository to fetch recent commits.')}</div>`;
    } else if (tab === 'contributors') {
        const list = await apiRequest(`/api/repositories/${repoId}/contributors`);
        panel.innerHTML = `<div class="card">${list.length ? `
            <div class="table-wrap"><table class="table">
                <thead><tr><th>Contributor</th><th>Commits</th><th>Pull Requests</th><th>Issues</th></tr></thead>
                <tbody>${list.map((c) => `
                    <tr>
                        <td>
                            <div style="display:flex;align-items:center;gap:8px;">
                                <img src="${escapeHtml(c.avatarUrl || 'assets/logo.svg')}" alt="" class="avatar-sm">
                                <a href="#/contributors/${c.id}"><strong>${escapeHtml(c.fullName || c.username)}</strong></a>
                                <span class="text-muted">@${escapeHtml(c.username)}</span>
                            </div>
                        </td>
                        <td class="mono">${formatNumber(c.commitsCount)}</td>
                        <td class="mono">${formatNumber(c.pullRequestsCount)}</td>
                        <td class="mono">${formatNumber(c.issuesCount)}</td>
                    </tr>
                `).join('')}</tbody>
            </table></div>` : renderEmptyState('No contributors found', 'Synchronize this repository to load contributor activity.')}</div>`;
    } else if (tab === 'issues') {
        const data = await apiRequest('/api/issues' + buildQuery({ repositoryId: repoId, size: 30 }));
        const rows = data.content || [];
        panel.innerHTML = `<div class="card">${rows.length ? `
            <div class="table-wrap"><table class="table">
                <thead><tr><th>#</th><th>Title</th><th>Status</th><th>Author</th><th>Updated</th><th>GitHub</th></tr></thead>
                <tbody>${rows.map((i) => `
                    <tr>
                        <td class="mono">#${i.issueNumber}</td>
                        <td><strong>${escapeHtml(i.title)}</strong></td>
                        <td><span class="badge ${i.state === 'OPEN' ? 'badge-success' : 'badge-neutral'}">${escapeHtml(i.state)}</span></td>
                        <td>${escapeHtml(i.authorLogin || '—')}</td>
                        <td>${formatRelativeTime(i.updatedAt)}</td>
                        <td><a href="${escapeHtml(i.htmlUrl)}" target="_blank" rel="noopener">Open ↗</a></td>
                    </tr>
                `).join('')}</tbody>
            </table></div>` : renderEmptyState('No issues found', 'No issues have been synced for this repository.')}</div>`;
    } else if (tab === 'pull-requests') {
        const data = await apiRequest('/api/pull-requests' + buildQuery({ repositoryId: repoId, size: 30 }));
        const rows = data.content || [];
        panel.innerHTML = `<div class="card">${rows.length ? `
            <div class="table-wrap"><table class="table">
                <thead><tr><th>#</th><th>Title</th><th>Status</th><th>Review</th><th>Author</th><th>Updated</th><th>GitHub</th></tr></thead>
                <tbody>${rows.map((pr) => `
                    <tr>
                        <td class="mono">#${pr.prNumber}</td>
                        <td><strong>${escapeHtml(pr.title)}</strong> ${pr.draft ? '<span class="badge badge-warning">Draft</span>' : ''}</td>
                        <td><span class="badge ${pr.merged ? 'badge-accent' : pr.state === 'OPEN' ? 'badge-success' : 'badge-neutral'}">${escapeHtml(pr.state)}</span></td>
                        <td><span class="badge badge-neutral">${escapeHtml(pr.reviewStatus)}</span></td>
                        <td>${escapeHtml(pr.authorLogin || '—')}</td>
                        <td>${formatRelativeTime(pr.updatedAt)}</td>
                        <td><a href="${escapeHtml(pr.htmlUrl)}" target="_blank" rel="noopener">Open ↗</a></td>
                    </tr>
                `).join('')}</tbody>
            </table></div>` : renderEmptyState('No pull requests found', 'No pull requests have been synced for this repository.')}</div>`;
    } else if (tab === 'releases') {
        const data = await apiRequest('/api/releases' + buildQuery({ repositoryId: repoId, size: 25 }));
        const rows = data.content || [];
        panel.innerHTML = `<div class="card">${rows.length ? `
            <div class="activity-list">${rows.map((rel) => `
                <div class="activity-item" style="padding:12px 0;">
                    <div class="activity-body">
                        <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;">
                            <div>
                                <strong>${escapeHtml(rel.name || rel.tagName)}</strong>
                                <span class="mono badge badge-neutral" style="margin-left:6px;">${escapeHtml(rel.tagName)}</span>
                                ${rel.latest ? `<span class="badge badge-success" style="margin-left:4px;">Latest</span>` : ''}
                                ${rel.prerelease ? `<span class="badge badge-warning" style="margin-left:4px;">Pre-release</span>` : ''}
                            </div>
                            <a href="${escapeHtml(rel.htmlUrl)}" target="_blank" rel="noopener" class="btn btn-sm">Release ↗</a>
                        </div>
                        <div class="activity-sub">Published ${formatDateTime(rel.publishedAt)} ${rel.authorLogin ? `by @${escapeHtml(rel.authorLogin)}` : ''}</div>
                        ${rel.body ? `<pre class="markdown-pre" style="margin-top:8px;">${escapeHtml(rel.body)}</pre>` : ''}
                    </div>
                </div>
            `).join('')}</div>` : renderEmptyState('No releases found', 'This repository has no published releases synchronized.')}</div>`;
    } else if (tab === 'dependencies') {
        const res = await apiRequest('/api/dependencies' + buildQuery({ repositoryId: repoId, size: 50 }));
        const rows = res.dependencies?.content || [];
        const statusNotice = r.dependenciesStatus !== 'AVAILABLE'
            ? `<div class="alert-banner alert-warning"><span><strong>Dependencies ${escapeHtml(r.dependenciesStatus)}:</strong> ${escapeHtml(r.dependenciesMessage || 'GitHub did not expose dependency data for this repository.')}</span></div>`
            : '';
        panel.innerHTML = `${statusNotice}<div class="card">${rows.length ? `
            <div class="table-wrap"><table class="table">
                <thead><tr><th>Package</th><th>Version</th><th>Ecosystem</th><th>Manifest</th><th>Type</th><th>Vulnerability Status</th></tr></thead>
                <tbody>${rows.map((d) => `
                    <tr>
                        <td class="mono"><strong>${escapeHtml(d.packageName)}</strong></td>
                        <td class="mono">${escapeHtml(d.versionSpec || '—')}</td>
                        <td><span class="badge badge-neutral">${escapeHtml(d.ecosystem)}</span></td>
                        <td class="mono">${escapeHtml(d.manifestPath)}</td>
                        <td>${escapeHtml(d.dependencyType)}</td>
                        <td><span class="badge ${d.vulnerabilityStatus === 'VULNERABLE' ? 'badge-danger' : d.vulnerabilityStatus === 'NONE_REPORTED' ? 'badge-success' : 'badge-neutral'}">${escapeHtml(d.vulnerabilityStatus)}</span></td>
                    </tr>
                `).join('')}</tbody>
            </table></div>` : renderEmptyState('No dependency records', r.dependenciesMessage || 'GitHub dependency data is unavailable for this repository.')}</div>`;
    } else if (tab === 'analytics') {
        panel.innerHTML = `
            <div class="grid-2">
                <div class="card">
                    <div class="card-header"><h3 class="card-title">30-Day Commit Cadence</h3></div>
                    <div class="chart-box"><canvas id="repo-tab-commits-chart"></canvas></div>
                </div>
                <div class="card">
                    <div class="card-header"><h3 class="card-title">Issues &amp; Pull Request Summary</h3></div>
                    <div class="chart-box"><canvas id="repo-tab-work-chart"></canvas></div>
                </div>
            </div>
        `;
        const p = getChartPalette();
        createChart('repo-tab-commits-chart', {
            type: 'line',
            data: {
                labels: (detail.recentActivity || []).map((pt) => pt.date.slice(5)),
                datasets: [{
                    label: 'Commits',
                    data: (detail.recentActivity || []).map((pt) => pt.commits),
                    borderColor: p.accent,
                    backgroundColor: p.accent + '22',
                    fill: true,
                    tension: 0.25
                }]
            },
            options: { responsive: true, maintainAspectRatio: false }
        });
        createChart('repo-tab-work-chart', {
            type: 'bar',
            data: {
                labels: ['Open Issues', 'Closed Issues', 'Merged PRs', 'Unmerged PRs'],
                datasets: [{
                    label: 'Count',
                    data: [
                        detail.openIssuesCount,
                        detail.closedIssuesCount,
                        detail.mergedPullRequestsCount,
                        Math.max(0, detail.totalPullRequestsCount - detail.mergedPullRequestsCount)
                    ],
                    backgroundColor: [p.warning, p.success, p.accent, p.info],
                    borderRadius: 4
                }]
            },
            options: { responsive: true, maintainAspectRatio: false, plugins: { legend: { display: false } } }
        });
    }
}
