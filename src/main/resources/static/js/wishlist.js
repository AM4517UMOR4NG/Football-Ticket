// Wishlist JavaScript functionality
class WishlistManager {
    constructor() {
        this.wishlistItems = [];
        this.init();
    }

    init() {
        this.updateNavigation();
        this.loadWishlist();
        this.setupEventListeners();
    }

    escapeHtml(str) {
        if (str == null) return '';
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    /* --------------------- Navigation & Auth --------------------- */
    updateNavigation() {
        if (window.FootballTixLayout) {
            window.FootballTixLayout.renderNavbar();
        }
    }

    setupEventListeners() {
        // Refresh button
        document.getElementById('refresh-wishlist')?.addEventListener('click', () => {
            this.loadWishlist();
        });

        // Retry button
        document.getElementById('retry-loading')?.addEventListener('click', () => {
            this.loadWishlist();
        });

        // Mobile menu toggle (when layout.js is not present)
        if (!window.FootballTixLayout) {
            const mobileMenuToggle = document.getElementById('mobile-menu-toggle');
            const mobileMenu = document.getElementById('mobile-menu');

            if (mobileMenuToggle && mobileMenu) {
                mobileMenuToggle.addEventListener('click', () => {
                    const isExpanded = mobileMenuToggle.getAttribute('aria-expanded') === 'true';
                    mobileMenuToggle.setAttribute('aria-expanded', !isExpanded);
                    mobileMenu.classList.toggle('hidden');
                });
            }
        }
    }

    async checkAuthentication() {
        const token = localStorage.getItem('accessToken');
        if (!token) {
            this.showError('Please log in to view your wishlist');
            return false;
        }
        return true;
    }

    async loadWishlist() {
        const isAuthenticated = await this.checkAuthentication();
        if (!isAuthenticated) return;

        this.showLoading();

        try {
            const token = localStorage.getItem('accessToken');
            const response = await fetch('/api/wishlist/my-wishlist', {
                method: 'GET',
                headers: {
                    'Authorization': `Bearer ${token}`,
                    'Content-Type': 'application/json'
                }
            });

            if (response.status === 401) {
                this.showError('Please log in to view your wishlist');
                localStorage.removeItem('accessToken');
                window.location.href = 'login.html';
                return;
            }

            if (!response.ok) {
                throw new Error('Failed to load wishlist');
            }

            const wishlistData = await response.json();
            this.wishlistItems = Array.isArray(wishlistData) ? wishlistData : [];
            this.renderWishlist();
            this.updateWishlistCount();

        } catch (error) {
            console.error('Error loading wishlist:', error);
            this.showError('Failed to load your wishlist. Please try again.');
        }
    }

    renderWishlist() {
        const container = document.getElementById('wishlist-container');
        const emptyState = document.getElementById('empty-state');
        const loadingState = document.getElementById('loading-state');
        const errorState = document.getElementById('error-state');

        // Hide all states
        [container, emptyState, loadingState, errorState].forEach(el => el?.classList.add('hidden'));

        if (this.wishlistItems.length === 0) {
            emptyState?.classList.remove('hidden');
            return;
        }

        if (!container) return;
        container.innerHTML = '';
        container.classList.remove('hidden');

        this.wishlistItems.forEach(item => {
            const wishlistItem = this.createWishlistItem(item);
            container.appendChild(wishlistItem);
        });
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
                <div class="md:w-1/3">
                    <div class="h-48 md:h-full">
                        <img src="${safeImg}" 
                             alt="${safeTitle}" 
                             class="wishlist-item-image w-full h-full object-cover">
                    </div>
                </div>
                <div class="md:w-2/3 p-6">
                    <div class="flex justify-between items-start mb-4">
                        <div>
                            <h3 class="text-xl font-bold text-gray-900 mb-2">${safeTitle}</h3>
                            <div class="event-date mb-2">
                                <i class="far fa-calendar mr-2"></i>
                                ${this.escapeHtml(this.formatDate(item.eventDate))}
                            </div>
                            <div class="venue-info">
                                <i class="fas fa-map-marker-alt mr-2"></i>
                                ${safeVenue}
                            </div>
                        </div>
                        <div class="wishlist-actions">
                            <button onclick="wishlistManager.removeFromWishlist(${safeEventId})" 
                                    class="remove-btn">
                                <i class="fas fa-trash mr-2"></i>Remove
                            </button>
                        </div>
                    </div>
                    
                    <div class="notification-settings">
                        <h4><i class="fas fa-bell mr-2"></i>Notification Settings</h4>
                        <div class="notification-item">
                            <span class="notification-label">Notify on price drop</span>
                            <label class="notification-toggle">
                                <input type="checkbox" ${item.notifyOnPriceDrop ? 'checked' : ''} 
                                       onchange="wishlistManager.updateNotificationSettings(${safeEventId}, 'notifyOnPriceDrop', this.checked, this)">
                                <span class="notification-slider"></span>
                            </label>
                        </div>
                        <div class="notification-item">
                            <span class="notification-label">Notify before event</span>
                            <label class="notification-toggle">
                                <input type="checkbox" ${item.notifyBeforeEvent ? 'checked' : ''} 
                                       onchange="wishlistManager.updateNotificationSettings(${safeEventId}, 'notifyBeforeEvent', this.checked, this)">
                                <span class="notification-slider"></span>
                            </label>
                        </div>
                    </div>
                    
                    <div class="flex justify-between items-center mt-4">
                        <div class="text-sm text-gray-500">
                            Added on ${this.escapeHtml(this.formatDate(item.addedDate))}
                        </div>
                        <a href="book-tickets.html?eventId=${safeEventId}" class="book-btn">
                            <i class="fas fa-ticket-alt mr-2"></i>Book Tickets
                        </a>
                    </div>
                </div>
            </div>
        `;
        return div;
    }

    async removeFromWishlist(eventId) {
        if (!confirm('Are you sure you want to remove this event from your wishlist?')) {
            return;
        }

        try {
            const token = localStorage.getItem('accessToken');
            const response = await fetch(`/api/wishlist/remove/${eventId}`, {
                method: 'DELETE',
                headers: {
                    'Authorization': `Bearer ${token}`,
                    'Content-Type': 'application/json'
                }
            });

            if (response.status === 401) {
                this.showToast('Please log in to manage your wishlist', 'error');
                localStorage.removeItem('accessToken');
                window.location.href = 'login.html';
                return;
            }

            if (!response.ok) {
                throw new Error('Failed to remove from wishlist');
            }

            // Remove from local array and re-render
            this.wishlistItems = this.wishlistItems.filter(item => item.eventId !== eventId);
            this.renderWishlist();
            this.updateWishlistCount();

            this.showSuccess('Event removed from wishlist');

        } catch (error) {
            console.error('Error removing from wishlist:', error);
            this.showToast('Failed to remove event from wishlist', 'error');
        }
    }

    async updateNotificationSettings(eventId, setting, value, checkboxEl) {
        try {
            const token = localStorage.getItem('accessToken');
            const item = this.wishlistItems.find(item => item.eventId === eventId);
            const requestData = {
                eventId: eventId,
                notifyOnPriceDrop: setting === 'notifyOnPriceDrop' ? value : (item?.notifyOnPriceDrop ?? false),
                notifyBeforeEvent: setting === 'notifyBeforeEvent' ? value : (item?.notifyBeforeEvent ?? false)
            };

            const response = await fetch(`/api/wishlist/update/${eventId}`, {
                method: 'PUT',
                headers: {
                    'Authorization': `Bearer ${token}`,
                    'Content-Type': 'application/json'
                },
                body: JSON.stringify(requestData)
            });

            if (response.status === 401) {
                this.showToast('Please log in to update settings', 'error');
                localStorage.removeItem('accessToken');
                window.location.href = 'login.html';
                return;
            }

            if (!response.ok) {
                throw new Error('Failed to update notification settings');
            }

            if (item) {
                item.notifyOnPriceDrop = requestData.notifyOnPriceDrop;
                item.notifyBeforeEvent = requestData.notifyBeforeEvent;
            }

            this.showSuccess('Notification settings updated');

        } catch (error) {
            console.error('Error updating notification settings:', error);
            if (checkboxEl) {
                checkboxEl.checked = !value;
            }
            this.showToast('Failed to update notification settings', 'error');
        }
    }

    updateWishlistCount() {
        const countElement = document.getElementById('wishlist-count');
        if (countElement) {
            const count = this.wishlistItems.length;
            countElement.textContent = `${count} ${count === 1 ? 'item' : 'items'}`;
        }
    }

    formatDate(dateString) {
        if (!dateString) return 'TBD';
        const date = new Date(dateString);
        if (isNaN(date.getTime())) return 'TBD';
        return date.toLocaleDateString('en-US', {
            year: 'numeric',
            month: 'long',
            day: 'numeric',
            hour: '2-digit',
            minute: '2-digit'
        });
    }

    showLoading() {
        document.getElementById('loading-state')?.classList.remove('hidden');
        document.getElementById('wishlist-container')?.classList.add('hidden');
        document.getElementById('empty-state')?.classList.add('hidden');
        document.getElementById('error-state')?.classList.add('hidden');
    }

    showError(message) {
        document.getElementById('error-state')?.classList.remove('hidden');
        document.getElementById('loading-state')?.classList.add('hidden');
        document.getElementById('wishlist-container')?.classList.add('hidden');
        document.getElementById('empty-state')?.classList.add('hidden');

        const errorMessage = document.querySelector('#error-state p');
        if (errorMessage) {
            errorMessage.textContent = message;
        }
    }

    showToast(message, type = 'success') {
        const toast = document.createElement('div');
        const bgClass = type === 'error' ? 'bg-red-600' : 'bg-green-500';
        const iconClass = type === 'error' ? 'fa-exclamation-circle' : 'fa-check-circle';
        toast.className = `fixed top-4 right-4 ${bgClass} text-white px-6 py-3 rounded-lg shadow-lg z-50`;
        toast.innerHTML = `
            <div class="flex items-center">
                <i class="fas ${iconClass} mr-2"></i>
                <span>${this.escapeHtml(message)}</span>
            </div>
        `;
        document.body.appendChild(toast);
        setTimeout(() => toast.remove(), 3000);
    }

    showSuccess(message) {
        this.showToast(message, 'success');
    }
}

// Global wishlist manager instance
let wishlistManager;

// Initialize when DOM is loaded
document.addEventListener('DOMContentLoaded', () => {
    wishlistManager = new WishlistManager();
    window.wishlistManager = wishlistManager;
});

// Logout function - consistent with layout.js
function handleLogout() {
    if (window.FootballTixLayout) {
        window.FootballTixLayout.logout();
        return;
    }
    ['accessToken', 'userId', 'userData', 'userRole', 'username', 'loginTime', 'sessionExpiry']
        .forEach(k => localStorage.removeItem(k));
    window.location.href = 'index.html';
}
