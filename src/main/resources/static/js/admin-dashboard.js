// Admin Dashboard JS - Improved Version
const API_BASE_URL = '/api/admin';

// DOM Elements
const statTotalUsers = document.getElementById('stat-total-users');
const statTotalBookings = document.getElementById('stat-total-bookings');
const statConfirmedBookings = document.getElementById('stat-confirmed-bookings');
const statCancelledBookings = document.getElementById('stat-cancelled-bookings');
const usersTableBody = document.getElementById('admin-users-tbody');
const bookingsTableBody = document.getElementById('admin-bookings-tbody');
const toast = document.getElementById('toast');

// Chart.js instances
let userRoleChart, bookingStatusChart;

// --- Strict Authentication Check ---
async function checkAdminAuth() {
    const token = localStorage.getItem('accessToken');
    const userRole = localStorage.getItem('userRole');

    // First check: token and role must exist
    if (!token || userRole !== 'ADMIN') {
        redirectToLogin();
        return false;
    }

    try {
        // Second check: verify token with backend
        const response = await fetch('/api/auth/verify', {
            method: 'GET',
            headers: {
                'Authorization': `Bearer ${token}`,
                'Content-Type': 'application/json'
            }
        });

        if (!response.ok) {
            throw new Error('Token verification failed');
        }

        const userData = await response.json();

        // Third check: confirm admin role from backend
        if (userData.role !== 'ADMIN') {
            throw new Error('Insufficient privileges');
        }

        // Update user data in localStorage
        localStorage.setItem('userData', JSON.stringify(userData));
        return true;

    } catch (error) {
        console.error('Authentication verification failed:', error);
        clearAuthData();
        redirectToLogin();
        return false;
    }
}

// --- Clear authentication data ---
function clearAuthData() {
    [
        'accessToken', 'jwtToken', 'refreshToken',
        'userId', 'username', 'userRole', 'userData',
        'loginTime', 'sessionExpiry'
    ].forEach(key => localStorage.removeItem(key));
}

// --- Redirect to login ---
function redirectToLogin() {
    showToast('Access denied. Admin privileges required.', true);
    setTimeout(() => {
        window.location.href = '/login.html';
    }, 1500);
}

// --- Fetch & Render Statistics ---
async function loadStats(skipAuthCheck = false) {
    try {
        if (!skipAuthCheck) {
            const isAuthenticated = await checkAdminAuth();
            if (!isAuthenticated) return;
        }

        const [userStats, bookingStats] = await Promise.all([
            fetchJson(`${API_BASE_URL}/users/stats`),
            fetchJson(`${API_BASE_URL}/bookings/stats`)
        ]);

        // Update stats display
        updateStatElement(statTotalUsers, userStats?.total, 0);
        updateStatElement(statTotalBookings, bookingStats?.total, 0);
        updateStatElement(statConfirmedBookings, bookingStats?.confirmed, 0);
        updateStatElement(statCancelledBookings, bookingStats?.cancelled, 0);

    } catch (error) {
        console.error('Error loading stats:', error);
        showToast('Failed to load statistics', true);
        // Reset stats to 0 on error
        updateStatElement(statTotalUsers, 0);
        updateStatElement(statTotalBookings, 0);
        updateStatElement(statConfirmedBookings, 0);
        updateStatElement(statCancelledBookings, 0);
    }
}

// --- Helper function to update stat elements ---
function updateStatElement(element, value, fallback = 0) {
    if (element) {
        element.textContent = value !== null && value !== undefined ? value : fallback;
    }
}

// --- Fetch & Render User Table ---
async function loadUsers(skipAuthCheck = false) {
    if (!usersTableBody) {
        console.error('Users table body element not found');
        return;
    }

    try {
        if (!skipAuthCheck) {
            const isAuthenticated = await checkAdminAuth();
            if (!isAuthenticated) return;
        }

        usersTableBody.innerHTML = '<tr><td colspan="6"><div class="flex items-center justify-center py-4"><div class="animate-spin rounded-full h-6 w-6 border-b-2 border-blue-600"></div><span class="ml-2">Loading users...</span></div></td></tr>';

        const users = await fetchJson(`${API_BASE_URL}/users`);

        if (!users) {
            throw new Error('Failed to fetch users data');
        }

        renderUsersTable(users);
        renderUserRoleChart(users);

    } catch (error) {
        console.error('Error loading users:', error);
        usersTableBody.innerHTML = '<tr><td colspan="6" class="text-center py-4 text-red-600">Failed to load users. Please try again.</td></tr>';
        showToast('Failed to load users', true);
    }
}

