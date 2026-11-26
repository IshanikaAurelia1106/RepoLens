import { apiRequest, escapeHtml, formatRelativeTime, showToast } from './api.js';

export async function refreshUnreadBadge() {
    try {
        const data = await apiRequest('/api/notifications/unread-count');
        const badge = document.getElementById('notifications-badge');
        if (!badge) return;
        const count = data?.unreadCount || 0;
        if (count > 0) {
            badge.textContent = count > 99 ? '99+' : String(count);
            badge.classList.remove('hidden');
        } else {
            badge.classList.add('hidden');
        }
    } catch (_) {
        // Non-fatal badge poll
    }
}

export async function renderNotificationsPopover(popover) {
    popover.innerHTML = `<div class="loading-state" style="padding:18px;"><span class="spinner"></span></div>`;
    try {
        const paged = await apiRequest('/api/notifications?size=12');
        const items = paged?.content || [];
        const headerHtml = `
            <div style="display:flex;align-items:center;justify-content:space-between;padding:4px 6px 8px;border-bottom:1px solid var(--border-subtle);margin-bottom:6px;">
                <strong style="font-size:13px;">Notifications</strong>
                <button type="button" class="btn btn-sm" id="mark-all-read-btn">Mark all read</button>
            </div>
        `;
        if (!items.length) {
            popover.innerHTML = `${headerHtml}<p class="text-muted" style="padding:14px 8px;margin:0;text-align:center;font-size:12.5px;">No notifications yet.</p>`;
        } else {
            popover.innerHTML = headerHtml + items.map((n) => `
                <div class="activity-item" style="padding:8px 6px;${n.read ? 'opacity:0.72;' : ''}" data-notif-id="${n.id}">
                    <span class="status-dot ${n.severity === 'ERROR' ? 'error' : n.severity === 'SUCCESS' ? 'online' : 'warning'}" style="margin-top:5px;"></span>
                    <div class="activity-body">
                        <div style="display:flex;justify-content:space-between;gap:6px;">
                            <strong style="font-size:12.5px;">${escapeHtml(n.title)}</strong>
                            <span class="text-muted" style="font-size:11px;white-space:nowrap;">${formatRelativeTime(n.createdAt)}</span>
                        </div>
                        <div class="activity-sub" style="margin-top:2px;">${escapeHtml(n.message)}</div>
                        <div style="margin-top:4px;display:flex;gap:8px;align-items:center;">
                            ${n.linkUrl ? `<a href="${escapeHtml(n.linkUrl)}" style="font-size:11.5px;">Open</a>` : ''}
                            ${!n.read ? `<button type="button" class="btn btn-sm mark-read-btn" data-id="${n.id}" style="padding:2px 6px;font-size:11px;">Mark read</button>` : ''}
                        </div>
                    </div>
                </div>
            `).join('');
        }

        const markAllBtn = document.getElementById('mark-all-read-btn');
        if (markAllBtn) {
            markAllBtn.addEventListener('click', async (e) => {
                e.stopPropagation();
                await apiRequest('/api/notifications/read-all', { method: 'POST' });
                await refreshUnreadBadge();
                await renderNotificationsPopover(popover);
            });
        }
        popover.querySelectorAll('.mark-read-btn').forEach((btn) => {
            btn.addEventListener('click', async (e) => {
                e.stopPropagation();
                await apiRequest(`/api/notifications/${btn.dataset.id}/read`, { method: 'POST' });
                await refreshUnreadBadge();
                await renderNotificationsPopover(popover);
            });
        });
    } catch (err) {
        popover.innerHTML = `<div class="alert-banner alert-error">${escapeHtml(err.message)}</div>`;
        showToast(err.message, 'error');
    }
}
