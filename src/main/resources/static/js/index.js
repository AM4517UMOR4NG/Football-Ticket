/**
 * FootballTix: Home page controller (carousel, featured matches, wishlist actions)
 */
(function () {
    'use strict';

    const esc = (v) => window.FT ? window.FT.escapeHtml(v) : String(v ?? '').replace(/[&<>"']/g, s => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[s]));

    const formatPrice = (amount) => window.FT
        ? window.FT.formatCurrency(amount)
        : 'Rp ' + Number(amount || 0).toLocaleString('id-ID');

    const notify = (msg, isErr = false) => {
        if (window.FT) window.FT.showToast(msg, isErr);
    };

    const wishlistedIds = new Set();

    function getToken() {
        return localStorage.getItem('accessToken') || sessionStorage.getItem('accessToken');
    }

    function initCarousel() {
        const inner = document.querySelector('.carousel-inner');
        const items = document.querySelectorAll('.carousel-item');
        const indicators = document.querySelectorAll('.indicator');
        const prevBtn = document.querySelector('.carousel-nav.prev');
        const nextBtn = document.querySelector('.carousel-nav.next');
        if (!inner || items.length === 0) return;

        let index = 0;
        let timer = null;

        function render() {
            inner.style.transform = `translateX(-${index * 100}%)`;
            indicators.forEach((dot, i) => {
                dot.classList.toggle('active', i === index);
                dot.setAttribute('aria-selected', String(i === index));
            });
        }

        function start() {
            stop();
            timer = setInterval(() => {
                index = (index + 1) % items.length;
                render();
            }, 5000);
        }

        function stop() {
            if (timer) {
                clearInterval(timer);
                timer = null;
            }
        }

        if (prevBtn) prevBtn.addEventListener('click', () => { index = (index - 1 + items.length) % items.length; render(); start(); });
        if (nextBtn) nextBtn.addEventListener('click', () => { index = (index + 1) % items.length; render(); start(); });
        indicators.forEach((dot, i) => dot.addEventListener('click', () => { index = i; render(); start(); }));
        inner.addEventListener('mouseenter', stop);
        inner.addEventListener('mouseleave', start);
        window.addEventListener('beforeunload', stop);

        render();
        start();
    }

    function updateWishlistButtonUI(eventId, isSaved) {
        const selector = `.wishlist-btn[data-event-id="${eventId}"], [onclick*="addToWishlist(${eventId})"], [onclick*="removeFromWishlist(${eventId})"]`;
        document.querySelectorAll(selector).forEach(btn => {
            btn.dataset.eventId = String(eventId);
            btn.classList.toggle('text-red-500', isSaved);
            btn.title = isSaved ? 'Remove from Wishlist' : 'Add to Wishlist';
            btn.setAttribute('onclick', isSaved ? `removeFromWishlist(${Number(eventId)})` : `addToWishlist(${Number(eventId)})`);
        });
    }

    async function syncWishlistState() {
        const token = getToken();
        if (!token) return;
        try {
            const res = await fetch('/api/wishlist/my-wishlist', {
                headers: { Authorization: `Bearer ${token}` }
            });
            if (!res.ok) return;
            const list = await res.json();
            wishlistedIds.clear();
            (list || []).forEach(item => {
                const id = item.eventId || item.event?.id;
                if (id != null) {
                    wishlistedIds.add(Number(id));
                    updateWishlistButtonUI(Number(id), true);
                }
            });
        } catch (_) {}
    }

    async function addToWishlist(eventId) {
        const token = getToken();
        if (!token) {
            notify('Please sign in to save matches to your wishlist.', true);
            window.location.href = 'login.html';
            return;
        }
        try {
            const res = await fetch('/api/wishlist/add', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
                body: JSON.stringify({ eventId: Number(eventId) })
            });
            if (res.status === 401) {
                window.location.href = 'login.html';
                return;
            }
            if (!res.ok) {
                const err = await res.json().catch(() => ({}));
                throw new Error(err.error || 'Could not add match to wishlist');
            }
            wishlistedIds.add(Number(eventId));
            updateWishlistButtonUI(Number(eventId), true);
            notify('Added to wishlist.');
        } catch (err) {
            notify(err.message || 'Failed to update wishlist.', true);
        }
    }

    async function removeFromWishlist(eventId) {
        const token = getToken();
        if (!token) {
            window.location.href = 'login.html';
            return;
        }
        try {
            const res = await fetch(`/api/wishlist/remove/${encodeURIComponent(eventId)}`, {
                method: 'DELETE',
                headers: { Authorization: `Bearer ${token}` }
            });
            if (res.status === 401) {
                window.location.href = 'login.html';
                return;
            }
            if (!res.ok) throw new Error('Could not remove match from wishlist');
            wishlistedIds.delete(Number(eventId));
            updateWishlistButtonUI(Number(eventId), false);
            notify('Removed from wishlist.');
        } catch (err) {
            notify(err.message || 'Failed to update wishlist.', true);
        }
    }

    function handleBuyTickets(eventId, eventTitle) {
        if (!getToken()) {
            notify('Please sign in to book tickets.', true);
            window.location.href = 'login.html';
            return;
        }
        window.location.href = `book-tickets.html?eventId=${encodeURIComponent(eventId)}&eventTitle=${encodeURIComponent(eventTitle || '')}`;
    }

    function formatKickoff(dateStr) {
        if (!dateStr) return 'TBD';
        const d = new Date(dateStr);
        if (Number.isNaN(d.getTime())) return esc(dateStr);
        return d.toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' })
            + ' ' + d.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' });
    }

    async function loadFeaturedMatches() {
        const container = document.querySelector('#main-content .grid');
        if (!container) return;
        try {
            const res = await fetch('/api/events/featured');
            if (!res.ok) return;
            const events = await res.json();
            if (!Array.isArray(events) || events.length === 0) return;

            container.innerHTML = events.map(ev => {
                const id = Number(ev.id);
                const saved = wishlistedIds.has(id);
                const seats = Number(ev.availableSeats ?? ev.totalSeats ?? 0);
                const soldOut = seats <= 0;
                return `
                    <article class="match-card rounded-2xl border border-neutral-200 dark:border-neutral-800 bg-white dark:bg-neutral-900 overflow-hidden shadow-sm hover:shadow-md transition-shadow flex flex-col justify-between">
                        <div class="bg-emerald-700 text-white p-4 flex items-center justify-between gap-2">
                            <div>
                                <div class="text-xs font-bold uppercase tracking-wider opacity-85">${esc(ev.leagueName || 'Football League')}</div>
                                <div class="text-xs mt-1"><i class="far fa-calendar mr-1" aria-hidden="true"></i>${esc(formatKickoff(ev.eventDate))}</div>
                            </div>
                            <button type="button" class="wishlist-btn p-2 rounded-full bg-white/15 hover:bg-white/25 transition-colors ${saved ? 'text-red-400' : 'text-white'}"
                                data-event-id="${id}" onclick="${saved ? `removeFromWishlist(${id})` : `addToWishlist(${id})`}"
                                title="${saved ? 'Remove from Wishlist' : 'Add to Wishlist'}" aria-label="Toggle wishlist">
                                <i class="fas fa-heart" aria-hidden="true"></i>
                            </button>
                        </div>
                        <div class="p-6 flex-1 flex flex-col justify-between">
                            <div>
                                <h3 class="text-lg font-bold mb-2">${esc(ev.title)}</h3>
                                <p class="text-sm text-neutral-500 mb-4"><i class="fas fa-map-marker-alt mr-1.5 text-emerald-600" aria-hidden="true"></i>${esc(ev.venue || 'Main Stadium')}</p>
                            </div>
                            <div class="border-t border-neutral-200 dark:border-neutral-800 pt-4 flex items-center justify-between gap-3">
                                <div>
                                    <div class="text-xs text-neutral-500">From</div>
                                    <div class="text-base font-bold text-emerald-600">${esc(formatPrice(ev.price))}</div>
                                    <div class="text-xs text-neutral-500">${soldOut ? 'Sold Out' : `${seats} seats left`}</div>
                                </div>
                                <a href="book-tickets.html?eventId=${encodeURIComponent(id)}" class="px-4 py-2.5 rounded-lg text-sm font-semibold ${soldOut ? 'bg-neutral-300 text-neutral-600 pointer-events-none' : 'bg-emerald-600 hover:bg-emerald-700 text-white'}">
                                    ${soldOut ? 'Sold Out' : 'Book Now'}
                                </a>
                            </div>
                        </div>
                    </article>`;
            }).join('');
        } catch (err) {
            console.error('Failed to load featured matches:', err);
        }
    }

    document.addEventListener('DOMContentLoaded', async () => {
        initCarousel();
        await syncWishlistState();
        await loadFeaturedMatches();
    });

    window.addToWishlist = addToWishlist;
    window.removeFromWishlist = removeFromWishlist;
    window.handleBuyTickets = handleBuyTickets;
})();