// --- Render Users Table ---
function renderUsersTable(users) {
    if (!Array.isArray(users) || users.length === 0) {
        usersTableBody.innerHTML = '<tr><td colspan="6" class="text-center py-4 text-gray-500">No users found.</td></tr>';
        return;
    }

    usersTableBody.innerHTML = users.map(user => {
        const fullName = user.fullName || [user.firstName, user.lastName].filter(Boolean).join(' ') || '-';
        const roleBadgeClass = user.role === 'ADMIN'
            ? 'bg-red-100 text-red-700'
            : user.role === 'CASHIER'
                ? 'bg-emerald-100 text-emerald-700'
                : 'bg-blue-100 text-blue-700';
        return `
        <tr class="hover:bg-gray-50">
            <td class="px-4 py-2">${escapeHtml(user.id || '-')}</td>
            <td class="px-4 py-2">${escapeHtml(user.username || '-')}</td>
            <td class="px-4 py-2">${escapeHtml(user.email || '-')}</td>
            <td class="px-4 py-2">${escapeHtml(fullName)}</td>
            <td class="px-4 py-2">
                <span class="px-2 py-1 rounded-full text-xs font-semibold ${roleBadgeClass}">
                    ${escapeHtml(user.role || 'USER')}
                </span>
            </td>
            <td class="px-4 py-2">
                ${user.role !== 'ADMIN' ? `<button onclick="deleteUser(${Number(user.id)})" class="text-red-600 hover:text-red-800 hover:underline transition-colors">Delete</button>` : '<span class="text-gray-400">Protected</span>'}
            </td>
        </tr>
        `;
    }).join('');
}

// --- Fetch & Render Booking Table ---
async function loadBookings(skipAuthCheck = false) {
    if (!bookingsTableBody) {
        console.error('Bookings table body element not found');
        return;
    }

    try {
        if (!skipAuthCheck) {
            const isAuthenticated = await checkAdminAuth();
            if (!isAuthenticated) return;
        }

        bookingsTableBody.innerHTML = '<tr><td colspan="5"><div class="flex items-center justify-center py-4"><div class="animate-spin rounded-full h-6 w-6 border-b-2 border-blue-600"></div><span class="ml-2">Loading bookings...</span></div></td></tr>';

        const bookings = await fetchJson(`${API_BASE_URL}/bookings`);

        if (!bookings) {
            throw new Error('Failed to fetch bookings data');
        }


        renderBookingsTable(bookings);
        renderBookingStatusChart(bookings);

    } catch (error) {
        console.error('Error loading bookings:', error);
        bookingsTableBody.innerHTML = '<tr><td colspan="5" class="text-center py-4 text-red-600">Failed to load bookings. Please try again.</td></tr>';
        showToast('Failed to load bookings', true);
    }
}

// --- Render Bookings Table ---
function renderBookingsTable(bookings) {
    if (!Array.isArray(bookings) || bookings.length === 0) {
        bookingsTableBody.innerHTML = '<tr><td colspan="5" class="text-center py-4 text-gray-500">No bookings found.</td></tr>';
        return;
    }

    bookingsTableBody.innerHTML = bookings.map(booking => {
        // Ambil judul event dari DTO
        const eventTitle = booking.eventTitle || booking.eventName || booking.title || 'Unknown Event';
        // Safely extract user information
        const username = booking.user?.username ||
            booking.user?.email ||
            booking.userDetails?.username ||
            booking.username ||
            booking.username || // fallback untuk DTO
            'Unknown User';
        return `
        <tr class="hover:bg-gray-50">
            <td class="px-4 py-2">${escapeHtml(booking.id || '-')}</td>
            <td class="px-4 py-2">${escapeHtml(username)}</td>
            <td class="px-4 py-2">${escapeHtml(eventTitle)}</td>
            <td class="px-4 py-2">
                <span class="px-2 py-1 rounded-full text-xs font-semibold ${getStatusClass(booking.status)}">
                    ${escapeHtml(booking.status || 'UNKNOWN')}
                </span>
            </td>
            <td class="px-4 py-2">
                <button onclick="deleteBooking(${Number(booking.id)})" class="text-red-600 hover:text-red-800 hover:underline transition-colors">Delete</button>
            </td>
        </tr>
        `;
    }).join('');
}

