import {
    apiRequest, escapeHtml, formatDateTime, getApiBase, renderErrorState, renderLoading, showToast
} from './api.js';
import { logoutUser } from './auth.js';

export async function renderSettings(container, ctx) {
    container.innerHTML = renderLoading('Loading settings...');
    try {
        const s = await apiRequest('/api/settings');
        const db = s.databaseInfo || {};
        const authorizeUrl = `${getApiBase()}/api/auth/github`;

        container.innerHTML = `
            <div class="page-header">
                <div>
                    <h2 style="margin:0;font-size:17px;">Settings</h2>
                    <p class="page-header-desc">Manage GitHub integration, synchronization schedule, notifications, and workspace preferences.</p>
                </div>
                <button type="button" id="settings-logout-btn" class="btn btn-danger">Sign out</button>
            </div>

            <div class="grid-2">
                <div class="card">
                    <div class="card-header">
                        <div>
                            <h3 class="card-title">GitHub Account Connection</h3>
                            <p class="card-subtitle">OAuth 2.0 connection and API rate-limit status</p>
                        </div>
                        <span class="badge ${s.githubConnected ? 'badge-success' : 'badge-neutral'}">
                            ${s.githubConnected ? 'Connected' : s.demo ? 'Demo Mode' : 'Not Connected'}
                        </span>
                    </div>
                    <div style="display:flex;flex-direction:column;gap:10px;font-size:13px;">
                        <div style="display:flex;justify-content:space-between;border-bottom:1px solid var(--border-subtle);padding-bottom:8px;">
                            <span class="text-muted">GitHub Login</span>
                            <span>${s.githubLogin ? `<a href="${escapeHtml(s.githubProfileUrl || '#')}" target="_blank" rel="noopener">@${escapeHtml(s.githubLogin)} ↗</a>` : '—'}</span>
                        </div>
                        <div style="display:flex;justify-content:space-between;border-bottom:1px solid var(--border-subtle);padding-bottom:8px;">
                            <span class="text-muted">OAuth Scope</span>
                            <span class="mono">${escapeHtml(s.tokenScope || '—')}</span>
                        </div>
                        <div style="display:flex;justify-content:space-between;border-bottom:1px solid var(--border-subtle);padding-bottom:8px;">
                            <span class="text-muted">Last Sync</span>
                            <span>${s.lastSyncAt ? escapeHtml(formatDateTime(s.lastSyncAt)) : 'Never'} (${escapeHtml(s.lastSyncStatus)})</span>
                        </div>
                        <div style="display:flex;justify-content:space-between;border-bottom:1px solid var(--border-subtle);padding-bottom:8px;">
                            <span class="text-muted">GitHub API Rate Limit</span>
                            <span class="mono">${s.rateLimitRemaining !== null && s.rateLimitRemaining !== undefined ? `${s.rateLimitRemaining} remaining` : 'Unavailable'}</span>
                        </div>
                        <div style="display:flex;gap:8px;flex-wrap:wrap;margin-top:4px;">
                            ${ctx.authConfig.oauthConfigured
                                ? `<a href="${escapeHtml(authorizeUrl)}" class="btn btn-primary btn-sm">${s.githubConnected ? 'Reconnect GitHub' : 'Connect GitHub'}</a>`
                                : `<span class="text-muted" style="font-size:12px;">Set GITHUB_CLIENT_ID &amp; GITHUB_CLIENT_SECRET to enable OAuth.</span>`
                            }
                            ${s.githubConnected ? `<button type="button" id="settings-sync-now" class="btn btn-sm">Sync Now</button>` : ''}
                            ${s.githubConnected ? `<button type="button" id="disconnect-gh-btn" class="btn btn-danger btn-sm">Disconnect GitHub</button>` : ''}
                        </div>
                    </div>
                </div>

                <div class="card">
                    <div class="card-header">
                        <div>
                            <h3 class="card-title">Account &amp; Database Information</h3>
                            <p class="card-subtitle">Active user profile and persistence engine (secrets hidden)</p>
                        </div>
                        <span class="badge ${db.connected ? 'badge-success' : 'badge-danger'}">${db.connected ? 'DB Connected' : 'DB Error'}</span>
                    </div>
                    <div style="display:flex;flex-direction:column;gap:10px;font-size:13px;">
                        <div style="display:flex;align-items:center;gap:10px;border-bottom:1px solid var(--border-subtle);padding-bottom:10px;">
                            <img src="${escapeHtml(s.avatarUrl || 'assets/logo.svg')}" alt="" class="avatar-md">
                            <div>
                                <strong>${escapeHtml(s.displayName || s.username)}</strong>
                                <div class="text-muted" style="font-size:12px;">@${escapeHtml(s.username)} ${s.email ? `· ${escapeHtml(s.email)}` : ''}</div>
                            </div>
                        </div>
                        <div style="display:flex;justify-content:space-between;border-bottom:1px solid var(--border-subtle);padding-bottom:8px;">
                            <span class="text-muted">Database Engine</span>
                            <span class="mono">${escapeHtml(db.engine || 'MySQL 8')}</span>
                        </div>
                        <div style="display:flex;justify-content:space-between;border-bottom:1px solid var(--border-subtle);padding-bottom:8px;">
                            <span class="text-muted">Database Schema</span>
                            <span class="mono">${escapeHtml(db.databaseName || 'repolens')}</span>
                        </div>
                        <div style="display:flex;justify-content:space-between;">
                            <span class="text-muted">Database Host</span>
                            <span class="mono">${escapeHtml(db.host || 'localhost')}</span>
                        </div>
                    </div>
                </div>
            </div>

            <form id="settings-form" class="card" style="margin-bottom:16px;">
                <div class="card-header">
                    <div>
                        <h3 class="card-title">Synchronization, Notifications &amp; Theme</h3>
                        <p class="card-subtitle">Saved directly to your RepoLens account in MySQL</p>
                    </div>
                    <button type="submit" class="btn btn-primary btn-sm" id="save-settings-btn">Save Preferences</button>
                </div>

                <div class="grid-3" style="margin-bottom:0;">
                    <div style="display:flex;flex-direction:column;gap:10px;">
                        <strong style="font-size:13px;">Synchronization</strong>
                        <label style="display:flex;align-items:center;gap:8px;font-size:13px;">
                            <input type="checkbox" id="pref-autosync" ${s.autoSyncEnabled ? 'checked' : ''}>
                            Enable automatic background sync
                        </label>
                        <label style="display:flex;flex-direction:column;gap:4px;font-size:12.5px;color:var(--text-secondary);">
                            Sync interval (minutes)
                            <input type="number" id="pref-interval" class="input" min="5" max="1440" value="${s.syncIntervalMinutes}">
                        </label>
                    </div>

                    <div style="display:flex;flex-direction:column;gap:8px;">
                        <strong style="font-size:13px;">Notifications</strong>
                        <label style="display:flex;align-items:center;gap:8px;font-size:13px;">
                            <input type="checkbox" id="pref-n-complete" ${s.notifySyncComplete ? 'checked' : ''}> Synchronization completed
                        </label>
                        <label style="display:flex;align-items:center;gap:8px;font-size:13px;">
                            <input type="checkbox" id="pref-n-failed" ${s.notifySyncFailed ? 'checked' : ''}> Synchronization failed
                        </label>
                        <label style="display:flex;align-items:center;gap:8px;font-size:13px;">
                            <input type="checkbox" id="pref-n-activity" ${s.notifyNewActivity ? 'checked' : ''}> New repository activity
                        </label>
                        <label style="display:flex;align-items:center;gap:8px;font-size:13px;">
                            <input type="checkbox" id="pref-n-releases" ${s.notifyNewReleases ? 'checked' : ''}> New releases
                        </label>
                        <label style="display:flex;align-items:center;gap:8px;font-size:13px;">
                            <input type="checkbox" id="pref-n-issuesprs" ${s.notifyIssuesPrs ? 'checked' : ''}> Issue &amp; PR activity
                        </label>
                    </div>

                    <div style="display:flex;flex-direction:column;gap:10px;">
                        <strong style="font-size:13px;">Appearance</strong>
                        <label style="display:flex;flex-direction:column;gap:4px;font-size:12.5px;color:var(--text-secondary);">
                            Theme preference
                            <select id="pref-theme" class="select">
                                <option value="light" ${s.themePreference === 'light' ? 'selected' : ''}>Light Neutral (Default)</option>
                                <option value="warm" ${s.themePreference === 'warm' ? 'selected' : ''}>Warm Linen</option>
                                <option value="dark" ${s.themePreference === 'dark' ? 'selected' : ''}>Charcoal Dark</option>
                            </select>
                        </label>
                    </div>
                </div>
            </form>

            <div class="card">
                <div class="card-header"><h3 class="card-title">Recent Synchronization Logs</h3></div>
                ${(s.recentSyncLogs || []).length ? `
                    <div class="table-wrap"><table class="table">
                        <thead><tr><th>Type</th><th>Scope</th><th>Status</th><th>Repos</th><th>Commits</th><th>Issues</th><th>PRs</th><th>Releases</th><th>Started</th></tr></thead>
                        <tbody>${s.recentSyncLogs.map((l) => `
                            <tr>
                                <td class="mono">${escapeHtml(l.syncType)}</td>
                                <td>${l.repositoryFullName ? escapeHtml(l.repositoryFullName) : 'All accessible'}</td>
                                <td><span class="badge ${l.status === 'COMPLETED' ? 'badge-success' : l.status === 'FAILED' ? 'badge-danger' : 'badge-warning'}">${escapeHtml(l.status)}</span></td>
                                <td class="mono">${l.reposSynced}</td>
                                <td class="mono">${l.commitsSynced}</td>
                                <td class="mono">${l.issuesSynced}</td>
                                <td class="mono">${l.prsSynced}</td>
                                <td class="mono">${l.releasesSynced}</td>
                                <td>${formatDateTime(l.startedAt)}</td>
                            </tr>
                        `).join('')}</tbody>
                    </table></div>
                ` : '<p class="text-muted">No synchronization runs recorded yet.</p>'}
            </div>
        `;

        document.getElementById('settings-form')?.addEventListener('submit', async (e) => {
            e.preventDefault();
            const btn = document.getElementById('save-settings-btn');
            btn.disabled = true;
            btn.textContent = 'Saving...';
            try {
                const updated = await apiRequest('/api/settings', {
                    method: 'PUT',
                    body: {
                        autoSyncEnabled: document.getElementById('pref-autosync').checked,
                        syncIntervalMinutes: Number(document.getElementById('pref-interval').value),
                        notifySyncComplete: document.getElementById('pref-n-complete').checked,
                        notifySyncFailed: document.getElementById('pref-n-failed').checked,
                        notifyNewActivity: document.getElementById('pref-n-activity').checked,
                        notifyNewReleases: document.getElementById('pref-n-releases').checked,
                        notifyIssuesPrs: document.getElementById('pref-n-issuesprs').checked,
                        themePreference: document.getElementById('pref-theme').value
                    }
                });
                document.documentElement.dataset.theme = updated.themePreference || 'light';
                showToast('Settings saved', 'success');
            } catch (err) {
                showToast(err.message, 'error');
            } finally {
                btn.disabled = false;
                btn.textContent = 'Save Preferences';
            }
        });

        document.getElementById('settings-sync-now')?.addEventListener('click', async (ev) => {
            const btn = ev.currentTarget;
            btn.disabled = true;
            btn.textContent = 'Syncing...';
            try {
                const res = await apiRequest('/api/repositories/sync', { method: 'POST' });
                showToast(res.message || 'Synchronization complete', 'success');
                await ctx.refreshHeader();
                renderSettings(container, ctx);
            } catch (err) {
                showToast(err.message, 'error');
                btn.disabled = false;
                btn.textContent = 'Sync Now';
            }
        });

        document.getElementById('disconnect-gh-btn')?.addEventListener('click', async () => {
            try {
                await apiRequest('/api/auth/disconnect-github', { method: 'POST' });
                showToast('GitHub account disconnected', 'info');
                await ctx.refreshHeader();
                renderSettings(container, ctx);
            } catch (err) {
                showToast(err.message, 'error');
            }
        });

        document.getElementById('settings-logout-btn')?.addEventListener('click', async () => {
            await logoutUser();
            window.location.reload();
        });
    } catch (err) {
        container.innerHTML = renderErrorState('Unable to load settings', err, 'retry-settings');
        document.getElementById('retry-settings')?.addEventListener('click', () => renderSettings(container, ctx));
    }
}
