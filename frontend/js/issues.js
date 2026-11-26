import {
    apiRequest, buildQuery, escapeHtml, formatDateTime, formatRelativeTime,
    openModal, renderEmptyState, renderErrorState, renderLoading, renderPagination, showToast
} from './api.js';

const state = {
    state: 'ALL',
    repositoryId: '',
    label: '',
    assignedToMe: false,
    unassigned: false,
    search: '',
    page: 0,
    size: 20
};

export async function renderIssues(container, ctx, initialQuery = '') {
    if (initialQuery) {
        state.search = initialQuery;
        state.page = 0;
    }

    container.innerHTML = renderLoading('Loading issues...');
    try {
        const [paged, reposPage] = await Promise.all([
            apiRequest('/api/issues' + buildQuery({
                state: state.state,
                repositoryId: state.repositoryId,
                label: state.label,
                assignedToMe: state.assignedToMe ? true : '',
                unassigned: state.unassigned ? true : '',
                search: state.search,
                page: state.page,
                size: state.size
            })),
            apiRequest('/api/repositories?size=100&sortBy=name')
        ]);

        const issues = paged.content || [];
        const repos = reposPage.content || [];

        container.innerHTML = `
            <div class="page-header">
                <div>
                    <h2 style="margin:0;font-size:17px;">Issues Management</h2>
                    <p class="page-header-desc">Track open and closed issues across synchronized GitHub repositories.</p>
                </div>
                <button type="button" id="issues-sync-btn" class="btn btn-primary">Sync from GitHub</button>
            </div>

            <div class="card">
                <div class="toolbar">
                    <input type="search" id="issue-search" class="input" style="min-width:200px;flex:1;"
                           placeholder="Search issue title or author..." value="${escapeHtml(state.search)}">
                    <select id="issue-state-filter" class="select">
                        <option value="ALL" ${state.state === 'ALL' ? 'selected' : ''}>All statuses</option>
                        <option value="OPEN" ${state.state === 'OPEN' ? 'selected' : ''}>Open</option>
                        <option value="CLOSED" ${state.state === 'CLOSED' ? 'selected' : ''}>Closed</option>
                    </select>
                    <select id="issue-repo-filter" class="select">
                        <option value="">All repositories</option>
                        ${repos.map((r) => `<option value="${r.id}" ${String(state.repositoryId) === String(r.id) ? 'selected' : ''}>${escapeHtml(r.fullName)}</option>`).join('')}
                    </select>
                    <input type="text" id="issue-label-filter" class="input" style="width:140px;"
                           placeholder="Filter label..." value="${escapeHtml(state.label)}">
                    <label class="checkbox-pill">
                        <input type="checkbox" id="issue-assigned-me" ${state.assignedToMe ? 'checked' : ''}> Assigned to me
                    </label>
                    <label class="checkbox-pill">
                        <input type="checkbox" id="issue-unassigned" ${state.unassigned ? 'checked' : ''}> Unassigned
                    </label>
                </div>

                ${issues.length === 0
                    ? renderEmptyState('No issues found', 'No synchronized issues match the current filters.')
                    : `<div class="table-wrap"><table class="table">
                        <thead>
                            <tr>
                                <th>Issue</th>
                                <th>Repository</th>
                                <th>Author</th>
                                <th>Assignees</th>
                                <th>Labels</th>
                                <th>Created</th>
                                <th>Updated</th>
                                <th>Status</th>
                                <th>GitHub</th>
                            </tr>
                        </thead>
                        <tbody>
                            ${issues.map((i) => `
                                <tr data-issue-id="${i.id}" style="cursor:pointer;">
                                    <td>
                                        <span class="mono text-muted">#${i.issueNumber}</span>
                                        <strong style="margin-left:4px;">${escapeHtml(i.title)}</strong>
                                    </td>
                                    <td><a href="#/repositories/${i.repositoryId}" class="stop-row-nav">${escapeHtml(i.repositoryFullName)}</a></td>
                                    <td>${escapeHtml(i.authorLogin || '—')}</td>
                                    <td>${(i.assignees || []).length ? escapeHtml(i.assignees.join(', ')) : '<span class="text-muted">Unassigned</span>'}</td>
                                    <td>
                                        ${(i.labels || []).map((l) => `<span class="badge badge-neutral" style="margin-right:3px;">${escapeHtml(l.name)}</span>`).join('') || '<span class="text-muted">—</span>'}
                                    </td>
                                    <td>${formatRelativeTime(i.createdAt)}</td>
                                    <td>${formatRelativeTime(i.updatedAt)}</td>
                                    <td><span class="badge ${i.state === 'OPEN' ? 'badge-success' : 'badge-neutral'}">${escapeHtml(i.state)}</span></td>
                                    <td><a href="${escapeHtml(i.htmlUrl)}" target="_blank" rel="noopener" class="stop-row-nav">Open ↗</a></td>
                                </tr>
                            `).join('')}
                        </tbody>
                    </table></div>`
                }

                ${renderPagination(paged, 'issues')}
            </div>
        `;

        const reload = () => renderIssues(container, ctx);
        let debounce;
        document.getElementById('issue-search')?.addEventListener('input', (e) => {
            clearTimeout(debounce);
            debounce = setTimeout(() => { state.search = e.target.value; state.page = 0; reload(); }, 280);
        });
        document.getElementById('issue-label-filter')?.addEventListener('input', (e) => {
            clearTimeout(debounce);
            debounce = setTimeout(() => { state.label = e.target.value; state.page = 0; reload(); }, 300);
        });
        document.getElementById('issue-state-filter')?.addEventListener('change', (e) => { state.state = e.target.value; state.page = 0; reload(); });
        document.getElementById('issue-repo-filter')?.addEventListener('change', (e) => { state.repositoryId = e.target.value; state.page = 0; reload(); });
        document.getElementById('issue-assigned-me')?.addEventListener('change', (e) => {
            state.assignedToMe = e.target.checked;
            if (state.assignedToMe) state.unassigned = false;
            state.page = 0;
            reload();
        });
        document.getElementById('issue-unassigned')?.addEventListener('change', (e) => {
            state.unassigned = e.target.checked;
            if (state.unassigned) state.assignedToMe = false;
            state.page = 0;
            reload();
        });
        container.querySelectorAll('[data-page-prefix="issues"]').forEach((btn) => {
            btn.addEventListener('click', () => { state.page = Number(btn.dataset.page); reload(); });
        });
        container.querySelectorAll('[data-issue-id]').forEach((row) => {
            row.addEventListener('click', async (e) => {
                if (e.target.closest('.stop-row-nav')) return;
                const issue = await apiRequest(`/api/issues/${row.dataset.issueId}`);
                openModal(`Issue #${issue.issueNumber} — ${issue.repositoryFullName}`, `
                    <div style="display:flex;flex-direction:column;gap:10px;">
                        <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap;">
                            <span class="badge ${issue.state === 'OPEN' ? 'badge-success' : 'badge-neutral'}">${escapeHtml(issue.state)}</span>
                            <span class="text-muted">Opened by @${escapeHtml(issue.authorLogin || 'unknown')} · ${formatDateTime(issue.createdAt)}</span>
                        </div>
                        <h3 style="margin:0;font-size:15px;">${escapeHtml(issue.title)}</h3>
                        <pre class="markdown-pre" style="background:var(--bg-surface-muted);padding:12px;border-radius:6px;">${escapeHtml(issue.body || 'No issue description provided.')}</pre>
                        <div style="display:flex;justify-content:flex-end;">
                            <a href="${escapeHtml(issue.htmlUrl)}" target="_blank" rel="noopener" class="btn btn-primary">Open on GitHub ↗</a>
                        </div>
                    </div>
                `);
            });
        });

        document.getElementById('issues-sync-btn')?.addEventListener('click', async (ev) => {
            const btn = ev.currentTarget;
            btn.disabled = true;
            btn.textContent = 'Syncing...';
            try {
                const res = await apiRequest('/api/repositories/sync', { method: 'POST' });
                showToast(res.message || 'Issues synchronized', 'success');
                await ctx.refreshHeader();
                reload();
            } catch (err) {
                showToast(err.message, 'error');
                btn.disabled = false;
                btn.textContent = 'Sync from GitHub';
            }
        });
    } catch (err) {
        container.innerHTML = renderErrorState('Unable to load issues', err, 'retry-issues');
        document.getElementById('retry-issues')?.addEventListener('click', () => renderIssues(container, ctx));
    }
}