// --- Helper function for status classes ---
function getStatusClass(status) {
    switch (status?.toLowerCase()) {
        case 'confirmed':
            return 'bg-green-100 text-green-700';
        case 'cancelled':
        case 'canceled':
            return 'bg-red-100 text-red-700';
        case 'pending':
            return 'bg-yellow-100 text-yellow-700';
        case 'completed':
            return 'bg-blue-100 text-blue-700';
        default:
            return 'bg-gray-100 text-gray-700';
    }
}

// --- Helper function to escape HTML ---
function escapeHtml(text) {
    if (text === null || text === undefined) return '-';
    return window.FT ? window.FT.escapeHtml(text) : String(text);
}

// --- Semantic color maps and theme helpers for Admin charts ---
const ROLE_COLORS = {
    USER: '#0e9f57',
    CASHIER: '#2563eb',
    ADMIN: '#6366f1',
    UNKNOWN: '#64748b'
};

const STATUS_COLORS = {
    CONFIRMED: '#0e9f57',
    COMPLETED: '#2563eb',
    PENDING: '#f59e0b',
    CANCELLED: '#ef4444',
    CANCELED: '#ef4444',
    UNKNOWN: '#64748b'
};

let lastUsersData = [];
let lastBookingsData = [];

function getChartThemeTokens() {
    const isDark = document.documentElement.classList.contains('dark');
    return {
        textColor: isDark ? '#cbd5e1' : '#334155',
        borderColor: isDark ? '#111518' : '#f8fafc',
        tooltipBg: isDark ? '#0f172a' : '#111827'
    };
}

// --- Chart.js: User Role Doughnut Chart ---
function renderUserRoleChart(users) {
    try {
        lastUsersData = Array.isArray(users) ? users : [];
        const roleCounts = lastUsersData.reduce((acc, user) => {
            const role = (user.role || 'UNKNOWN').toUpperCase();
            acc[role] = (acc[role] || 0) + 1;
            return acc;
        }, {});

        const ctx = document.getElementById('userRoleChart');
        if (!ctx) return;

        if (userRoleChart) userRoleChart.destroy();

        const labels = Object.keys(roleCounts);
        const colors = labels.map(role => ROLE_COLORS[role] || ROLE_COLORS.UNKNOWN);
        const theme = getChartThemeTokens();

        userRoleChart = new Chart(ctx.getContext('2d'), {
            type: 'doughnut',
            data: {
                labels,
                datasets: [{
                    data: Object.values(roleCounts),
                    backgroundColor: colors,
                    borderWidth: 3,
                    borderColor: theme.borderColor,
                    borderRadius: 6,
                    spacing: 2,
                    hoverOffset: 6
                }]
            },
            options: {
                cutout: '64%',
                plugins: {
                    legend: {
                        position: 'bottom',
                        labels: {
                            color: theme.textColor,
                            usePointStyle: true,
                            pointStyle: 'circle',
                            padding: 18,
                            font: { family: "'Barlow', sans-serif", size: 12, weight: '600' }
                        }
                    },
                    tooltip: {
                        backgroundColor: theme.tooltipBg,
                        padding: 10,
                        cornerRadius: 8,
                        callbacks: {
                            label: function (context) {
                                return ` ${context.label}: ${context.parsed} users`;
                            }
                        }
                    }
                },
                responsive: true,
                maintainAspectRatio: false
            }
        });
    } catch (error) {
        console.error('Error rendering user role chart:', error);
    }
}

