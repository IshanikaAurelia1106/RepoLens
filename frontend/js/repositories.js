import {
    apiRequest, buildQuery, closeModal, escapeHtml, formatNumber, formatRelativeTime,
    openModal, renderEmptyState, renderErrorState, renderLoading, renderPagination, showToast
} from './api.js';

const state = {
    search: '',
    owner: '',
    language: '',
    starred: '',
    archived: '',
    sortBy: 'activity',
    view: 'grid',
    page: 0,
    size: 12
};

export async function renderRepositories(container, ctx, initialQuery = '') {
    if (initialQuery) {
        state.search = initialQuery;
        state.page = 0;
    }

    container.innerHTML = renderLoading('Loading repository library...');
    try {
        const [filters, paged] = await Promise.all([
            apiRequest('/api/repositories/filters'),
            apiRequest('/api/repositories' + buildQuery({
                search: state.search,
                owner: state.owner,
                language: state.language,
                starred: state.starred,
                archived: state.archived,
                sortBy: state.sortBy,
                page: state.page,
                size: state.size
            }))
        ]);

        const owners = filters.owners || [];
        const languages = filters.languages || [];
        const repos = paged.content || [];

        container.innerHTML = `
            <div class="page-header">
                <div>
                    <h2 style="margin:0;font-size:17px;">Repository Library</h2>
                    <p class="page-header-desc">Browse, filter, and synchronize connected GitHub repositories.</p>
                </div>
                <div style="display:flex;gap:8px;flex-wrap:wrap;">
                    <button type="button" id="add-repo-btn" class="btn">+ Add Repository</button>
                    <button type="button" id="sync-all-repos-btn" class="btn btn-primary">Sync Repositories</button>
                </div>
            </div>

            <div class="card">
                <div class="toolbar">
                    <input type="search" id="repo-search" class="input" style="min-width:210px;flex:1;"
                           placeholder="Search repository name or description..." value="${escapeHtml(state.search)}">
                    <select id="repo-owner-filter" class="select" aria-label="Filter by owner">
                        <option value="">All owners</option>
                        ${owners.map((o) => `<option value="${escapeHtml(o)}" ${state.owner === o ? 'selected' : ''}>${escapeHtml(o)}</option>`).join('')}
                    </select>
                    <select id="repo-lang-filter" class="select" aria-label="Filter by language">
                        <option value="">All languages</option>
                        ${languages.map((l) => `<option value="${escapeHtml(l)}" ${state.language === l ? 'selected' : ''}>${escapeHtml(l)}</option>`).join('')}
                    </select>
                    <select id="repo-starred-filter" class="select" aria-label="Filter starred">
                        <option value="">All star states</option>
                        <option value="true" ${state.starred === 'true' ? 'selected' : ''}>Starred only</option>
                        <option value="false" ${state.starred === 'false' ? 'selected' : ''}>Not starred</option>
                    </select>
                    <select id="repo-archived-filter" class="select" aria-label="Filter archived">
                        <option value="">Active &amp; Archived</option>
                        <option value="false" ${state.archived === 'false' ? 'selected' : ''}>Active only</option>
                        <option value="true" ${state.archived === 'true' ? 'selected' : ''}>Archived only</option>
                    </select>
                    <select id="repo-sort" class="select" aria-label="Sort repositories">
                        <option value="activity" ${state.sortBy === 'activity' ? 'selected' : ''}>Sort: Recent activity</option>
                        <option value="stars" ${state.sortBy === 'stars' ? 'selected' : ''}>Sort: Stars</option>
                        <option value="forks" ${state.sortBy === 'forks' ? 'selected' : ''}>Sort: Forks</option>
                        <option value="name" ${state.sortBy === 'name' ? 'selected' : ''}>Sort: Name</option>
                    </select>
                    <div style="display:flex;gap:4px;">
                        <button type="button" class="btn btn-sm ${state.view === 'grid' ? 'btn-primary' : ''}" id="view-grid-btn">Grid</button>
                        <button type="button" class="btn btn-sm ${state.view === 'table' ? 'btn-primary' : ''}" id="view-table-btn">Table</button>
                    </div>
                </div>

                ${repos.length === 0
                    ? renderEmptyState(
                        'No repositories match your criteria',
                        state.search || state.owner || state.language || state.starred || state.archived
                            ? 'Try adjusting or clearing your filters.'
                            : 'Synchronize your GitHub account or add a repository by owner/repo.',
                        `<button type="button" id="empty-clear-repo-filters" class="btn">Clear filters</button>`
                    )
                    : (state.view === 'grid' ? renderGrid(repos) : renderTable(repos))
                }

                ${renderPagination(paged, 'repos')}
            </div>
        `;

        bindEvents(container, ctx);
    } catch (err) {
        container.innerHTML = renderErrorState('Failed to load repositories', err, 'retry-repos-btn');
        document.getElementById('retry-repos-btn')?.addEventListener('click', () => renderRepositories(container, ctx));
    }
}

