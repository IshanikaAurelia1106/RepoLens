import {
    apiRequest, createChart, escapeHtml, formatDateTime, formatNumber,
    formatRelativeTime, getChartPalette, renderEmptyState, renderErrorState, renderLoading
} from './api.js';

export async function renderDashboard(container, ctx) {
    container.innerHTML = renderLoading('Loading overview dashboard...');
    try {
        const [summary, activity, topRepos, topContribs] = await Promise.all([
            apiRequest('/api/dashboard/summary'),
            apiRequest('/api/dashboard/activity?days=30'),
            apiRequest('/api/dashboard/top-repositories'),
            apiRequest('/api/dashboard/top-contributors')
        ]);

        const db = summary.databaseStatus || {};
        const isEmpty = summary.totalRepositories === 0;

        const emptyBanner = isEmpty ? `
            <div class="alert-banner alert-info">
                <div>
                    <strong>No repositories synchronized yet.</strong>
                    Click <strong>Sync Now</strong> in the top bar or add a repository in
                    <a href="#/repositories">Repositories</a> to populate your dashboard metrics.
                </div>
            </div>
        ` : '';

        container.innerHTML = `
            ${emptyBanner}
            <section class="kpi-grid" aria-label="Summary Statistics">
                <div class="kpi-card">
                    <span class="kpi-label">Repositories</span>
                    <span class="kpi-value">${formatNumber(summary.totalRepositories)}</span>
                    <span class="kpi-meta">${Object.keys(summary.languageDistribution || {}).length} languages</span>
                </div>
                <div class="kpi-card">
                    <span class="kpi-label">Contributors</span>
                    <span class="kpi-value">${formatNumber(summary.totalContributors)}</span>
                    <span class="kpi-meta">Unique authors tracked</span>
                </div>
                <div class="kpi-card">
                    <span class="kpi-label">Issues (Open / Closed)</span>
                    <span class="kpi-value">${formatNumber(summary.totalIssues)}</span>
                    <span class="kpi-meta">${formatNumber(summary.openIssues)} open · ${formatNumber(summary.closedIssues)} closed</span>
                </div>
                <div class="kpi-card">
                    <span class="kpi-label">Pull Requests</span>
                    <span class="kpi-value">${formatNumber(summary.totalPullRequests)}</span>
                    <span class="kpi-meta">${formatNumber(summary.mergedPullRequests)} merged · ${formatNumber(summary.unmergedPullRequests)} unmerged</span>
                </div>
                <div class="kpi-card">
                    <span class="kpi-label">Commits / Releases / Deps</span>
                    <span class="kpi-value">${formatNumber(summary.totalCommits)}</span>
                    <span class="kpi-meta">${formatNumber(summary.totalReleases)} releases · ${formatNumber(summary.totalDependencies)} deps</span>
                </div>
            </section>

            <section class="grid-2">
                <div class="card">
                    <div class="card-header">
                        <div>
                            <h2 class="card-title">Repository Activity Over Time</h2>
                            <p class="card-subtitle">Commits, pull requests, and issues across the last 30 days</p>
                        </div>
                    </div>
                    <div class="chart-box"><canvas id="chart-repo-activity"></canvas></div>
                </div>
                <div class="card">
                    <div class="card-header">
                        <div>
                            <h2 class="card-title">Commit Activity</h2>
                            <p class="card-subtitle">Daily commit volume</p>
                        </div>
                    </div>
                    <div class="chart-box"><canvas id="chart-commit-activity"></canvas></div>
                </div>
            </section>

            <section class="grid-3">
                <div class="card">
                    <div class="card-header">
                        <div>
                            <h2 class="card-title">Open vs Closed Issues</h2>
                            <p class="card-subtitle">${formatNumber(summary.totalIssues)} total issues</p>
                        </div>
                    </div>
                    <div class="chart-box-sm"><canvas id="chart-issues-ratio"></canvas></div>
                </div>
                <div class="card">
                    <div class="card-header">
                        <div>
                            <h2 class="card-title">Merged vs Unmerged PRs</h2>
                            <p class="card-subtitle">${formatNumber(summary.totalPullRequests)} total pull requests</p>
                        </div>
                    </div>
                    <div class="chart-box-sm"><canvas id="chart-pr-ratio"></canvas></div>
                </div>
                <div class="card">
                    <div class="card-header">
                        <div>
                            <h2 class="card-title">Language Distribution</h2>
                            <p class="card-subtitle">Repositories by primary language</p>
                        </div>
                    </div>
                    <div class="chart-box-sm"><canvas id="chart-languages"></canvas></div>
                </div>
            </section>

            <section class="grid-12">
                <div class="card">
                    <div class="card-header">
                        <div>
                            <h2 class="card-title">Where Contributions Happen</h2>
                            <p class="card-subtitle">Repositories ranked by recent commit activity (30 days)</p>
                        </div>
                        <a href="#/repositories" class="btn btn-sm">All repositories</a>
                    </div>
                    ${renderTopReposList(topRepos)}
                </div>

                <div class="card">
                    <div class="card-header">
                        <div>
                            <h2 class="card-title">Most Active Contributors</h2>
                            <p class="card-subtitle">Ranked by total commits</p>
                        </div>
                        <a href="#/contributors" class="btn btn-sm">View all</a>
                    </div>
                    <div class="chart-box-sm"><canvas id="chart-top-contributors"></canvas></div>
                </div>
            </section>

            <section class="grid-3">
                <div class="card">
                    <div class="card-header">
                        <div>
                            <h2 class="card-title">Latest Contributions</h2>
                            <p class="card-subtitle">Recent commit activity by contributor</p>
                        </div>
                    </div>
                    ${renderLatestContributions(activity.latestContributions || [])}
                </div>

                <div class="card">
                    <div class="card-header">
                        <div>
                            <h2 class="card-title">Recent Community Activity</h2>
                            <p class="card-subtitle">Issues, pull requests, and releases</p>
                        </div>
                    </div>
                    ${renderCommunityActivity(activity.recentCommunityActivity || [])}
                </div>

                <div class="card">
                    <div class="card-header">
                        <div>
                            <h2 class="card-title">Database &amp; Sync Status</h2>
                            <p class="card-subtitle">Live persistence and GitHub sync health</p>
                        </div>
                        <span class="badge ${db.connected ? 'badge-success' : 'badge-danger'}">
                            ${db.connected ? 'Connected' : 'Disconnected'}
                        </span>
                    </div>
                    <div style="display:flex;flex-direction:column;gap:10px;font-size:13px;">
                        <div style="display:flex;justify-content:space-between;gap:8px;padding-bottom:8px;border-bottom:1px solid var(--border-subtle);">
                            <span class="text-muted">Database Engine</span>
                            <span class="mono">${escapeHtml(db.engine || 'Unknown')}</span>
                        </div>
                        <div style="display:flex;justify-content:space-between;gap:8px;padding-bottom:8px;border-bottom:1px solid var(--border-subtle);">
                            <span class="text-muted">Sync Status</span>
                            <span class="badge ${syncBadgeClass(db.syncStatus)}">${escapeHtml(db.syncStatus || 'NEVER')}</span>
                        </div>
                        <div style="display:flex;justify-content:space-between;gap:8px;padding-bottom:8px;border-bottom:1px solid var(--border-subtle);">
                            <span class="text-muted">Last Successful Sync</span>
                            <span>${db.lastSuccessfulSyncAt ? escapeHtml(formatDateTime(db.lastSuccessfulSyncAt)) : 'Not synced yet'}</span>
                        </div>
                        ${db.lastSyncMessage ? `<p class="text-secondary" style="margin:0;font-size:12px;">${escapeHtml(db.lastSyncMessage)}</p>` : ''}
                        <div style="margin-top:4px;display:flex;gap:8px;">
                            <a href="#/settings" class="btn btn-sm">Sync Settings</a>
                            <a href="#/analytics" class="btn btn-sm">Open Analytics</a>
                        </div>
                    </div>
                </div>
            </section>
        `;

        container.querySelectorAll('[data-repo-id]').forEach((el) => {
            el.addEventListener('click', () => {
                window.location.hash = `#/repositories/${el.dataset.repoId}`;
            });
        });

        renderCharts(summary, activity.timeline || [], topContribs || []);
    } catch (err) {
        container.innerHTML = renderErrorState('Unable to load dashboard', err, 'retry-dashboard-btn');
        document.getElementById('retry-dashboard-btn')?.addEventListener('click', () => renderDashboard(container, ctx));
    }
}

