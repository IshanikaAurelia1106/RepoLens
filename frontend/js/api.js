let resolvedApiBase = '';

export async function initApiBase() {
    if (window.REPOLENS_API_BASE !== undefined) {
        resolvedApiBase = window.REPOLENS_API_BASE;
        return resolvedApiBase;
    }
    try {
        const res = await fetch('/api/auth/config', { credentials: 'include' });
        const ct = res.headers.get('content-type') || '';
        if (res.ok && ct.includes('application/json')) {
            resolvedApiBase = '';
            return resolvedApiBase;
        }
    } catch (_) {
        // Fallback below
    }
    resolvedApiBase = 'http://localhost:8080';
    return resolvedApiBase;
}

export function getApiBase() {
    return resolvedApiBase;
}

function getCookie(name) {
    const match = document.cookie.match(new RegExp('(?:^|; )' + name + '=([^;]*)'));
    return match ? decodeURIComponent(match[1]) : null;
}

export class ApiError extends Error {
    constructor(status, code, message, details = null) {
        super(message);
        this.status = status;
        this.code = code;
        this.details = details;
    }
}

export async function apiRequest(path, options = {}) {
    const method = (options.method || 'GET').toUpperCase();
    const headers = {
        Accept: 'application/json',
        ...(options.headers || {})
    };
    if (options.body && !(options.body instanceof FormData)) {
        headers['Content-Type'] = 'application/json';
    }
    if (['POST', 'PUT', 'PATCH', 'DELETE'].includes(method)) {
        const xsrf = getCookie('XSRF-TOKEN');
        if (xsrf) {
            headers['X-XSRF-TOKEN'] = xsrf;
        }
    }

    let response;
    try {
        response = await fetch(resolvedApiBase + path, {
            method,
            credentials: 'include',
            headers,
            body: options.body && typeof options.body !== 'string'
                ? JSON.stringify(options.body)
                : options.body
        });
    } catch (networkErr) {
        throw new ApiError(0, 'NETWORK_ERROR',
            'Unable to reach the RepoLens backend server. Verify the backend is running and reachable.');
    }

    const contentType = response.headers.get('content-type') || '';
    const isJson = contentType.includes('application/json');
    const payload = isJson ? await response.json().catch(() => null) : null;

    if (!response.ok) {
        const msg = payload?.message || `Request failed with status ${response.status}`;
        const code = payload?.code || `HTTP_${response.status}`;
        throw new ApiError(response.status, code, msg, payload?.details || null);
    }
    return payload;
}

export function buildQuery(params) {
    const search = new URLSearchParams();
    Object.entries(params || {}).forEach(([k, v]) => {
        if (v !== null && v !== undefined && v !== '') {
            search.set(k, String(v));
        }
    });
    const str = search.toString();
    return str ? `?${str}` : '';
}