// --- Chart.js: Booking Status Doughnut Chart ---
function renderBookingStatusChart(bookings) {
    try {
        lastBookingsData = Array.isArray(bookings) ? bookings : [];
        const statusCounts = lastBookingsData.reduce((acc, booking) => {
            const status = (booking.status || 'UNKNOWN').toUpperCase();
            acc[status] = (acc[status] || 0) + 1;
            return acc;
        }, {});

        const ctx = document.getElementById('bookingStatusChart');
        if (!ctx) return;

        if (bookingStatusChart) bookingStatusChart.destroy();

        const orderedKeys = ['CONFIRMED', 'COMPLETED', 'PENDING', 'CANCELLED', 'CANCELED']
            .filter(key => Object.prototype.hasOwnProperty.call(statusCounts, key))
            .concat(Object.keys(statusCounts).filter(key => !['CONFIRMED', 'COMPLETED', 'PENDING', 'CANCELLED', 'CANCELED'].includes(key)));
        const colors = orderedKeys.map(status => STATUS_COLORS[status] || STATUS_COLORS.UNKNOWN);
        const theme = getChartThemeTokens();

        bookingStatusChart = new Chart(ctx.getContext('2d'), {
            type: 'doughnut',
            data: {
                labels: orderedKeys,
                datasets: [{
                    data: orderedKeys.map(k => statusCounts[k]),
                    backgroundColor: colors,
                    borderWidth: 3,
                    borderColor: theme.borderColor,
                    borderRadius: 6,
                    spacing: 2,
                    hoverOffset: 6
                }]
            },
            options: {
                cutout: '64%',
                plugins: {
                    legend: {
                        position: 'bottom',
                        labels: {
                            color: theme.textColor,
                            usePointStyle: true,
                            pointStyle: 'circle',
                            padding: 18,
                            font: { family: "'Barlow', sans-serif", size: 12, weight: '600' }
                        }
                    },
                    tooltip: {
                        backgroundColor: theme.tooltipBg,
                        padding: 10,
                        cornerRadius: 8,
                        callbacks: {
                            label: function (context) {
                                return ` ${context.label}: ${context.parsed} bookings`;
                            }
                        }
                    }
                },
                responsive: true,
                maintainAspectRatio: false
            }
        });
    } catch (error) {
        console.error('Error rendering booking status chart:', error);
    }
}

// Re-render charts cleanly whenever light/dark mode toggles
new MutationObserver(() => {
    if (lastUsersData.length > 0) renderUserRoleChart(lastUsersData);
    if (lastBookingsData.length > 0) renderBookingStatusChart(lastBookingsData);
}).observe(document.documentElement, { attributes: true, attributeFilter: ['class'] });

// --- Delete User ---
async function deleteUser(userId) {
    if (!confirm('Are you sure you want to delete this user? This action cannot be undone.')) return;

    try {
        const isAuthenticated = await checkAdminAuth();
        if (!isAuthenticated) return;

        const token = localStorage.getItem('accessToken');
        const response = await fetch(`${API_BASE_URL}/users/${userId}`, {
            method: 'DELETE',
            headers: {
                'Authorization': `Bearer ${token}`,
                'Content-Type': 'application/json'
            }
        });

        if (response.ok) {
            showToast('User deleted successfully!');
            await Promise.all([loadUsers(true), loadStats(true)]);
        } else {
            const errorData = await response.json().catch(() => ({ message: 'Unknown error' }));
            throw new Error(errorData.error || errorData.message || `HTTP ${response.status}`);
        }
    } catch (error) {
        console.error('Delete user error:', error);
        showToast(`Failed to delete user: ${error.message}`, true);
    }
}

// --- Delete Booking ---
async function deleteBooking(bookingId) {
    if (!confirm('Are you sure you want to delete this booking? This action cannot be undone.')) return;

    try {
        const isAuthenticated = await checkAdminAuth();
        if (!isAuthenticated) return;

        const token = localStorage.getItem('accessToken');
        const response = await fetch(`${API_BASE_URL}/bookings/${bookingId}`, {
            method: 'DELETE',
            headers: {
                'Authorization': `Bearer ${token}`,
                'Content-Type': 'application/json'
            }
        });

        if (response.ok) {
            showToast('Booking deleted successfully!');
            await Promise.all([loadBookings(true), loadStats(true)]);
        } else {
            const errorData = await response.json().catch(() => ({ message: 'Unknown error' }));
            throw new Error(errorData.error || errorData.message || `HTTP ${response.status}`);
        }
    } catch (error) {
        console.error('Delete booking error:', error);
        showToast(`Failed to delete booking: ${error.message}`, true);
    }
}