function renderTopReposList(repos) {
    if (!repos.length) {
        return renderEmptyState('No repository activity', 'Connect and synchronize repositories to rank contribution volume.');
    }
    return `
        <div class="progress-list">
            ${repos.map((r) => {
                const count = r.recentCommits > 0 ? r.recentCommits : r.totalCommits;
                const pct = Math.max(4, Math.round((r.activityRatio || 0) * 100));
                return `
                    <div class="progress-row" data-repo-id="${r.id}">
                        <div class="progress-meta">
                            <div>
                                <strong>${escapeHtml(r.fullName)}</strong>
                                ${r.language ? `<span class="badge badge-neutral" style="margin-left:6px;">${escapeHtml(r.language)}</span>` : ''}
                            </div>
                            <span class="mono text-secondary">${formatNumber(count)} commits</span>
                        </div>
                        <div class="progress-track">
                            <div class="progress-fill" style="width:${pct}%"></div>
                        </div>
                    </div>
                `;
            }).join('')}
        </div>
    `;
}

function renderLatestContributions(items) {
    if (!items.length) {
        return `<p class="text-muted" style="margin:8px 0;">No recent commit contributions recorded.</p>`;
    }
    return `
        <div class="activity-list">
            ${items.slice(0, 6).map((item) => `
                <div class="activity-item">
                    <img src="${escapeHtml(item.avatarUrl || 'assets/logo.svg')}" alt="" class="avatar-sm">
                    <div class="activity-body">
                        <p class="activity-title">
                            ${item.contributorId
                                ? `<a href="#/contributors/${item.contributorId}"><strong>${escapeHtml(item.fullName || item.username || 'Unknown')}</strong></a>`
                                : `<strong>${escapeHtml(item.fullName || item.username || 'Unknown')}</strong>`}
                            <span class="text-secondary"> · ${escapeHtml(item.action)}</span>
                        </p>
                        <div class="activity-sub">
                            <a href="#/repositories/${item.repositoryId}">${escapeHtml(item.repositoryFullName)}</a>
                            · ${formatRelativeTime(item.timestamp)}
                        </div>
                    </div>
                </div>
            `).join('')}
        </div>
    `;
}