function renderGrid(repos) {
    return `
        <div class="repo-card-grid">
            ${repos.map((r) => `
                <div class="card repo-card" data-open-repo="${r.id}">
                    <div>
                        <div style="display:flex;justify-content:space-between;align-items:flex-start;gap:8px;margin-bottom:6px;">
                            <div style="min-width:0;">
                                <div class="text-muted" style="font-size:11.5px;">${escapeHtml(r.ownerLogin)}</div>
                                <strong style="font-size:14.5px;color:var(--text-primary);">${escapeHtml(r.name)}</strong>
                            </div>
                            <div style="display:flex;gap:4px;flex-wrap:wrap;">
                                <span class="badge badge-neutral">${r.isPrivate ? 'Private' : 'Public'}</span>
                                ${r.isArchived ? `<span class="badge badge-warning">Archived</span>` : ''}
                                ${r.isStarred ? `<span class="badge badge-accent">★ Starred</span>` : ''}
                            </div>
                        </div>
                        <p class="text-secondary" style="font-size:12.5px;margin:0 0 10px;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden;">
                            ${escapeHtml(r.description || 'No description provided.')}
                        </p>
                    </div>
                    <div>
                        <div class="repo-card-stats" style="margin-bottom:10px;">
                            ${r.language ? `<span class="badge badge-accent">${escapeHtml(r.language)}</span>` : ''}
                            <span>★ ${formatNumber(r.starsCount)}</span>
                            <span>⑂ ${formatNumber(r.forksCount)}</span>
                            <span>● ${formatNumber(r.openIssuesCount)} issues</span>
                        </div>
                        <div style="display:flex;justify-content:space-between;align-items:center;padding-top:8px;border-top:1px solid var(--border-subtle);font-size:11.5px;">
                            <span class="text-muted">Active ${formatRelativeTime(r.pushedAt)}</span>
                            <button type="button" class="btn btn-sm sync-single-repo-btn" data-repo-id="${r.id}">Sync</button>
                        </div>
                    </div>
                </div>
            `).join('')}
        </div>
    `;
}

function renderTable(repos) {
    return `
        <div class="table-wrap">
            <table class="table">
                <thead>
                    <tr>
                        <th>Repository</th>
                        <th>Language</th>
                        <th>Visibility</th>
                        <th>Status</th>
                        <th>Stars</th>
                        <th>Forks</th>
                        <th>Open Issues</th>
                        <th>Last Activity</th>
                        <th>Actions</th>
                    </tr>
                </thead>
                <tbody>
                    ${repos.map((r) => `
                        <tr data-open-repo="${r.id}" style="cursor:pointer;">
                            <td>
                                <strong>${escapeHtml(r.fullName)}</strong>
                                ${r.description ? `<div class="text-muted" style="font-size:12px;max-width:340px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${escapeHtml(r.description)}</div>` : ''}
                            </td>
                            <td>${r.language ? `<span class="badge badge-neutral">${escapeHtml(r.language)}</span>` : '—'}</td>
                            <td>${r.isPrivate ? 'Private' : 'Public'}</td>
                            <td>
                                ${r.isArchived ? `<span class="badge badge-warning">Archived</span>` : `<span class="badge badge-success">${escapeHtml(r.syncStatus)}</span>`}
                            </td>
                            <td class="mono">${formatNumber(r.starsCount)}</td>
                            <td class="mono">${formatNumber(r.forksCount)}</td>
                            <td class="mono">${formatNumber(r.openIssuesCount)}</td>
                            <td>${formatRelativeTime(r.pushedAt)}</td>
                            <td>
                                <button type="button" class="btn btn-sm sync-single-repo-btn" data-repo-id="${r.id}">Sync</button>
                            </td>
                        </tr>
                    `).join('')}
                </tbody>
            </table>
        </div>
    `;
}

