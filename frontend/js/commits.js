import {
    apiRequest, buildQuery, escapeHtml, formatDateTime, formatRelativeTime,
    renderEmptyState, renderErrorState, renderLoading, renderPagination
} from './api.js';

const state = {
    search: '',
    repositoryId: '',
    contributorId: '',
    from: '',
    to: '',
    page: 0,
    size: 25
};

export async function renderCommits(container, ctx, initialQuery = '') {
    if (initialQuery) {
        state.search = initialQuery;
        state.page = 0;
    }

    container.innerHTML = renderLoading('Loading commits...');
    try {
        const [paged, reposPage, contribsPage] = await Promise.all([
            apiRequest('/api/commits' + buildQuery(state)),
            apiRequest('/api/repositories?size=100&sortBy=name'),
            apiRequest('/api/contributors?size=100&sortBy=name')
        ]);

        const commits = paged.content || [];
        const repos = reposPage.content || [];
        const contribs = contribsPage.content || [];

        container.innerHTML = `
            <div class="page-header">
                <div>
                    <h2 style="margin:0;font-size:17px;">Commits Explorer</h2>
                    <p class="page-header-desc">Inspect commit history across synchronized repositories and contributors.</p>
                </div>
            </div>

            <div class="card">
                <div class="toolbar">
                    <input type="search" id="commit-search" class="input" style="min-width:210px;flex:1;"
                           placeholder="Search commit message, SHA, or author..." value="${escapeHtml(state.search)}">
                    <select id="commit-repo-filter" class="select">
                        <option value="">All repositories</option>
                        ${repos.map((r) => `<option value="${r.id}" ${String(state.repositoryId) === String(r.id) ? 'selected' : ''}>${escapeHtml(r.fullName)}</option>`).join('')}
                    </select>
                    <select id="commit-contrib-filter" class="select">
                        <option value="">All contributors</option>
                        ${contribs.map((c) => `<option value="${c.id}" ${String(state.contributorId) === String(c.id) ? 'selected' : ''}>@${escapeHtml(c.username)}</option>`).join('')}
                    </select>
                    <input type="date" id="commit-from" class="input" value="${escapeHtml(state.from)}" title="From date" aria-label="From date">
                    <input type="date" id="commit-to" class="input" value="${escapeHtml(state.to)}" title="To date" aria-label="To date">
                </div>

                ${commits.length === 0
                    ? renderEmptyState('No commits found', 'No synchronized commits match your filters.')
                    : `<div class="table-wrap"><table class="table">
                        <thead>
                            <tr>
                                <th>Hash</th>
                                <th>Commit Message</th>
                                <th>Author</th>
                                <th>Repository</th>
                                <th>Branch</th>
                                <th>Committed</th>
                                <th>GitHub</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${commits.map((c) => `
                                <tr>
                                    <td class="mono"><span class="badge badge-neutral">${escapeHtml(c.shortSha)}</span></td>
                                    <td style="max-width:440px;">
                                        <strong>${escapeHtml(c.message.split('\n')[0])}</strong>
                                    </td>
                                    <td>
                                        <div style="display:flex;align-items:center;gap:6px;">
                                            <img src="${escapeHtml(c.authorAvatarUrl || 'assets/logo.svg')}" alt="" class="avatar-sm">
                                            <span>${escapeHtml(c.authorLogin || c.authorName || 'Unknown')}</span>
                                        </div>
                                    </td>
                                    <td><a href="#/repositories/${c.repositoryId}">${escapeHtml(c.repositoryFullName)}</a></td>
                                    <td class="mono">${escapeHtml(c.branchName || '—')}</td>
                                    <td title="${escapeHtml(formatDateTime(c.committedAt))}">${formatRelativeTime(c.committedAt)}</td>
                                    <td>${c.htmlUrl ? `<a href="${escapeHtml(c.htmlUrl)}" target="_blank" rel="noopener">Commit ↗</a>` : '—'}</td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table></div>`
                }

                ${renderPagination(paged, 'commits')}
            </div>
        `;

        const reload = () => renderCommits(container, ctx);
        let debounce;
        document.getElementById('commit-search')?.addEventListener('input', (e) => {
            clearTimeout(debounce);
            debounce = setTimeout(() => { state.search = e.target.value; state.page = 0; reload(); }, 280);
        });
        document.getElementById('commit-repo-filter')?.addEventListener('change', (e) => { state.repositoryId = e.target.value; state.page = 0; reload(); });
        document.getElementById('commit-contrib-filter')?.addEventListener('change', (e) => { state.contributorId = e.target.value; state.page = 0; reload(); });
        document.getElementById('commit-from')?.addEventListener('change', (e) => { state.from = e.target.value; state.page = 0; reload(); });
        document.getElementById('commit-to')?.addEventListener('change', (e) => { state.to = e.target.value; state.page = 0; reload(); });
        container.querySelectorAll('[data-page-prefix="commits"]').forEach((btn) => {
            btn.addEventListener('click', () => { state.page = Number(btn.dataset.page); reload(); });
        });
    } catch (err) {
        container.innerHTML = renderErrorState('Unable to load commits', err, 'retry-commits');
        document.getElementById('retry-commits')?.addEventListener('click', () => renderCommits(container, ctx));
    }
}
