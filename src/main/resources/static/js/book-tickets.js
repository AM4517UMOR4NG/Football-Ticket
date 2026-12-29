/**
 * FootballTix Ticket Booking & Midtrans Snap Checkout (with Idempotency-Key support)
 */
(function () {
    'use strict';

    const API_BASE_URL = '/api';
    const FT = window.FT || {};
    const escapeHtml = FT.escapeHtml || (s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c])));
    const formatCurrency = FT.formatCurrency || (v => 'Rp ' + Number(v || 0).toLocaleString('id-ID'));
    const notify = (msg, isError = false) => {
        if (FT.showToast) return FT.showToast(msg, isError);
        const el = document.createElement('div');
        el.className = `fixed bottom-6 right-6 px-4 py-2 rounded-lg shadow-lg z-50 text-white ${isError ? 'bg-red-600' : 'bg-emerald-600'}`;
        el.textContent = msg;
        document.body.appendChild(el);
        setTimeout(() => el.remove(), 3200);
    };

    const dom = {
        grid: () => document.getElementById('events-grid'),
        loading: () => document.getElementById('loading-state'),
        error: () => document.getElementById('error-state'),
        summary: () => document.getElementById('booking-summary'),
        noSelection: () => document.getElementById('no-selection'),
        title: () => document.getElementById('selected-event-title'),
        venue: () => document.getElementById('selected-event-venue'),
        date: () => document.getElementById('selected-event-date'),
        qty: () => document.getElementById('ticket-count'),
        unitPrice: () => document.getElementById('price-per-ticket'),
        totalPrice: () => document.getElementById('total-price'),
        decBtn: () => document.getElementById('decrease-tickets'),
        incBtn: () => document.getElementById('increase-tickets'),
        confirmBtn: () => document.getElementById('confirm-booking')
    };

    let allEvents = [];
    let selectedEvent = null;
    let currentTicketCount = 1;
    let pendingIdempotencyKey = null;

    function generateIdempotencyKey() {
        if (window.crypto && typeof window.crypto.randomUUID === 'function') {
            return 'bk-' + window.crypto.randomUUID();
        }
        return 'bk-' + Date.now() + '-' + Math.random().toString(36).slice(2, 12);
    }

    function formatDate(dateString) {
        const d = new Date(dateString);
        if (Number.isNaN(d.getTime())) return 'TBD';
        return d.toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' });
    }

    function formatTime(dateString) {
        const d = new Date(dateString);
        if (Number.isNaN(d.getTime())) return '';
        return d.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' });
    }

    function showLoading() {
        dom.loading()?.classList.remove('hidden');
        dom.grid()?.classList.add('hidden');
        dom.error()?.classList.add('hidden');
    }

    function showError(message) {
        const err = dom.error();
        if (err) {
            const label = err.querySelector('.text-red-600');
            if (label) label.textContent = message;
            err.classList.remove('hidden');
        }
        dom.loading()?.classList.add('hidden');
        dom.grid()?.classList.add('hidden');
    }

    async function loadEvents() {
        showLoading();
        try {
            const res = await fetch(`${API_BASE_URL}/events`);
            if (!res.ok) throw new Error('Failed to load matches');
            allEvents = (await res.json()) || [];
            renderEvents(allEvents);
            dom.loading()?.classList.add('hidden');
            dom.grid()?.classList.remove('hidden');
        } catch (err) {
            console.error('Error loading events:', err);
            showError('Failed to load matches. Please try again.');
        }
    }

    function renderEvents(events) {
        const grid = dom.grid();
        if (!grid) return;

        if (!events.length) {
            grid.innerHTML = '<div class="col-span-full text-center py-12 text-gray-500">No matches available right now.</div>';
            return;
        }

        grid.innerHTML = events.map(ev => {
            const avail = Number(ev.availableSeats ?? ev.totalSeats ?? 0);
            const total = Number(ev.totalSeats ?? avail);
            const soldOut = avail <= 0 || (ev.status && ev.status !== 'ACTIVE');
            const selected = selectedEvent && selectedEvent.id === ev.id ? 'ring-2 ring-emerald-600' : '';
            const safeTitle = escapeHtml(ev.title || 'Match');
            const safeVenue = escapeHtml(ev.venue || 'Stadium TBD');
            const safeLeague = escapeHtml(ev.leagueName || 'Football');
            const safeImg = ev.imageUrl ? escapeHtml(ev.imageUrl) : '';

            return `
            <div class="booking-card ${selected} bg-white rounded-2xl shadow-md border border-gray-100 overflow-hidden transition-all duration-200 hover:shadow-xl cursor-pointer" data-event-id="${Number(ev.id)}">
                <div class="h-44 bg-gradient-to-r from-emerald-700 to-slate-900 relative overflow-hidden">
                    ${safeImg ? `<img src="${safeImg}" alt="${safeTitle}" class="w-full h-full object-cover">` : ''}
                    <div class="absolute inset-0 bg-gradient-to-t from-black/65 via-black/15 to-transparent"></div>
                    <span class="absolute top-3 left-3 px-2.5 py-1 rounded-full text-xs font-semibold text-white bg-black/50 backdrop-blur-sm">${safeLeague}</span>
                    <span class="absolute top-3 right-3 px-2.5 py-1 rounded-full text-xs font-semibold text-white bg-black/50 backdrop-blur-sm">${escapeHtml(formatDate(ev.eventDate))}</span>
                    <span class="absolute bottom-3 left-3 px-2.5 py-0.5 rounded-full text-xs font-semibold ${soldOut ? 'bg-red-600 text-white' : 'bg-emerald-600 text-white'}">
                        ${soldOut ? 'Sold Out' : `${avail.toLocaleString()} / ${total.toLocaleString()} seats`}
                    </span>
                </div>
                <div class="p-5">
                    <h3 class="font-bold text-gray-900 text-lg mb-1">${safeTitle}</h3>
                    <p class="text-sm text-gray-600 mb-3"><i class="fas fa-map-marker-alt mr-1.5 text-emerald-600"></i>${safeVenue} &middot; ${escapeHtml(formatTime(ev.eventDate))}</p>
                    <div class="flex items-center justify-between pt-3 border-t border-gray-100">
                        <span class="text-lg font-extrabold text-emerald-700">${formatCurrency(ev.price)}</span>
                        <button type="button" class="select-match-btn px-4 py-2 rounded-lg text-sm font-semibold ${soldOut ? 'bg-gray-200 text-gray-500 cursor-not-allowed' : 'bg-emerald-600 hover:bg-emerald-700 text-white'}"
                                data-event-id="${Number(ev.id)}" ${soldOut ? 'disabled' : ''}>
                            ${soldOut ? 'Unavailable' : 'Select Match'}
                        </button>
                    </div>
                </div>
            </div>`;
        }).join('');

        grid.querySelectorAll('.booking-card').forEach(card => {
            card.addEventListener('click', () => selectEvent(Number(card.dataset.eventId)));
        });
        grid.querySelectorAll('.select-match-btn').forEach(btn => {
            btn.addEventListener('click', e => {
                e.stopPropagation();
                selectEvent(Number(btn.dataset.eventId));
            });
        });
    }

    function selectEvent(eventId) {
        const match = allEvents.find(e => Number(e.id) === Number(eventId));
        if (!match) return;
        const avail = Number(match.availableSeats ?? match.totalSeats ?? 0);
        if (avail <= 0 || (match.status && match.status !== 'ACTIVE')) {
            notify('This match is currently unavailable for booking.', true);
            return;
        }
        selectedEvent = match;
        currentTicketCount = 1;
        pendingIdempotencyKey = null;

        dom.grid()?.querySelectorAll('.booking-card').forEach(card => {
            card.classList.toggle('ring-2', Number(card.dataset.eventId) === Number(match.id));
            card.classList.toggle('ring-emerald-600', Number(card.dataset.eventId) === Number(match.id));
        });

        dom.summary()?.classList.remove('hidden');
        dom.noSelection()?.classList.add('hidden');
        if (dom.title()) dom.title().textContent = match.title || '';
        if (dom.venue()) dom.venue().textContent = match.venue || '';
        if (dom.date()) dom.date().textContent = `${formatDate(match.eventDate)} ${formatTime(match.eventDate)}`.trim();
        if (dom.unitPrice()) dom.unitPrice().textContent = formatCurrency(match.price);
        updateTotals();
        dom.summary()?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }

    function updateTotals() {
        if (!selectedEvent) return;
        if (dom.qty()) dom.qty().textContent = String(currentTicketCount);
        if (dom.totalPrice()) dom.totalPrice().textContent = formatCurrency(Number(selectedEvent.price || 0) * currentTicketCount);
    }

    async function initMidtransSnap() {
        try {
            const res = await fetch(`${API_BASE_URL}/payments/client-key`);
            if (!res.ok) return;
            const data = await res.json();
            if (!data.configured || !data.clientKey || document.querySelector('script[data-midtrans-snap="true"]')) return;
            await new Promise(resolve => {
                const script = document.createElement('script');
                script.src = data.isProduction
                    ? 'https://app.midtrans.com/snap/snap.js'
                    : 'https://app.sandbox.midtrans.com/snap/snap.js';
                script.setAttribute('data-client-key', data.clientKey);
                script.setAttribute('data-midtrans-snap', 'true');
                script.onload = resolve;
                script.onerror = resolve;
                document.head.appendChild(script);
            });
        } catch (err) {
            console.warn('Could not load Midtrans client key:', err);
        }
    }

    async function syncPaymentStatus(orderId, token) {
        try {
            const res = await fetch(`${API_BASE_URL}/payments/sync-status/${encodeURIComponent(orderId)}`, {
                method: 'POST',
                headers: { Authorization: `Bearer ${token}` }
            });
            return res.ok ? await res.json().catch(() => ({})) : {};
        } catch (_) {
            return {};
        }
    }

    async function handleConfirmBooking() {
        if (!selectedEvent) {
            notify('Please select a match first.', true);
            return;
        }
        const token = localStorage.getItem('accessToken');
        if (!token) {
            window.location.href = 'login.html';
            return;
        }

        const btn = dom.confirmBtn();
        if (btn) {
            btn.disabled = true;
            btn.textContent = 'Processing...';
        }

        try {
            if (!pendingIdempotencyKey) {
                pendingIdempotencyKey = generateIdempotencyKey();
            }

            const res = await fetch(`${API_BASE_URL}/bookings`, {
                method: 'POST',
                headers: {
                    Authorization: `Bearer ${token}`,
                    'Content-Type': 'application/json',
                    'Idempotency-Key': pendingIdempotencyKey
                },
                body: JSON.stringify({
                    eventId: selectedEvent.id,
                    numberOfTickets: currentTicketCount
                })
            });

            if (!res.ok) {
                const rawText = await res.text().catch(() => '');
                let parsed = {};
                try { parsed = rawText ? JSON.parse(rawText) : {}; } catch (_) {}
                const msg = parsed.message || parsed.error || parsed.detail || rawText.trim() || `Booking failed (HTTP ${res.status})`;
                throw new Error(msg);
            }

            const booking = await res.json();
            pendingIdempotencyKey = null;

            if (booking.snapToken && window.snap && typeof window.snap.pay === 'function') {
                window.snap.pay(booking.snapToken, {
                    onSuccess: async result => {
                        await syncPaymentStatus(result.order_id || booking.bookingReference, token);
                        notify('Payment confirmed! Redirecting to My Bookings...');
                        setTimeout(() => { window.location.href = 'bookings.html'; }, 1200);
                    },
                    onPending: async result => {
                        await syncPaymentStatus(result.order_id || booking.bookingReference, token);
                        notify('Payment pending. You can track it in My Bookings.');
                        setTimeout(() => { window.location.href = 'bookings.html'; }, 1500);
                    },
                    onError: async result => {
                        if (result?.order_id) await syncPaymentStatus(result.order_id, token);
                        notify('Payment failed. Please retry from My Bookings.', true);
                        resetConfirmButton();
                    },
                    onClose: async () => {
                        await syncPaymentStatus(booking.bookingReference, token);
                        notify('Payment window closed. Complete payment later from My Bookings.');
                        resetConfirmButton();
                    }
                });
            } else if (booking.redirectUrl) {
                window.location.href = booking.redirectUrl;
            } else {
                const synced = await syncPaymentStatus(booking.bookingReference, token);
                notify(synced.status === 'CONFIRMED'
                    ? 'Booking confirmed! Redirecting...'
                    : 'Booking reserved (PENDING). Redirecting to My Bookings...');
                setTimeout(() => { window.location.href = 'bookings.html'; }, 1200);
            }
        } catch (err) {
            console.error('Error creating booking:', err);
            notify(err.message || 'Failed to create booking.', true);
            resetConfirmButton();
        }
    }

    function resetConfirmButton() {
        const btn = dom.confirmBtn();
        if (btn) {
            btn.disabled = false;
            btn.textContent = 'Confirm Booking';
        }
    }

    document.addEventListener('DOMContentLoaded', async () => {
        if (window.FootballTixLayout) window.FootballTixLayout.renderNavbar();

        dom.decBtn()?.addEventListener('click', () => {
            if (currentTicketCount > 1) {
                currentTicketCount--;
                pendingIdempotencyKey = null;
                updateTotals();
            }
        });

        dom.incBtn()?.addEventListener('click', () => {
            const maxAllowed = Math.min(10, Number(selectedEvent?.availableSeats ?? 10));
            if (currentTicketCount < maxAllowed) {
                currentTicketCount++;
                pendingIdempotencyKey = null;
                updateTotals();
            }
        });

        dom.confirmBtn()?.addEventListener('click', handleConfirmBooking);

        await Promise.all([loadEvents(), initMidtransSnap()]);
        const initialId = Number(new URLSearchParams(window.location.search).get('eventId'));
        if (initialId) selectEvent(initialId);
    });

    window.loadEvents = loadEvents;
})();
