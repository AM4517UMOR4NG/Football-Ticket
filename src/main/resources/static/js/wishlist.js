/**
 * FootballTix Wishlist Manager (uses shared layout.js FT helpers)
 */
class WishlistManager {
    constructor() {
        this.wishlistItems = [];
        this.ft = window.FT || {};
        this.init();
    }

    escapeHtml(str) {
        if (this.ft.escapeHtml) return this.ft.escapeHtml(str);
        return String(str ?? '').replace(/[&<>"']/g, s => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[s]));
    }

    showToast(message, type = 'success') {
        if (this.ft.showToast) {
            this.ft.showToast(message, type === 'error');
            return;
        }
        const el = document.createElement('div');
        el.className = `fixed top-4 right-4 ${type === 'error' ? 'bg-red-600' : 'bg-emerald-600'} text-white px-5 py-3 rounded-lg shadow-lg z-50`;
        el.textContent = message;
        document.body.appendChild(el);
        setTimeout(() => el.remove(), 3000);
    }

    init() {
        if (window.FootballTixLayout) window.FootballTixLayout.renderNavbar();
        document.getElementById('refresh-wishlist')?.addEventListener('click', () => this.loadWishlist());
        document.getElementById('retry-loading')?.addEventListener('click', () => this.loadWishlist());
        this.loadWishlist();
    }

    async loadWishlist() {
        const token = localStorage.getItem('accessToken');
        if (!token) {
            this.showError('Please log in to view your wishlist');
            return;
        }
        this.toggleState('loading-state');
        try {
            const res = await fetch('/api/wishlist/my-wishlist', {
                headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }
            });
            if (res.status === 401) {
                localStorage.removeItem('accessToken');
                window.location.href = 'login.html';
                return;
            }
            if (!res.ok) throw new Error('Failed to load wishlist');
            const data = await res.json();
            this.wishlistItems = Array.isArray(data) ? data : [];
            this.renderWishlist();
            this.updateWishlistCount();
        } catch (err) {
            console.error('Error loading wishlist:', err);
            this.showError('Failed to load your wishlist. Please try again.');
        }
    }

    renderWishlist() {
        if (!this.wishlistItems.length) {
            this.toggleState('empty-state');
            return;
        }
        const container = document.getElementById('wishlist-container');
        if (!container) return;
        this.toggleState('wishlist-container');
        container.innerHTML = '';
        this.wishlistItems.forEach(item => container.appendChild(this.createWishlistItem(item)));
    }

    createWishlistItem(item) {
        const div = document.createElement('div');
        const safeEventId = Number(item.eventId);
        const safeTitle = this.escapeHtml(item.eventTitle || 'Match');
        const safeVenue = this.escapeHtml(item.eventVenue || 'TBD');
        const safeImg = this.escapeHtml(
            item.eventImageUrl || 'https://images.unsplash.com/photo-1574629810360-7efbbe195018?ixlib=rb-4.0.3&auto=format&fit=crop&w=800&q=80'
        );
        div.className = 'wishlist-item bg-white rounded-lg shadow-md overflow-hidden';
        div.innerHTML = `
            <div class="md:flex">
                <div class="md:w-1/3"><div class="h-48 md:h-full"><img src="${safeImg}" alt="${safeTitle}" class="wishlist-item-image w-full h-full object-cover"></div></div>
                <div class="md:w-2/3 p-6">
                    <div class="flex justify-between items-start mb-4">
                        <div>
                            <h3 class="text-xl font-bold text-gray-900 mb-2">${safeTitle}</h3>
                            <div class="event-date mb-2"><i class="far fa-calendar mr-2"></i>${this.escapeHtml(this.formatDate(item.eventDate))}</div>
                            <div class="venue-info"><i class="fas fa-map-marker-alt mr-2"></i>${safeVenue}</div>
                        </div>
                        <div class="wishlist-actions">
                            <button onclick="wishlistManager.removeFromWishlist(${safeEventId})" class="remove-btn"><i class="fas fa-trash mr-2"></i>Remove</button>
                        </div>
                    </div>
                    <div class="notification-settings">
                        <h4><i class="fas fa-bell mr-2"></i>Notification Settings</h4>
                        <div class="notification-item">
                            <span class="notification-label">Notify on price drop</span>
                            <label class="notification-toggle">
                                <input type="checkbox" ${item.notifyOnPriceDrop ? 'checked' : ''} onchange="wishlistManager.updateNotificationSettings(${safeEventId}, 'notifyOnPriceDrop', this.checked, this)">
                                <span class="notification-slider"></span>
                            </label>
                        </div>
                        <div class="notification-item">
                            <span class="notification-label">Notify before event</span>
                            <label class="notification-toggle">
                                <input type="checkbox" ${item.notifyBeforeEvent ? 'checked' : ''} onchange="wishlistManager.updateNotificationSettings(${safeEventId}, 'notifyBeforeEvent', this.checked, this)">
                                <span class="notification-slider"></span>
                            </label>
                        </div>
                    </div>
                    <div class="flex justify-between items-center mt-4">
                        <div class="text-sm text-gray-500">Added on ${this.escapeHtml(this.formatDate(item.addedDate))}</div>
                        <a href="book-tickets.html?eventId=${safeEventId}" class="book-btn"><i class="fas fa-ticket-alt mr-2"></i>Book Tickets</a>
                    </div>
                </div>
            </div>`;
        return div;
    }

    async removeFromWishlist(eventId) {
        if (!confirm('Are you sure you want to remove this event from your wishlist?')) return;
        try {
            const token = localStorage.getItem('accessToken');
            const res = await fetch(`/api/wishlist/remove/${eventId}`, {
                method: 'DELETE',
                headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }
            });
            if (res.status === 401) {
                localStorage.removeItem('accessToken');
                window.location.href = 'login.html';
                return;
            }
            if (!res.ok) throw new Error('Failed to remove from wishlist');
            this.wishlistItems = this.wishlistItems.filter(i => i.eventId !== eventId);
            this.renderWishlist();
            this.updateWishlistCount();
            this.showToast('Event removed from wishlist');
        } catch (err) {
            console.error('Error removing from wishlist:', err);
            this.showToast('Failed to remove event from wishlist', 'error');
        }
    }

