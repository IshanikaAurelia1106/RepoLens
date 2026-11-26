import { apiRequest, escapeHtml, getApiBase, showToast } from './api.js';

export async function fetchAuthContext() {
    const [config, user] = await Promise.all([
        apiRequest('/api/auth/config'),
        apiRequest('/api/auth/me')
    ]);
    return { config, user };
}


export function renderAuthGate(container, config, authError, onAuthenticated) {
    const authorizeUrl = `${getApiBase()}${config.githubAuthorizeEndpoint || '/api/auth/github'}`;

    const errorHtml = authError
        ? `<div class="alert-banner alert-error"><span>${escapeHtml(authError)}</span></div>`
        : '';

    const oauthSection = config.oauthConfigured
        ? `<a href="${escapeHtml(authorizeUrl)}" class="btn btn-primary" style="width:100%;margin-bottom:10px;">
                Connect GitHub via OAuth 2.0
           </a>`
        : `<div class="alert-banner alert-warning">
                <div>
                    <strong>GitHub OAuth credentials not configured yet.</strong><br>
                    Register an OAuth App in GitHub Developer Settings with callback URL:
                    <code class="mono">${escapeHtml(config.redirectUri)}</code>
                </div>
           </div>`;

    const tokenSection = `
        <div style="border-top:1px solid var(--border-subtle);padding-top:16px;margin-top:16px;">
            <h3>Connect using Personal Access Token</h3>
            <p style="font-size:12.5px;margin-bottom:10px;">
                Paste your GitHub Personal Access Token to connect your account directly.
            </p>
            <input
                type="password"
                id="github-token-input"
                placeholder="github_pat_..."
                autocomplete="off"
                style="width:100%;margin-bottom:10px;"
            >
            <button
                type="button"
                id="github-token-btn"
                class="btn btn-primary"
                style="width:100%;">
                Connect with Token
            </button>
        </div>
    `;

    const demoSection = config.demoModeEnabled
        ? `<div style="border-top:1px solid var(--border-subtle);padding-top:14px;margin-top:14px;">
                <p style="margin-bottom:10px;font-size:12.5px;">
                    <strong>Development Demo Mode</strong> is enabled on this server.
                    Demo data is strictly isolated and never mixes with real GitHub accounts.
                </p>
                <button type="button" id="enter-demo-btn" class="btn" style="width:100%;">
                    Enter Development Demo Workspace
                </button>
           </div>`
        : '';

    container.innerHTML = `
        <div class="auth-card">
            <div class="auth-brand">
                <img src="assets/logo.svg" alt="RepoLens" class="brand-logo">
                <span style="font-size:18px;font-weight:600;">RepoLens</span>
            </div>
            <h1>Connect your GitHub workspace</h1>
            <p>
                Analyze repositories, commit activity, pull request throughput,
                issue resolution, releases, and dependencies in one centralized dashboard.
            </p>
            ${errorHtml}
            ${oauthSection}
            ${tokenSection}
            ${demoSection}
        </div>
    `;

    const tokenBtn = document.getElementById('github-token-btn');
    const tokenInput = document.getElementById('github-token-input');

    tokenBtn.addEventListener('click', async () => {
        const token = tokenInput.value.trim();

        if (!token) {
            showToast('Please enter your GitHub token.', 'error');
            return;
        }

        tokenBtn.disabled = true;
        tokenBtn.textContent = 'Connecting...';

        try {
            await apiRequest('/api/auth/github/token', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ token })
            });

            tokenInput.value = '';
            showToast('GitHub account connected successfully!', 'success');
            await onAuthenticated();

        } catch (err) {
            showToast(err.message, 'error');
            tokenBtn.disabled = false;
            tokenBtn.textContent = 'Connect with Token';
        }
    });

    const demoBtn = document.getElementById('enter-demo-btn');

    if (demoBtn) {
        demoBtn.addEventListener('click', async () => {
            demoBtn.disabled = true;
            demoBtn.textContent = 'Initializing demo workspace...';

            try {
                await apiRequest('/api/auth/demo', { method: 'POST' });
                showToast('Signed into Development Demo Workspace', 'success');
                await onAuthenticated();
            } catch (err) {
                showToast(err.message, 'error');
                demoBtn.disabled = false;
                demoBtn.textContent = 'Enter Development Demo Workspace';
            }
        });
    }
}


export async function logoutUser() {
    await apiRequest('/api/auth/logout', { method: 'POST' });
}