// --- Toast Notification ---
function showToast(message, isError = false) {
    if (!toast) {
        console.warn('Toast element not found');
        return;
    }

    toast.textContent = message;
    toast.className = `fixed bottom-6 right-6 px-6 py-3 rounded-lg shadow-lg z-50 transition-all duration-300 ${isError ? 'bg-red-600 border-red-700' : 'bg-green-600 border-green-700'
        } text-white border`;

    toast.style.display = 'block';
    toast.classList.remove('hidden');

    // Add fade-in animation
    setTimeout(() => toast.style.opacity = '1', 10);

    setTimeout(() => {
        toast.style.opacity = '0';
        setTimeout(() => {
            toast.classList.add('hidden');
            toast.style.display = 'none';
        }, 300);
    }, 3000);
}

// --- Helper: Fetch JSON with better error handling ---
async function fetchJson(url) {
    try {
        const token = localStorage.getItem('accessToken');

        const response = await fetch(url, {
            headers: {
                'Authorization': `Bearer ${token}`,
                'Content-Type': 'application/json'
            }
        });


        if (response.status === 401 || response.status === 403) {
            // Token invalid or insufficient privileges
            clearAuthData();
            redirectToLogin();
            return null;
        }

        if (!response.ok) {
            const errorData = await response.json().catch(() => ({ message: 'Unknown error' }));
            throw new Error(errorData.error || errorData.message || `HTTP ${response.status}`);
        }

        const data = await response.json();
        return data;

    } catch (error) {
        console.error('fetchJson error:', error);
        if (error.message.includes('401') || error.message.includes('403')) {
            clearAuthData();
            redirectToLogin();
        }
        throw error;
    }
}

// --- Match & League Management (Admin CRUD) ---
let cachedAdminEvents = [];
let cachedAdminLeagues = [];

function formatIdr(amount) {
    if (window.FT && window.FT.formatCurrency) return window.FT.formatCurrency(amount);
    return 'Rp ' + Number(amount || 0).toLocaleString('id-ID');
}

async function loadAdminEvents() {
    const tbody = document.getElementById('admin-events-tbody');
    if (!tbody) return;
    try {
        const events = await fetchJson('/api/events');
        cachedAdminEvents = Array.isArray(events) ? events : [];
        if (!cachedAdminEvents.length) {
            tbody.innerHTML = '<tr><td colspan="7" class="text-center py-4 text-gray-500">No matches found.</td></tr>';
            return;
        }
        tbody.innerHTML = cachedAdminEvents.map(ev => {
            const status = (ev.status || 'ACTIVE').toUpperCase();
            const statusBadge = status === 'ACTIVE'
                ? 'bg-emerald-100 text-emerald-700'
                : status === 'CANCELLED'
                    ? 'bg-red-100 text-red-700'
                    : 'bg-gray-100 text-gray-700';
            const nextStatus = status === 'ACTIVE' ? 'CANCELLED' : 'ACTIVE';
            return `
            <tr class="hover:bg-gray-50 dark:hover:bg-white/5">
                <td class="px-4 py-2">${escapeHtml(ev.id)}</td>
                <td class="px-4 py-2">
                    <div class="font-semibold text-gray-900 dark:text-white">${escapeHtml(ev.title)}</div>
                    <div class="text-xs text-gray-500">${escapeHtml(ev.venue || '-')}</div>
                </td>
                <td class="px-4 py-2 text-sm">${escapeHtml(ev.leagueName || '-')}</td>
                <td class="px-4 py-2 text-sm tabular-nums">${Number(ev.availableSeats ?? 0).toLocaleString()} / ${Number(ev.totalSeats ?? 0).toLocaleString()}</td>
                <td class="px-4 py-2 text-sm font-medium">${escapeHtml(formatIdr(ev.price))}</td>
                <td class="px-4 py-2"><span class="px-2 py-1 rounded-full text-xs font-semibold ${statusBadge}">${escapeHtml(status)}</span></td>
                <td class="px-4 py-2 whitespace-nowrap space-x-2">
                    <button type="button" onclick="toggleEventStatus(${Number(ev.id)}, '${nextStatus}')" class="text-blue-600 hover:underline text-xs font-semibold">${status === 'ACTIVE' ? 'Cancel Match' : 'Activate'}</button>
                    <button type="button" onclick="deleteAdminEvent(${Number(ev.id)})" class="text-red-600 hover:underline text-xs font-semibold">Delete</button>
                </td>
            </tr>`;
        }).join('');
    } catch (error) {
        console.error('Error loading admin events:', error);
        tbody.innerHTML = '<tr><td colspan="7" class="text-center py-4 text-red-600">Failed to load matches.</td></tr>';
    }
}