export function escapeHtml(str) {
    if (str === null || str === undefined) return '';
    return String(str)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

export function formatNumber(n) {
    if (n === null || n === undefined) return '0';
    return Number(n).toLocaleString();
}

export function formatDate(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return '—';
    return d.toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' });
}

export function formatDateTime(iso) {
    if (!iso) return '—';
    const d = new Date(iso);
    if (Number.isNaN(d.getTime())) return '—';
    return d.toLocaleString(undefined, {
        year: 'numeric', month: 'short', day: 'numeric',
        hour: '2-digit', minute: '2-digit'
    });
}

export function formatRelativeTime(iso) {
    if (!iso) return 'Never';
    const d = new Date(iso);
    const diffSec = Math.floor((Date.now() - d.getTime()) / 1000);
    if (diffSec < 60) return 'just now';
    const mins = Math.floor(diffSec / 60);
    if (mins < 60) return `${mins}m ago`;
    const hours = Math.floor(mins / 60);
    if (hours < 24) return `${hours}h ago`;
    const days = Math.floor(hours / 24);
    if (days < 30) return `${days}d ago`;
    const months = Math.floor(days / 30);
    if (months < 12) return `${months}mo ago`;
    return `${Math.floor(months / 12)}y ago`;
}

export function renderLoading(message = 'Loading data from RepoLens...') {
    return `<div class="loading-state"><span class="spinner"></span><span>${escapeHtml(message)}</span></div>`;
}

export function renderErrorState(title, err, onRetryId = null) {
    const msg = err instanceof Error ? err.message : String(err || 'Unexpected error');
    return `
        <div class="state-box">
            <h3>${escapeHtml(title)}</h3>
            <p>${escapeHtml(msg)}</p>
            ${onRetryId ? `<button class="btn" id="${escapeHtml(onRetryId)}">Retry</button>` : ''}
        </div>
    `;
}

export function renderEmptyState(title, description, actionHtml = '') {
    return `
        <div class="state-box">
            <h3>${escapeHtml(title)}</h3>
            <p>${escapeHtml(description)}</p>
            ${actionHtml}
        </div>
    `;
}

export function renderPagination(paged, prefix) {
    if (!paged || paged.totalPages <= 1) {
        return paged && paged.totalElements > 0
            ? `<div class="pagination"><span>Showing ${paged.content.length} of ${formatNumber(paged.totalElements)} items</span></div>`
            : '';
    }
    const current = paged.page;
    const total = paged.totalPages;
    return `
        <div class="pagination">
            <span>Page ${current + 1} of ${total} (${formatNumber(paged.totalElements)} total)</span>
            <div class="pagination-controls">
                <button class="btn btn-sm" data-page-prefix="${prefix}" data-page="${current - 1}" ${current <= 0 ? 'disabled' : ''}>Previous</button>
                <button class="btn btn-sm" data-page-prefix="${prefix}" data-page="${current + 1}" ${current + 1 >= total ? 'disabled' : ''}>Next</button>
            </div>
        </div>
    `;
}

export function showToast(message, type = 'info') {
    const container = document.getElementById('toast-container');
    if (!container) return;
    const toast = document.createElement('div');
    toast.className = `toast toast-${type}`;
    toast.textContent = message;
    container.appendChild(toast);
    setTimeout(() => toast.remove(), 4500);
}

export function openModal(title, bodyHtml) {
    const root = document.getElementById('modal-root');
    root.innerHTML = `
        <div class="modal-dialog" role="dialog" aria-modal="true">
            <div class="modal-header">
                <h2 class="modal-title">${escapeHtml(title)}</h2>
                <button type="button" class="icon-btn" id="modal-close-btn" aria-label="Close">✕</button>
            </div>
            <div class="modal-body">${bodyHtml}</div>
        </div>
    `;
    root.classList.remove('hidden');
    document.getElementById('modal-close-btn').addEventListener('click', closeModal);
    root.onclick = (e) => {
        if (e.target === root) closeModal();
    };
}

export function closeModal() {
    const root = document.getElementById('modal-root');
    root.classList.add('hidden');
    root.innerHTML = '';
}

const activeCharts = new Map();

export function createChart(canvasId, config) {
    const canvas = document.getElementById(canvasId);
    if (!canvas || typeof Chart === 'undefined') return null;
    if (activeCharts.has(canvasId)) {
        activeCharts.get(canvasId).destroy();
    }
    const chart = new Chart(canvas.getContext('2d'), config);
    activeCharts.set(canvasId, chart);
    return chart;
}

export function destroyAllCharts() {
    activeCharts.forEach((chart) => chart.destroy());
    activeCharts.clear();
}

export function getChartPalette() {
    const style = getComputedStyle(document.documentElement);
    return {
        accent: style.getPropertyValue('--accent').trim() || '#4B644A',
        sage: style.getPropertyValue('--accent-secondary').trim() || '#6E856C',
        success: style.getPropertyValue('--success').trim() || '#3B6E4C',
        warning: style.getPropertyValue('--warning').trim() || '#9A6B24',
        danger: style.getPropertyValue('--danger').trim() || '#A6443A',
        info: style.getPropertyValue('--info').trim() || '#46637A',
        border: style.getPropertyValue('--border-subtle').trim() || '#E3E1D8',
        textMuted: style.getPropertyValue('--text-muted').trim() || '#767E77'
    };
}