    async updateNotificationSettings(eventId, setting, value, checkboxEl) {
        try {
            const token = localStorage.getItem('accessToken');
            const item = this.wishlistItems.find(i => i.eventId === eventId);
            const payload = {
                eventId,
                notifyOnPriceDrop: setting === 'notifyOnPriceDrop' ? value : (item?.notifyOnPriceDrop ?? false),
                notifyBeforeEvent: setting === 'notifyBeforeEvent' ? value : (item?.notifyBeforeEvent ?? false)
            };
            const res = await fetch(`/api/wishlist/update/${eventId}`, {
                method: 'PUT',
                headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            if (res.status === 401) {
                localStorage.removeItem('accessToken');
                window.location.href = 'login.html';
                return;
            }
            if (!res.ok) throw new Error('Failed to update notification settings');
            if (item) {
                item.notifyOnPriceDrop = payload.notifyOnPriceDrop;
                item.notifyBeforeEvent = payload.notifyBeforeEvent;
            }
            this.showToast('Notification settings updated');
        } catch (err) {
            console.error('Error updating notification settings:', err);
            if (checkboxEl) checkboxEl.checked = !value;
            this.showToast('Failed to update notification settings', 'error');
        }
    }

    updateWishlistCount() {
        const el = document.getElementById('wishlist-count');
        if (el) {
            const n = this.wishlistItems.length;
            el.textContent = `${n} ${n === 1 ? 'item' : 'items'}`;
        }
    }

    formatDate(dateString) {
        if (!dateString) return 'TBD';
        const d = new Date(dateString);
        if (Number.isNaN(d.getTime())) return 'TBD';
        return d.toLocaleDateString('en-US', { year: 'numeric', month: 'long', day: 'numeric', hour: '2-digit', minute: '2-digit' });
    }

    toggleState(visibleId) {
        ['loading-state', 'wishlist-container', 'empty-state', 'error-state'].forEach(id => {
            document.getElementById(id)?.classList.toggle('hidden', id !== visibleId);
        });
    }

    showError(message) {
        this.toggleState('error-state');
        const msg = document.querySelector('#error-state p');
        if (msg) msg.textContent = message;
    }
}

let wishlistManager;
document.addEventListener('DOMContentLoaded', () => {
    wishlistManager = new WishlistManager();
    window.wishlistManager = wishlistManager;
});