function renderCommunityActivity(items) {
    if (!items.length) {
        return `<p class="text-muted" style="margin:8px 0;">No recent issues, pull requests, or releases found.</p>`;
    }
    return `
        <div class="activity-list">
            ${items.slice(0, 6).map((item) => `
                <div class="activity-item">
                    <span class="badge ${item.type === 'RELEASE' ? 'badge-accent' : item.type === 'PULL_REQUEST' ? 'badge-info' : 'badge-neutral'}">
                        ${item.type === 'PULL_REQUEST' ? 'PR' : item.type === 'RELEASE' ? 'REL' : 'ISS'}
                    </span>
                    <div class="activity-body">
                        <p class="activity-title">
                            <a href="${escapeHtml(item.htmlUrl)}" target="_blank" rel="noopener">${escapeHtml(item.title)}</a>
                        </p>
                        <div class="activity-sub">
                            <a href="#/repositories/${item.repositoryId}">${escapeHtml(item.repositoryFullName)}</a>
                            ${item.actorLogin ? `· @${escapeHtml(item.actorLogin)}` : ''}
                            · ${formatRelativeTime(item.timestamp)}
                        </div>
                    </div>
                </div>
            `).join('')}
        </div>
    `;
}

function renderCharts(summary, timeline, topContribs) {
    const p = getChartPalette();
    const labels = timeline.map((pt) => pt.date.slice(5));

    createChart('chart-repo-activity', {
        type: 'line',
        data: {
            labels,
            datasets: [
                {
                    label: 'Commits',
                    data: timeline.map((pt) => pt.commits),
                    borderColor: p.accent,
                    backgroundColor: p.accent + '22',
                    tension: 0.25,
                    fill: true
                },
                {
                    label: 'Pull Requests',
                    data: timeline.map((pt) => pt.pullRequests),
                    borderColor: p.info,
                    tension: 0.25
                },
                {
                    label: 'Issues',
                    data: timeline.map((pt) => pt.issues),
                    borderColor: p.warning,
                    tension: 0.25
                }
            ]
        },
        options: baseChartOptions(true)
    });

    createChart('chart-commit-activity', {
        type: 'bar',
        data: {
            labels,
            datasets: [{
                label: 'Commits',
                data: timeline.map((pt) => pt.commits),
                backgroundColor: p.sage,
                borderRadius: 3
            }]
        },
        options: baseChartOptions(false)
    });

    createChart('chart-issues-ratio', {
        type: 'doughnut',
        data: {
            labels: ['Open', 'Closed'],
            datasets: [{
                data: [summary.openIssues || 0, summary.closedIssues || 0],
                backgroundColor: [p.warning, p.success],
                borderWidth: 0
            }]
        },
        options: doughnutOptions()
    });

    createChart('chart-pr-ratio', {
        type: 'doughnut',
        data: {
            labels: ['Merged', 'Unmerged'],
            datasets: [{
                data: [summary.mergedPullRequests || 0, summary.unmergedPullRequests || 0],
                backgroundColor: [p.accent, p.info],
                borderWidth: 0
            }]
        },
        options: doughnutOptions()
    });

    const langs = Object.entries(summary.languageDistribution || {});
    const langColors = [p.accent, p.info, p.warning, p.sage, '#7D6B5D', '#8C9B8E', '#9FA6AD'];
    createChart('chart-languages', {
        type: 'doughnut',
        data: {
            labels: langs.length ? langs.map(([k]) => k) : ['No data'],
            datasets: [{
                data: langs.length ? langs.map(([, v]) => v) : [1],
                backgroundColor: langs.length ? langs.map((_, i) => langColors[i % langColors.length]) : [p.border],
                borderWidth: 0
            }]
        },
        options: doughnutOptions()
    });

    createChart('chart-top-contributors', {
        type: 'bar',
        data: {
            labels: topContribs.map((c) => c.username),
            datasets: [{
                label: 'Commits',
                data: topContribs.map((c) => c.totalCommits),
                backgroundColor: p.accent,
                borderRadius: 3
            }]
        },
        options: {
            ...baseChartOptions(false),
            indexAxis: 'y'
        }
    });
}

function baseChartOptions(showLegend) {
    const p = getChartPalette();
    return {
        responsive: true,
        maintainAspectRatio: false,
        plugins: {
            legend: { display: showLegend, position: 'bottom', labels: { boxWidth: 10, color: p.textMuted } }
        },
        scales: {
            x: { grid: { display: false }, ticks: { color: p.textMuted, maxTicksLimit: 8, font: { size: 11 } } },
            y: { beginAtZero: true, grid: { color: p.border }, ticks: { color: p.textMuted, precision: 0, font: { size: 11 } } }
        }
    };
}

function doughnutOptions() {
    const p = getChartPalette();
    return {
        responsive: true,
        maintainAspectRatio: false,
        cutout: '64%',
        plugins: {
            legend: { position: 'bottom', labels: { boxWidth: 10, color: p.textMuted, font: { size: 11.5 } } }
        }
    };
}

function syncBadgeClass(status) {
    if (status === 'COMPLETED' || status === 'SYNCED') return 'badge-success';
    if (status === 'FAILED') return 'badge-danger';
    if (status === 'PARTIAL' || status === 'RUNNING') return 'badge-warning';
    return 'badge-neutral';
}
