import {
    apiRequest, buildQuery, createChart, escapeHtml, formatNumber,
    getChartPalette, renderEmptyState, renderErrorState, renderLoading
} from './api.js';

const state = {
    range: '30d',
    startDate: '',
    endDate: ''
};

export async function renderAnalytics(container, ctx) {
    container.innerHTML = renderLoading('Calculating repository & developer analytics...');
    try {
        const query = buildQuery({
            range: state.range,
            startDate: state.range === 'custom' ? state.startDate : '',
            endDate: state.range === 'custom' ? state.endDate : ''
        });

        const [overview, commits, contributors] = await Promise.all([
            apiRequest('/api/analytics/overview' + query),
            apiRequest('/api/analytics/commits' + query),
            apiRequest('/api/analytics/contributors' + query)
        ]);

        const avgRes = overview.avgIssueResolutionHours !== null && overview.avgIssueResolutionHours !== undefined
            ? `${overview.avgIssueResolutionHours}h`
            : 'Insufficient data';

        container.innerHTML = `
            <div class="page-header">
                <div>
                    <h2 style="margin:0;font-size:17px;">Engineering Analytics</h2>
                    <p class="page-header-desc">Window: ${escapeHtml(overview.startDate)} to ${escapeHtml(overview.endDate)} (synchronized database records)</p>
                </div>
                <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap;">
                    ${['7d', '30d', '90d', '12m'].map((r) => `
                        <button type="button" class="btn btn-sm ${state.range === r ? 'btn-primary' : ''}" data-range="${r}">${r.toUpperCase()}</button>
                    `).join('')}
                    <input type="date" id="analytics-start" class="input" style="height:30px;" value="${escapeHtml(state.startDate || overview.startDate)}">
                    <input type="date" id="analytics-end" class="input" style="height:30px;" value="${escapeHtml(state.endDate || overview.endDate)}">
                    <button type="button" id="apply-custom-range" class="btn btn-sm ${state.range === 'custom' ? 'btn-primary' : ''}">Apply</button>
                </div>
            </div>

            <section class="kpi-grid" style="grid-template-columns:repeat(4, minmax(0, 1fr));">
                <div class="kpi-card">
                    <span class="kpi-label">Commits in Range</span>
                    <span class="kpi-value">${formatNumber(overview.totalCommitsInRange)}</span>
                </div>
                <div class="kpi-card">
                    <span class="kpi-label">PR Merge Rate</span>
                    <span class="kpi-value">${overview.prMergeRatePercent}%</span>
                    <span class="kpi-meta">${formatNumber(overview.mergedPrsInRange)} of ${formatNumber(overview.totalPrsInRange)} PRs merged</span>
                </div>
                <div class="kpi-card">
                    <span class="kpi-label">Avg Issue Resolution Time</span>
                    <span class="kpi-value">${escapeHtml(avgRes)}</span>
                    <span class="kpi-meta">${formatNumber(overview.closedIssuesInRange)} closed of ${formatNumber(overview.totalIssuesInRange)}</span>
                </div>
                <div class="kpi-card">
                    <span class="kpi-label">Active Contributors</span>
                    <span class="kpi-value">${formatNumber(contributors.activeContributors)}</span>
                </div>
            </section>

            <section class="grid-2">
                <div class="card">
                    <div class="card-header"><h3 class="card-title">Commit Trends (Daily)</h3></div>
                    <div class="chart-box"><canvas id="an-daily-commits"></canvas></div>
                </div>
                <div class="card">
                    <div class="card-header"><h3 class="card-title">Repository Growth (Cumulative)</h3></div>
                    <div class="chart-box"><canvas id="an-repo-growth"></canvas></div>
                </div>
            </section>

            <section class="grid-3">
                <div class="card">
                    <div class="card-header"><h3 class="card-title">Activity by Day of Week</h3></div>
                    <div class="chart-box-sm"><canvas id="an-weekday"></canvas></div>
                </div>
                <div class="card">
                    <div class="card-header"><h3 class="card-title">Monthly Commit Volume</h3></div>
                    <div class="chart-box-sm"><canvas id="an-monthly"></canvas></div>
                </div>
                <div class="card">
                    <div class="card-header"><h3 class="card-title">Language Distribution</h3></div>
                    <div class="chart-box-sm"><canvas id="an-languages"></canvas></div>
                </div>
            </section>

            <section class="grid-2">
                <div class="card">
                    <div class="card-header"><h3 class="card-title">Repository Comparison</h3></div>
                    <div class="chart-box"><canvas id="an-repo-compare"></canvas></div>
                </div>
                <div class="card">
                    <div class="card-header"><h3 class="card-title">Contributor Activity in Range</h3></div>
                    <div class="chart-box"><canvas id="an-contrib-activity"></canvas></div>
                </div>
            </section>

            <div class="card">
                <div class="card-header"><h3 class="card-title">Most Active Projects</h3></div>
                ${(overview.mostActiveProjects || []).length
                    ? `<div class="table-wrap"><table class="table">
                        <thead><tr><th>Repository</th><th>Language</th><th>Commits</th><th>Pull Requests</th><th>Issues</th><th>Activity Score</th></tr></thead>
                        <tbody>${overview.mostActiveProjects.map((p) => `
                            <tr>
                                <td><a href="#/repositories/${p.repositoryId}"><strong>${escapeHtml(p.fullName)}</strong></a></td>
                                <td>${p.language ? `<span class="badge badge-neutral">${escapeHtml(p.language)}</span>` : '—'}</td>
                                <td class="mono">${formatNumber(p.commits)}</td>
                                <td class="mono">${formatNumber(p.pullRequests)}</td>
                                <td class="mono">${formatNumber(p.issues)}</td>
                                <td class="mono"><strong>${formatNumber(p.totalActivityScore)}</strong></td>
                            </tr>
                        `).join('')}</tbody>
                    </table></div>`
                    : renderEmptyState('No project activity in range', 'Try expanding the date window or synchronizing repositories.')
                }
            </div>
        `;

        container.querySelectorAll('[data-range]').forEach((btn) => {
            btn.addEventListener('click', () => {
                state.range = btn.dataset.range;
                state.startDate = '';
                state.endDate = '';
                renderAnalytics(container, ctx);
            });
        });

        document.getElementById('apply-custom-range')?.addEventListener('click', () => {
            const s = document.getElementById('analytics-start').value;
            const e = document.getElementById('analytics-end').value;
            if (s && e && e >= s) {
                state.range = 'custom';
                state.startDate = s;
                state.endDate = e;
                renderAnalytics(container, ctx);
            }
        });

        renderAnalyticsCharts(overview, commits, contributors);
    } catch (err) {
        container.innerHTML = renderErrorState('Unable to load analytics', err, 'retry-analytics');
        document.getElementById('retry-analytics')?.addEventListener('click', () => renderAnalytics(container, ctx));
    }
}

