import {
    apiRequest, buildQuery, escapeHtml, formatDateTime,
    renderEmptyState, renderErrorState, renderLoading, renderPagination, showToast
} from './api.js';

const state = {
    search: '',
    repositoryId: '',
    prerelease: '',
    page: 0,
    size: 20
};

export async function renderReleases(container, ctx) {
    container.innerHTML = renderLoading('Loading releases...');
    try {
        const [paged, reposPage] = await Promise.all([
            apiRequest('/api/releases' + buildQuery(state)),
            apiRequest('/api/repositories?size=100&sortBy=name')
        ]);

        const releases = paged.content || [];
        const repos = reposPage.content || [];

        container.innerHTML = `
            <div class="page-header">
                <div>
                    <h2 style="margin:0;font-size:17px;">Releases</h2>
                    <p class="page-header-desc">Published tags, version notes, and latest release markers synchronized from GitHub.</p>
                </div>
                <button type="button" id="releases-sync-btn" class="btn btn-primary">Sync Releases</button>
            </div>

            <div class="card">
                <div class="toolbar">
                    <input type="search" id="release-search" class="input" style="min-width:210px;flex:1;"
                           placeholder="Search release name, tag, or notes..." value="${escapeHtml(state.search)}">
                    <select id="release-repo-filter" class="select">
                        <option value="">All repositories</option>
                        ${repos.map((r) => `<option value="${r.id}" ${String(state.repositoryId) === String(r.id) ? 'selected' : ''}>${escapeHtml(r.fullName)}</option>`).join('')}
                    </select>
                    <select id="release-pre-filter" class="select">
                        <option value="">All release types</option>
                        <option value="false" ${state.prerelease === 'false' ? 'selected' : ''}>Stable releases</option>
                        <option value="true" ${state.prerelease === 'true' ? 'selected' : ''}>Pre-releases</option>
                    </select>
                </div>

                ${releases.length === 0
                    ? renderEmptyState('No releases found', 'Synchronize repositories with GitHub releases to populate this view.')
                    : `<div class="activity-list">
                        ${releases.map((rel) => `
                            <div class="activity-item" style="padding:14px 0;">
                                <img src="${escapeHtml(rel.authorAvatarUrl || 'assets/logo.svg')}" alt="" class="avatar-md">
                                <div class="activity-body">
                                    <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;">
                                        <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap;">
                                            <strong style="font-size:14.5px;">${escapeHtml(rel.name || rel.tagName)}</strong>
                                            <span class="mono badge badge-neutral">${escapeHtml(rel.tagName)}</span>
                                            ${rel.latest ? `<span class="badge badge-success">Latest release</span>` : ''}
                                            ${rel.prerelease ? `<span class="badge badge-warning">Pre-release</span>` : ''}
                                            ${rel.draft ? `<span class="badge badge-neutral">Draft</span>` : ''}
                                        </div>
                                        <a href="${escapeHtml(rel.htmlUrl)}" target="_blank" rel="noopener" class="btn btn-sm">View on GitHub ↗</a>
                                    </div>
                                    <div class="activity-sub" style="margin-top:4px;">
                                        <a href="#/repositories/${rel.repositoryId}">${escapeHtml(rel.repositoryFullName)}</a>
                                        ${rel.authorLogin ? `· Released by @${escapeHtml(rel.authorLogin)}` : ''}
                                        · ${rel.publishedAt ? formatDateTime(rel.publishedAt) : 'Draft'}
                                    </div>
                                    ${rel.body ? `<pre class="markdown-pre" style="margin-top:8px;background:var(--bg-surface-muted);padding:10px 12px;border-radius:6px;">${escapeHtml(rel.body)}</pre>` : ''}
                                </div>
                            </div>
                        `).join('')}
                    </div>`
                }

                ${renderPagination(paged, 'releases')}
            </div>
        `;

        const reload = () => renderReleases(container, ctx);
        let debounce;
        document.getElementById('release-search')?.addEventListener('input', (e) => {
            clearTimeout(debounce);
            debounce = setTimeout(() => { state.search = e.target.value; state.page = 0; reload(); }, 280);
        });
        document.getElementById('release-repo-filter')?.addEventListener('change', (e) => { state.repositoryId = e.target.value; state.page = 0; reload(); });
        document.getElementById('release-pre-filter')?.addEventListener('change', (e) => { state.prerelease = e.target.value; state.page = 0; reload(); });
        container.querySelectorAll('[data-page-prefix="releases"]').forEach((btn) => {
            btn.addEventListener('click', () => { state.page = Number(btn.dataset.page); reload(); });
        });
        document.getElementById('releases-sync-btn')?.addEventListener('click', async (ev) => {
            const btn = ev.currentTarget;
            btn.disabled = true;
            btn.textContent = 'Syncing...';
            try {
                const res = await apiRequest('/api/repositories/sync', { method: 'POST' });
                showToast(res.message || 'Releases synchronized', 'success');
                await ctx.refreshHeader();
                reload();
            } catch (err) {
                showToast(err.message, 'error');
                btn.disabled = false;
                btn.textContent = 'Sync Releases';
            }
        });
    } catch (err) {
        container.innerHTML = renderErrorState('Unable to load releases', err, 'retry-releases');
        document.getElementById('retry-releases')?.addEventListener('click', () => renderReleases(container, ctx));
    }
}