async function loadAdminLeagues() {
    const tbody = document.getElementById('admin-leagues-tbody');
    if (!tbody) return;
    try {
        const leagues = await fetchJson('/api/leagues');
        cachedAdminLeagues = Array.isArray(leagues) ? leagues : [];
        populateEventLeagueOptions();
        if (!cachedAdminLeagues.length) {
            tbody.innerHTML = '<tr><td colspan="6" class="text-center py-4 text-gray-500">No leagues found.</td></tr>';
            return;
        }
        tbody.innerHTML = cachedAdminLeagues.map(lg => {
            const status = (lg.status || 'ACTIVE').toUpperCase();
            const badge = status === 'ACTIVE' ? 'bg-emerald-100 text-emerald-700' : 'bg-gray-100 text-gray-700';
            const nextStatus = status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
            return `
            <tr class="hover:bg-gray-50 dark:hover:bg-white/5">
                <td class="px-4 py-2">${escapeHtml(lg.id)}</td>
                <td class="px-4 py-2 font-semibold text-gray-900 dark:text-white">${escapeHtml(lg.name)}</td>
                <td class="px-4 py-2 text-sm">${escapeHtml(lg.country || '-')}</td>
                <td class="px-4 py-2 text-sm">${escapeHtml(lg.totalTeams ?? '-')}</td>
                <td class="px-4 py-2"><span class="px-2 py-1 rounded-full text-xs font-semibold ${badge}">${escapeHtml(status)}</span></td>
                <td class="px-4 py-2 whitespace-nowrap space-x-2">
                    <button type="button" onclick="toggleLeagueStatus(${Number(lg.id)}, '${nextStatus}')" class="text-blue-600 hover:underline text-xs font-semibold">${status === 'ACTIVE' ? 'Deactivate' : 'Activate'}</button>
                    <button type="button" onclick="deleteAdminLeague(${Number(lg.id)})" class="text-red-600 hover:underline text-xs font-semibold">Delete</button>
                </td>
            </tr>`;
        }).join('');
    } catch (error) {
        console.error('Error loading admin leagues:', error);
        tbody.innerHTML = '<tr><td colspan="6" class="text-center py-4 text-red-600">Failed to load leagues.</td></tr>';
    }
}

function populateEventLeagueOptions() {
    const select = document.getElementById('new-event-league');
    if (!select) return;
    select.innerHTML = '<option value="">No League</option>' + cachedAdminLeagues.map(lg =>
        `<option value="${Number(lg.id)}">${escapeHtml(lg.name)}</option>`
    ).join('');
}

function openCreateEventModal() {
    populateEventLeagueOptions();
    const modal = document.getElementById('create-event-modal');
    if (modal) {
        modal.classList.remove('hidden');
        modal.classList.add('flex');
    }
}

function openCreateLeagueModal() {
    const modal = document.getElementById('create-league-modal');
    if (modal) {
        modal.classList.remove('hidden');
        modal.classList.add('flex');
    }
}

function closeAdminModals() {
    ['create-event-modal', 'create-league-modal'].forEach(id => {
        const el = document.getElementById(id);
        if (el) {
            el.classList.add('hidden');
            el.classList.remove('flex');
        }
    });
}

