import {
    apiRequest, createChart, escapeHtml, formatNumber, formatRelativeTime,
    getChartPalette, renderErrorState, renderLoading
} from './api.js';

export async function renderContributorDetail(container, ctx, contributorId) {
    container.innerHTML = renderLoading('Loading contributor profile...');
    try {
        const detail = await apiRequest(`/api/contributors/${contributorId}`);
        const c = detail.contributor;
        const repos = detail.repositories || [];
        const trend = detail.contributionsOverTime || [];
        const commits = detail.recentCommits || [];

        container.innerHTML = `
            <div style="margin-bottom:10px;">
                <a href="#/contributors" class="text-secondary" style="font-size:12.5px;">← Back to Contributors</a>
            </div>
            <div class="card" style="margin-bottom:16px;">
                <div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:14px;">
                    <div style="display:flex;align-items:center;gap:14px;">
                        <img src="${escapeHtml(c.avatarUrl || 'assets/logo.svg')}" alt="" class="avatar-lg">
                        <div>
                            <h2 style="margin:0;font-size:18px;">${escapeHtml(c.fullName || c.username)}</h2>
                            <div class="text-muted" style="font-size:13px;">@${escapeHtml(c.username)} ${c.email ? `· ${escapeHtml(c.email)}` : ''}</div>
                            <div class="text-secondary" style="font-size:12px;margin-top:4px;">
                                Most active in ${c.mostActiveRepository ? `<a href="#/repositories/${c.mostActiveRepositoryId}">${escapeHtml(c.mostActiveRepository)}</a>` : '—'}
                                · Last active ${formatRelativeTime(c.lastContributionAt)}
                            </div>
                        </div>
                    </div>
                    ${c.profileUrl ? `<a href="${escapeHtml(c.profileUrl)}" target="_blank" rel="noopener" class="btn">GitHub Profile ↗</a>` : ''}
                </div>
            </div>

            <section class="kpi-grid" style="grid-template-columns:repeat(4, minmax(0, 1fr));">
                <div class="kpi-card"><span class="kpi-label">Total Commits</span><span class="kpi-value">${formatNumber(c.totalCommits)}</span></div>
                <div class="kpi-card"><span class="kpi-label">Pull Requests</span><span class="kpi-value">${formatNumber(c.totalPullRequests)}</span></div>
                <div class="kpi-card"><span class="kpi-label">Issues Created</span><span class="kpi-value">${formatNumber(c.totalIssuesCreated)}</span></div>
                <div class="kpi-card"><span class="kpi-label">Repositories</span><span class="kpi-value">${formatNumber(repos.length)}</span></div>
            </section>

            <section class="grid-12">
                <div class="card">
                    <div class="card-header">
                        <div>
                            <h3 class="card-title">Contributions Over Time (30 Days)</h3>
                            <p class="card-subtitle">Daily commit frequency</p>
                        </div>
                    </div>
                    <div class="chart-box"><canvas id="contrib-trend-chart"></canvas></div>
                </div>

                <div class="card">
                    <div class="card-header"><h3 class="card-title">Repository Breakdown</h3></div>
                    ${repos.length ? `
                        <div class="table-wrap"><table class="table">
                            <thead><tr><th>Repository</th><th>Commits</th><th>Last Active</th></tr></thead>
                            <tbody>${repos.map((r) => `
                                <tr>
                                    <td><a href="#/repositories/${r.repositoryId}">${escapeHtml(r.repositoryFullName)}</a></td>
                                    <td class="mono">${formatNumber(r.commitsCount)}</td>
                                    <td>${formatRelativeTime(r.lastContributionAt)}</td>
                                </tr>
                            `).join('')}</tbody>
                        </table></div>
                    ` : '<p class="text-muted">No repository breakdown available.</p>'}
                </div>
            </section>

            <div class="card">
                <div class="card-header"><h3 class="card-title">Recent Commits</h3></div>
                ${commits.length ? `
                    <div class="table-wrap"><table class="table">
                        <thead><tr><th>SHA</th><th>Message</th><th>Repository</th><th>Date</th><th>Link</th></tr></thead>
                        <tbody>${commits.map((cm) => `
                            <tr>
                                <td class="mono">${escapeHtml(cm.shortSha)}</td>
                                <td>${escapeHtml(cm.message.split('\n')[0])}</td>
                                <td><a href="#/repositories/${cm.repositoryId}">${escapeHtml(cm.repositoryFullName)}</a></td>
                                <td>${formatRelativeTime(cm.committedAt)}</td>
                                <td>${cm.htmlUrl ? `<a href="${escapeHtml(cm.htmlUrl)}" target="_blank" rel="noopener">GitHub ↗</a>` : '—'}</td>
                            </tr>
                        `).join('')}</tbody>
                    </table></div>
                ` : '<p class="text-muted">No recent commits recorded.</p>'}
            </div>
        `;

        const p = getChartPalette();
        createChart('contrib-trend-chart', {
            type: 'bar',
            data: {
                labels: trend.map((pt) => pt.date.slice(5)),
                datasets: [{
                    label: 'Commits',
                    data: trend.map((pt) => pt.commits),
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
    } catch (err) {
        container.innerHTML = renderErrorState('Contributor profile unavailable', err, 'retry-contrib-detail');
        document.getElementById('retry-contrib-detail')?.addEventListener('click', () =>
            renderContributorDetail(container, ctx, contributorId));
    }
}