function renderAnalyticsCharts(overview, commits, contributors) {
    const p = getChartPalette();

    createChart('an-daily-commits', {
        type: 'line',
        data: {
            labels: (commits.dailyTrend || []).map((d) => d.date.slice(5)),
            datasets: [{
                label: 'Commits',
                data: (commits.dailyTrend || []).map((d) => d.commits),
                borderColor: p.accent,
                backgroundColor: p.accent + '22',
                fill: true,
                tension: 0.25
            }]
        },
        options: chartOpts(false)
    });

    createChart('an-repo-growth', {
        type: 'line',
        data: {
            labels: (overview.repositoryGrowth || []).map((g) => g.month),
            datasets: [{
                label: 'Total Repositories',
                data: (overview.repositoryGrowth || []).map((g) => g.cumulativeRepositories),
                borderColor: p.info,
                backgroundColor: p.info + '22',
                fill: true,
                tension: 0.2
            }]
        },
        options: chartOpts(false)
    });

    createChart('an-weekday', {
        type: 'bar',
        data: {
            labels: (commits.byDayOfWeek || []).map((w) => w.day),
            datasets: [{
                label: 'Commits',
                data: (commits.byDayOfWeek || []).map((w) => w.commits),
                backgroundColor: p.sage,
                borderRadius: 3
            }]
        },
        options: chartOpts(false)
    });

    createChart('an-monthly', {
        type: 'bar',
        data: {
            labels: (commits.monthlyTrend || []).map((m) => m.month),
            datasets: [{
                label: 'Commits',
                data: (commits.monthlyTrend || []).map((m) => m.commits),
                backgroundColor: p.accent,
                borderRadius: 3
            }]
        },
        options: chartOpts(false)
    });

    const langs = Object.entries(overview.languageDistribution || {});
    const palette = [p.accent, p.info, p.warning, p.sage, '#7D6B5D', '#8C9B8E'];
    createChart('an-languages', {
        type: 'doughnut',
        data: {
            labels: langs.length ? langs.map(([k]) => k) : ['No data'],
            datasets: [{
                data: langs.length ? langs.map(([, v]) => v) : [1],
                backgroundColor: langs.length ? langs.map((_, i) => palette[i % palette.length]) : [p.border],
                borderWidth: 0
            }]
        },
        options: {
            responsive: true,
            maintainAspectRatio: false,
            cutout: '62%',
            plugins: { legend: { position: 'bottom', labels: { boxWidth: 10, color: p.textMuted } } }
        }
    });

    const comp = overview.repositoryComparison || [];
    createChart('an-repo-compare', {
        type: 'bar',
        data: {
            labels: comp.map((c) => c.fullName.split('/')[1] || c.fullName),
            datasets: [
                { label: 'Commits', data: comp.map((c) => c.commits), backgroundColor: p.accent },
                { label: 'PRs', data: comp.map((c) => c.pullRequests), backgroundColor: p.info },
                { label: 'Issues', data: comp.map((c) => c.issues), backgroundColor: p.warning }
            ]
        },
        options: chartOpts(true)
    });

    const topContribs = contributors.topContributors || [];
    createChart('an-contrib-activity', {
        type: 'bar',
        data: {
            labels: topContribs.map((c) => c.username),
            datasets: [
                { label: 'Commits', data: topContribs.map((c) => c.commitsInRange), backgroundColor: p.accent },
                { label: 'PRs', data: topContribs.map((c) => c.prsInRange), backgroundColor: p.info }
            ]
        },
        options: { ...chartOpts(true), indexAxis: 'y' }
    });
}

function chartOpts(showLegend) {
    const p = getChartPalette();
    return {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { display: showLegend, position: 'bottom', labels: { boxWidth: 10, color: p.textMuted } } },
        scales: {
            x: { grid: { display: false }, ticks: { color: p.textMuted, maxTicksLimit: 8 } },
            y: { beginAtZero: true, grid: { color: p.border }, ticks: { color: p.textMuted, precision: 0 } }
        }
    };
}