async function handleCreateEventSubmit(e) {
    e.preventDefault();
    const token = localStorage.getItem('accessToken');
    const leagueVal = document.getElementById('new-event-league')?.value;
    const rawDate = document.getElementById('new-event-date')?.value || '';
    const eventDate = rawDate.length === 16 ? `${rawDate}:00` : rawDate;
    const payload = {
        title: document.getElementById('new-event-title')?.value.trim(),
        venue: document.getElementById('new-event-venue')?.value.trim(),
        eventDate,
        totalSeats: Number(document.getElementById('new-event-seats')?.value || 0),
        price: Number(document.getElementById('new-event-price')?.value || 0),
        leagueId: leagueVal ? Number(leagueVal) : null,
        status: 'ACTIVE'
    };
    try {
        const res = await fetch('/api/events', {
            method: 'POST',
            headers: { 'Authorization': `Bearer ${token}`, 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const body = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(body.error || `Failed (HTTP ${res.status})`);
        document.getElementById('create-event-form')?.reset();
        closeAdminModals();
        showToast('Match created successfully!');
        await loadAdminEvents();
    } catch (err) {
        showToast(err.message || 'Failed to create match', true);
    }
}

async function toggleEventStatus(eventId, nextStatus) {
    const ev = cachedAdminEvents.find(e => Number(e.id) === Number(eventId));
    if (!ev) return;
    if (!confirm(`Change match "${ev.title}" status to ${nextStatus}?`)) return;
    const token = localStorage.getItem('accessToken');
    try {
        const res = await fetch(`/api/events/${Number(eventId)}`, {
            method: 'PUT',
            headers: { 'Authorization': `Bearer ${token}`, 'Content-Type': 'application/json' },
            body: JSON.stringify({ ...ev, status: nextStatus })
        });
        const body = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(body.error || `Update failed (HTTP ${res.status})`);
        showToast(`Match status updated to ${nextStatus}`);
        await loadAdminEvents();
    } catch (err) {
        showToast(err.message || 'Failed to update match', true);
    }
}

async function deleteAdminEvent(eventId) {
    if (!confirm('Delete this match? Matches with existing bookings cannot be deleted.')) return;
    const token = localStorage.getItem('accessToken');
    try {
        const res = await fetch(`/api/events/${Number(eventId)}`, {
            method: 'DELETE',
            headers: { 'Authorization': `Bearer ${token}` }
        });
        const body = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(body.error || `Delete failed (HTTP ${res.status})`);
        showToast('Match deleted successfully!');
        await loadAdminEvents();
    } catch (err) {
        showToast(err.message || 'Failed to delete match', true);
    }
}

async function handleCreateLeagueSubmit(e) {
    e.preventDefault();
    const token = localStorage.getItem('accessToken');
    const payload = {
        name: document.getElementById('new-league-name')?.value.trim(),
        country: document.getElementById('new-league-country')?.value.trim(),
        totalTeams: Number(document.getElementById('new-league-teams')?.value || 18),
        status: 'ACTIVE'
    };
    try {
        const res = await fetch('/api/leagues', {
            method: 'POST',
            headers: { 'Authorization': `Bearer ${token}`, 'Content-Type': 'application/json' },
            body: JSON.stringify(payload)
        });
        const body = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(body.error || `Failed (HTTP ${res.status})`);
        document.getElementById('create-league-form')?.reset();
        closeAdminModals();
        showToast('League created successfully!');
        await loadAdminLeagues();
    } catch (err) {
        showToast(err.message || 'Failed to create league', true);
    }
}

async function toggleLeagueStatus(leagueId, nextStatus) {
    const lg = cachedAdminLeagues.find(l => Number(l.id) === Number(leagueId));
    if (!lg) return;
    if (!confirm(`Change league "${lg.name}" status to ${nextStatus}?`)) return;
    const token = localStorage.getItem('accessToken');
    try {
        const res = await fetch(`/api/leagues/${Number(leagueId)}`, {
            method: 'PUT',
            headers: { 'Authorization': `Bearer ${token}`, 'Content-Type': 'application/json' },
            body: JSON.stringify({ ...lg, status: nextStatus })
        });
        const body = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(body.error || `Update failed (HTTP ${res.status})`);
        showToast(`League status updated to ${nextStatus}`);
        await loadAdminLeagues();
    } catch (err) {
        showToast(err.message || 'Failed to update league', true);
    }
}

async function deleteAdminLeague(leagueId) {
    if (!confirm('Delete this league? Leagues containing booked matches cannot be deleted.')) return;
    const token = localStorage.getItem('accessToken');
    try {
        const res = await fetch(`/api/leagues/${Number(leagueId)}`, {
            method: 'DELETE',
            headers: { 'Authorization': `Bearer ${token}` }
        });
        if (!res.ok) {
            const body = await res.json().catch(() => ({}));
            throw new Error(body.error || `Delete failed (HTTP ${res.status})`);
        }
        showToast('League deleted successfully!');
        await Promise.all([loadAdminLeagues(), loadAdminEvents()]);
    } catch (err) {
        showToast(err.message || 'Failed to delete league', true);
    }
}

// --- Refresh data function ---
async function refreshAllData(silent = false) {
    try {
        const isAuthenticated = await checkAdminAuth();
        if (!isAuthenticated) return;

        if (!silent) showToast('Refreshing data...', false);
        await Promise.all([
            loadStats(true),
            loadUsers(true),
            loadBookings(true),
            loadAdminEvents(),
            loadAdminLeagues()
        ]);
        if (!silent) showToast('Data refreshed successfully!');
    } catch (error) {
        console.error('Error refreshing data:', error);
        if (!silent) showToast('Failed to refresh data', true);
    }
}

// --- Initialize Admin Dashboard ---
async function initAdminDashboard() {
    try {
        const isAuthenticated = await checkAdminAuth();
        if (!isAuthenticated) return;

        document.getElementById('create-event-form')?.addEventListener('submit', handleCreateEventSubmit);
        document.getElementById('create-league-form')?.addEventListener('submit', handleCreateLeagueSubmit);

        await Promise.all([
            loadStats(true),
            loadUsers(true),
            loadBookings(true),
            loadAdminEvents(),
            loadAdminLeagues()
        ]);

        setInterval(() => refreshAllData(true), 5 * 60 * 1000);
    } catch (error) {
        console.error('Failed to initialize admin dashboard:', error);
        showToast('Failed to initialize dashboard', true);
    }
}

// --- Export bookings CSV (sanitized by backend CsvSanitizer) ---
async function exportAdminBookingsCsv() {
    try {
        const isAuthenticated = await checkAdminAuth();
        if (!isAuthenticated) return;

        const token = localStorage.getItem('accessToken');
        const response = await fetch(`${API_BASE_URL}/bookings/export`, {
            headers: { 'Authorization': `Bearer ${token}` }
        });
        if (!response.ok) {
            throw new Error(`Export failed (HTTP ${response.status})`);
        }
        const blob = await response.blob();
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = 'footballtix-bookings.csv';
        document.body.appendChild(link);
        link.click();
        link.remove();
        URL.revokeObjectURL(url);
        showToast('Bookings CSV exported successfully!');
    } catch (error) {
        console.error('CSV export error:', error);
        showToast(`Failed to export CSV: ${error.message}`, true);
    }
}

// --- Expose functions to global scope for HTML onclick handlers ---
window.deleteUser = deleteUser;
window.deleteBooking = deleteBooking;
window.refreshAllData = refreshAllData;
window.exportAdminBookingsCsv = exportAdminBookingsCsv;
window.openCreateEventModal = openCreateEventModal;
window.openCreateLeagueModal = openCreateLeagueModal;
window.closeAdminModals = closeAdminModals;
window.toggleEventStatus = toggleEventStatus;
window.deleteAdminEvent = deleteAdminEvent;
window.toggleLeagueStatus = toggleLeagueStatus;
window.deleteAdminLeague = deleteAdminLeague;
window.handleLogout = function () {
    if (window.FootballTixLayout) {
        window.FootballTixLayout.logout();
        return;
    }
    clearAuthData();
    window.location.href = 'index.html';
};

// Initialize when DOM is loaded
document.addEventListener('DOMContentLoaded', initAdminDashboard);

// Silently refresh dashboard data when returning to tab without spamming toasts
document.addEventListener('visibilitychange', () => {
    if (!document.hidden) {
        refreshAllData(true);
    }
});