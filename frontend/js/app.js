import { apiRequest, destroyAllCharts, escapeHtml, initApiBase, showToast } from './api.js';
import { fetchAuthContext, logoutUser, renderAuthGate } from './auth.js';
import { refreshUnreadBadge, renderNotificationsPopover } from './notifications.js';
import { renderDashboard } from './dashboard.js';
import { renderRepositories } from './repositories.js';
import { renderRepositoryDetail } from './repository-detail.js';
import { renderContributors } from './contributors.js';
import { renderContributorDetail } from './contributor-detail.js';
import { renderIssues } from './issues.js';
import { renderPullRequests } from './pull-requests.js';
import { renderCommits } from './commits.js';
import { renderReleases } from './releases.js';
import { renderDependencies } from './dependencies.js';
import { renderAnalytics } from './analytics.js';
import { renderSettings } from './settings.js';

const PAGE_TITLES = {
    overview: 'Overview',
    repositories: 'Repositories',
    contributors: 'Contributors',
    issues: 'Issues',
    'pull-requests': 'Pull Requests',
    commits: 'Commits',
    releases: 'Releases',
    dependencies: 'Dependencies',
    analytics: 'Analytics',
    settings: 'Settings'
};

const appContext = {
    authConfig: null,
    user: null,
    pendingSearchQuery: '',
    refreshHeader: updateHeaderAndSidebar
};

async function bootstrap() {
    await initApiBase();

    const params = new URLSearchParams(window.location.search);
    const authError = params.get('auth_error');
    const authStatus = params.get('auth');
    if (authError || authStatus) {
        window.history.replaceState({}, document.title, window.location.pathname + window.location.hash);
    }

    await loadAndMountApp(authError, authStatus === 'connected');
}

async function loadAndMountApp(authError = null, justConnected = false) {
    const authGate = document.getElementById('auth-gate');
    const appShell = document.getElementById('app-shell');

    try {
        const { config, user } = await fetchAuthContext();
        appContext.authConfig = config;
        appContext.user = user;

        if (!user || !user.authenticated) {
            appShell.classList.add('hidden');
            authGate.classList.remove('hidden');
            renderAuthGate(authGate, config, authError, () => loadAndMountApp());
            return;
        }

        authGate.classList.add('hidden');
        appShell.classList.remove('hidden');

        // Apply saved theme preference
        try {
            const settings = await apiRequest('/api/settings');
            document.documentElement.dataset.theme = settings.themePreference || 'light';
        } catch (_) {
            document.documentElement.dataset.theme = 'light';
        }

        await updateHeaderAndSidebar();
        bindShellControls();

        if (justConnected) {
            showToast('GitHub account connected. Click Sync Now to import your repositories.', 'success');
        }

        if (!window.location.hash) {
            window.location.hash = '#/overview';
        } else {
            await route();
        }
    } catch (err) {
        appShell.classList.add('hidden');
        authGate.classList.remove('hidden');
        authGate.innerHTML = `
            <div class="auth-card">
                <h1>Unable to reach RepoLens Backend</h1>
                <p>${escapeHtml(err.message)}</p>
                <button type="button" class="btn btn-primary" onclick="window.location.reload()">Retry</button>
            </div>
        `;
    }
}

async function updateHeaderAndSidebar() {
    const { user } = await fetchAuthContext();
    appContext.user = user;
    if (!user || !user.authenticated) return;

    const avatar = user.avatarUrl || 'assets/logo.svg';
    document.getElementById('topbar-avatar').src = avatar;
    document.getElementById('topbar-username').textContent = user.displayName || user.username;
    document.getElementById('user-menu-header').innerHTML = `
        <strong style="display:block;font-size:13px;">${escapeHtml(user.displayName || user.username)}</strong>
        <span class="text-muted" style="font-size:11.5px;">@${escapeHtml(user.username)}</span>
    `;

    const demoPill = document.getElementById('demo-banner-pill');
    if (user.demo) {
        demoPill.classList.remove('hidden');
    } else {
        demoPill.classList.add('hidden');
    }

    const statusPill = document.getElementById('sidebar-gh-status');
    const dotClass = user.githubConnected ? 'online' : user.demo ? 'warning' : 'error';
    const statusText = user.githubConnected
        ? `GitHub: @${user.githubLogin}`
        : user.demo ? 'Demo Workspace' : 'GitHub Disconnected';
    statusPill.innerHTML = `
        <span class="status-dot ${dotClass}"></span>
        <span class="gh-status-text">${escapeHtml(statusText)}</span>
    `;

    document.getElementById('sidebar-user-card').innerHTML = `
        <img src="${escapeHtml(avatar)}" alt="" class="avatar-sm">
        <div class="sidebar-user-meta">
            <div class="sidebar-user-name">${escapeHtml(user.displayName || user.username)}</div>
            <div class="sidebar-user-sub">${escapeHtml(user.lastSyncStatus || 'Ready')}</div>
        </div>
    `;

    const syncBtn = document.getElementById('topbar-sync-btn');
    if (syncBtn) {
        syncBtn.disabled = !user.githubConnected;
        syncBtn.title = user.githubConnected
            ? 'Synchronize GitHub data'
            : (user.demo ? 'Sync disabled in Demo Mode' : 'Connect GitHub in Settings to sync');
    }

    await refreshUnreadBadge();
}