function bindEvents(container, ctx) {
    const reload = () => renderRepositories(container, ctx);

    let debounce;
    document.getElementById('repo-search')?.addEventListener('input', (e) => {
        clearTimeout(debounce);
        debounce = setTimeout(() => {
            state.search = e.target.value;
            state.page = 0;
            reload();
        }, 280);
    });

    const bindSelect = (id, key) => {
        document.getElementById(id)?.addEventListener('change', (e) => {
            state[key] = e.target.value;
            state.page = 0;
            reload();
        });
    };
    bindSelect('repo-owner-filter', 'owner');
    bindSelect('repo-lang-filter', 'language');
    bindSelect('repo-starred-filter', 'starred');
    bindSelect('repo-archived-filter', 'archived');
    bindSelect('repo-sort', 'sortBy');

    document.getElementById('view-grid-btn')?.addEventListener('click', () => { state.view = 'grid'; reload(); });
    document.getElementById('view-table-btn')?.addEventListener('click', () => { state.view = 'table'; reload(); });

    document.getElementById('empty-clear-repo-filters')?.addEventListener('click', () => {
        Object.assign(state, { search: '', owner: '', language: '', starred: '', archived: '', page: 0 });
        reload();
    });

    container.querySelectorAll('[data-page-prefix="repos"]').forEach((btn) => {
        btn.addEventListener('click', () => {
            state.page = Number(btn.dataset.page);
            reload();
        });
    });

    container.querySelectorAll('[data-open-repo]').forEach((el) => {
        el.addEventListener('click', (e) => {
            if (e.target.closest('.sync-single-repo-btn')) return;
            window.location.hash = `#/repositories/${el.dataset.openRepo}`;
        });
    });

    container.querySelectorAll('.sync-single-repo-btn').forEach((btn) => {
        btn.addEventListener('click', async (e) => {
            e.stopPropagation();
            btn.disabled = true;
            btn.textContent = 'Syncing...';
            try {
                const res = await apiRequest(`/api/repositories/${btn.dataset.repoId}/sync`, { method: 'POST' });
                showToast(res.message || 'Repository synchronized', 'success');
                await ctx.refreshHeader();
                reload();
            } catch (err) {
                showToast(err.message, 'error');
                btn.disabled = false;
                btn.textContent = 'Sync';
            }
        });
    });

    document.getElementById('sync-all-repos-btn')?.addEventListener('click', async (btnEv) => {
        const btn = btnEv.currentTarget;
        btn.disabled = true;
        btn.textContent = 'Synchronizing...';
        try {
            const res = await apiRequest('/api/repositories/sync', { method: 'POST' });
            showToast(res.message || 'Synchronization completed', 'success');
            await ctx.refreshHeader();
            reload();
        } catch (err) {
            showToast(err.message, 'error');
            btn.disabled = false;
            btn.textContent = 'Sync Repositories';
        }
    });

    document.getElementById('add-repo-btn')?.addEventListener('click', () => {
        openModal('Add GitHub Repository', `
            <form id="add-repo-form" style="display:flex;flex-direction:column;gap:12px;">
                <p class="text-secondary" style="margin:0;font-size:13px;">
                    Enter a repository in <code class="mono">owner/repository</code> format that your connected GitHub account can access.
                </p>
                <input type="text" id="add-repo-fullname" class="input" placeholder="e.g. spring-projects/spring-boot" required>
                <div id="add-repo-error" class="alert-banner alert-error hidden"></div>
                <div style="display:flex;justify-content:flex-end;gap:8px;">
                    <button type="button" class="btn" id="cancel-add-repo">Cancel</button>
                    <button type="submit" class="btn btn-primary" id="submit-add-repo">Add &amp; Sync Repository</button>
                </div>
            </form>
        `);
        document.getElementById('cancel-add-repo').addEventListener('click', closeModal);
        document.getElementById('add-repo-form').addEventListener('submit', async (e) => {
            e.preventDefault();
            const fullName = document.getElementById('add-repo-fullname').value.trim();
            const submitBtn = document.getElementById('submit-add-repo');
            const errBox = document.getElementById('add-repo-error');
            errBox.classList.add('hidden');
            submitBtn.disabled = true;
            submitBtn.textContent = 'Adding & syncing...';
            try {
                const created = await apiRequest('/api/repositories', {
                    method: 'POST',
                    body: { fullName }
                });
                closeModal();
                showToast(`Added and synchronized ${created.fullName}`, 'success');
                await ctx.refreshHeader();
                reload();
            } catch (err) {
                errBox.textContent = err.message;
                errBox.classList.remove('hidden');
                submitBtn.disabled = false;
                submitBtn.textContent = 'Add & Sync Repository';
            }
        });
    });
}
