import {
    apiRequest, buildQuery, escapeHtml, formatNumber, formatRelativeTime,
    renderEmptyState, renderErrorState, renderLoading, renderPagination
} from './api.js';

const state = {
    search: '',
    repositoryId: '',
    sortBy: 'commits',
    page: 0,
    size: 20
};

export async function renderContributors(container, ctx) {
    container.innerHTML = renderLoading('Loading contributors...');
    try {
        const [paged, reposPage] = await Promise.all([
            apiRequest('/api/contributors' + buildQuery(state)),
            apiRequest('/api/repositories?size=100&sortBy=name')
        ]);

        const contributors = paged.content || [];
        const repos = reposPage.content || [];

        container.innerHTML = `
            <div class="page-header">
                <div>
                    <h2 style="margin:0;font-size:17px;">Contributors</h2>
                    <p class="page-header-desc">Track commits, pull requests, issues, and repository ownership across authors.</p>
                </div>
            </div>

            <div class="card">
                <div class="toolbar">
                    <input type="search" id="contrib-search" class="input" style="min-width:220px;flex:1;"
                           placeholder="Search username, full name, or email..." value="${escapeHtml(state.search)}">
                    <select id="contrib-repo-filter" class="select">
                        <option value="">All repositories</option>
                        ${repos.map((r) => `<option value="${r.id}" ${String(state.repositoryId) === String(r.id) ? 'selected' : ''}>${escapeHtml(r.fullName)}</option>`).join('')}
                    </select>
                    <select id="contrib-sort" class="select">
                        <option value="commits" ${state.sortBy === 'commits' ? 'selected' : ''}>Sort: Commits</option>
                        <option value="prs" ${state.sortBy === 'prs' ? 'selected' : ''}>Sort: Pull Requests</option>
                        <option value="issues" ${state.sortBy === 'issues' ? 'selected' : ''}>Sort: Issues Created</option>
                        <option value="recent" ${state.sortBy === 'recent' ? 'selected' : ''}>Sort: Most Recent</option>
                        <option value="name" ${state.sortBy === 'name' ? 'selected' : ''}>Sort: Username</option>
                    </select>
                </div>

                ${contributors.length === 0
                    ? renderEmptyState('No contributors found', 'Synchronize repositories or clear your search filters.')
                    : `<div class="table-wrap"><table class="table">
                        <thead>
                            <tr>
                                <th>Contributor</th>
                                <th>Commits</th>
                                <th>Pull Requests</th>
                                <th>Issues Created</th>
                                <th>Most Active Repository</th>
                                <th>Last Contribution</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${contributors.map((c) => `
                                <tr data-open-contrib="${c.id}" style="cursor:pointer;">
                                    <td>
                                        <div style="display:flex;align-items:center;gap:10px;">
                                            <img src="${escapeHtml(c.avatarUrl || 'assets/logo.svg')}" alt="" class="avatar-md">
                                            <div>
                                                <strong>${escapeHtml(c.fullName || c.username)}</strong>
                                                <div class="text-muted" style="font-size:12px;">@${escapeHtml(c.username)}</div>
                                            </div>
                                        </div>
                                    </td>
                                    <td class="mono">${formatNumber(c.totalCommits)}</td>
                                    <td class="mono">${formatNumber(c.totalPullRequests)}</td>
                                    <td class="mono">${formatNumber(c.totalIssuesCreated)}</td>
                                    <td>
                                        ${c.mostActiveRepository
                                            ? `<a href="#/repositories/${c.mostActiveRepositoryId}" class="contrib-repo-link">${escapeHtml(c.mostActiveRepository)}</a>`
                                            : '<span class="text-muted">—</span>'}
                                    </td>
                                    <td>${formatRelativeTime(c.lastContributionAt)}</td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table></div>`
                }

                ${renderPagination(paged, 'contributors')}
            </div>
        `;

        let debounce;
        document.getElementById('contrib-search')?.addEventListener('input', (e) => {
            clearTimeout(debounce);
            debounce = setTimeout(() => {
                state.search = e.target.value;
                state.page = 0;
                renderContributors(container, ctx);
            }, 280);
        });
        document.getElementById('contrib-repo-filter')?.addEventListener('change', (e) => {
            state.repositoryId = e.target.value;
            state.page = 0;
            renderContributors(container, ctx);
        });
        document.getElementById('contrib-sort')?.addEventListener('change', (e) => {
            state.sortBy = e.target.value;
            state.page = 0;
            renderContributors(container, ctx);
        });
        container.querySelectorAll('[data-page-prefix="contributors"]').forEach((btn) => {
            btn.addEventListener('click', () => {
                state.page = Number(btn.dataset.page);
                renderContributors(container, ctx);
            });
        });
        container.querySelectorAll('[data-open-contrib]').forEach((row) => {
            row.addEventListener('click', (e) => {
                if (e.target.closest('.contrib-repo-link')) return;
                window.location.hash = `#/contributors/${row.dataset.openContrib}`;
            });
        });
    } catch (err) {
        container.innerHTML = renderErrorState('Unable to load contributors', err, 'retry-contribs');
        document.getElementById('retry-contribs')?.addEventListener('click', () => renderContributors(container, ctx));
    }
}