let shellBound = false;
function bindShellControls() {
    if (shellBound) return;
    shellBound = true;

    const appShell = document.getElementById('app-shell');

    document.getElementById('sidebar-collapse-btn')?.addEventListener('click', () => {
        appShell.classList.toggle('sidebar-collapsed');
    });

    document.getElementById('mobile-menu-btn')?.addEventListener('click', () => {
        appShell.classList.toggle('mobile-open');
    });

    document.getElementById('sidebar-backdrop')?.addEventListener('click', () => {
        appShell.classList.remove('mobile-open');
    });

    document.querySelectorAll('.sidebar-nav .nav-item').forEach((link) => {
        link.addEventListener('click', () => {
            appShell.classList.remove('mobile-open');
        });
    });

    document.getElementById('global-search-form')?.addEventListener('submit', (e) => {
        e.preventDefault();
        const q = document.getElementById('global-search-input').value.trim();
        if (!q) return;
        appContext.pendingSearchQuery = q;
        const hash = window.location.hash || '#/repositories';
        if (hash.startsWith('#/issues')) {
            route();
        } else if (hash.startsWith('#/pull-requests')) {
            route();
        } else if (hash.startsWith('#/commits')) {
            route();
        } else {
            window.location.hash = '#/repositories';
            route();
        }
    });

    document.getElementById('topbar-sync-btn')?.addEventListener('click', async (e) => {
        const btn = e.currentTarget;
        btn.disabled = true;
        const label = btn.querySelector('span');
        label.textContent = 'Syncing...';
        try {
            const res = await apiRequest('/api/repositories/sync', { method: 'POST' });
            showToast(res.message || 'Synchronization completed', 'success');
            await updateHeaderAndSidebar();
            await route();
        } catch (err) {
            showToast(err.message, 'error');
        } finally {
            btn.disabled = !appContext.user?.githubConnected;
            label.textContent = 'Sync Now';
        }
    });

    const notifBtn = document.getElementById('notifications-btn');
    const notifPopover = document.getElementById('notifications-popover');
    const userBtn = document.getElementById('user-menu-btn');
    const userPopover = document.getElementById('user-menu-popover');

    notifBtn?.addEventListener('click', async (e) => {
        e.stopPropagation();
        userPopover.classList.add('hidden');
        const opening = notifPopover.classList.contains('hidden');
        notifPopover.classList.toggle('hidden');
        if (opening) {
            await renderNotificationsPopover(notifPopover);
        }
    });

    userBtn?.addEventListener('click', (e) => {
        e.stopPropagation();
        notifPopover.classList.add('hidden');
        userPopover.classList.toggle('hidden');
    });

    document.addEventListener('click', (e) => {
        if (!e.target.closest('.popover-anchor')) {
            notifPopover.classList.add('hidden');
            userPopover.classList.add('hidden');
        }
    });

    document.getElementById('user-menu-settings')?.addEventListener('click', () => {
        userPopover.classList.add('hidden');
    });

    document.getElementById('user-menu-logout')?.addEventListener('click', async () => {
        await logoutUser();
        window.location.reload();
    });

    window.addEventListener('hashchange', route);
}

async function route() {
    if (!appContext.user?.authenticated) return;

    destroyAllCharts();
    const rawHash = window.location.hash || '#/overview';
    const clean = rawHash.replace(/^#\/?/, '');
    const parts = clean.split('/').filter(Boolean);
    const section = parts[0] || 'overview';
    const paramId = parts[1] || null;

    document.querySelectorAll('.sidebar-nav .nav-item').forEach((item) => {
        item.classList.toggle('active', item.dataset.route === section);
    });

    const titleEl = document.getElementById('page-title');
    titleEl.textContent = PAGE_TITLES[section] || 'RepoLens';

    const container = document.getElementById('main-content');
    const searchQuery = appContext.pendingSearchQuery;
    appContext.pendingSearchQuery = '';

    if (section === 'repositories' && paramId) {
        titleEl.textContent = 'Repository Details';
        await renderRepositoryDetail(container, appContext, paramId);
    } else if (section === 'contributors' && paramId) {
        titleEl.textContent = 'Contributor Profile';
        await renderContributorDetail(container, appContext, paramId);
    } else if (section === 'repositories') {
        await renderRepositories(container, appContext, searchQuery);
    } else if (section === 'contributors') {
        await renderContributors(container, appContext);
    } else if (section === 'issues') {
        await renderIssues(container, appContext, searchQuery);
    } else if (section === 'pull-requests') {
        await renderPullRequests(container, appContext, searchQuery);
    } else if (section === 'commits') {
        await renderCommits(container, appContext, searchQuery);
    } else if (section === 'releases') {
        await renderReleases(container, appContext);
    } else if (section === 'dependencies') {
        await renderDependencies(container, appContext);
    } else if (section === 'analytics') {
        await renderAnalytics(container, appContext);
    } else if (section === 'settings') {
        await renderSettings(container, appContext);
    } else {
        await renderDashboard(container, appContext);
    }
}

document.addEventListener('DOMContentLoaded', bootstrap);
