document.addEventListener('DOMContentLoaded', function() {

    // Gatekeeping: CASHIER or ADMIN role can view this page
    const role = (localStorage.getItem('userRole') || '').toUpperCase();
    const token = localStorage.getItem('accessToken') || localStorage.getItem('jwtToken');
    if (!token || (role !== 'CASHIER' && role !== 'ADMIN')) {
        // Block UI and redirect away
        const blocker = document.createElement('div');
        blocker.style.cssText = 'position:fixed;inset:0;display:flex;align-items:center;justify-content:center;background:rgba(0,0,0,.6);z-index:9999;';
        blocker.innerHTML = `
            <div style="background:#fff;border-radius:16px;padding:24px 28px;max-width:420px;width:90%;box-shadow:0 12px 30px rgba(0,0,0,.2);text-align:center;">
                <div style="display:flex;align-items:center;justify-content:center;width:56px;height:56px;border-radius:50%;background:#fee2e2;color:#dc2626;margin:0 auto 12px;">⚠️</div>
                <h3 style="margin:0 0 6px;font-size:18px;font-weight:700;color:#111827;">Akses Ditolak</h3>
                <p style="margin:0;color:#6b7280;font-size:14px;">Halaman ini khusus kasir atau admin. Anda akan diarahkan ke beranda...</p>
            </div>
        `;
        document.body.appendChild(blocker);
        setTimeout(() => { window.location.href = 'index.html'; }, 1500);
        return; // prevent further initialization
    }

    // Load initial data
    loadBookings();

    // Add event listeners for search functionality and quick actions
    const newSaleBtn = document.getElementById('new-sale-btn');
    if (newSaleBtn) {
        newSaleBtn.addEventListener('click', () => {
            window.location.href = 'book-tickets.html';
        });
    }
    document.getElementById('search-btn')?.addEventListener('click', handleSearch);
    document.getElementById('refresh-btn')?.addEventListener('click', loadBookings);
    document.getElementById('search-reference')?.addEventListener('keypress', function(e) {
        if (e.key === 'Enter') handleSearch();
    });
    document.getElementById('status-filter')?.addEventListener('change', handleSearch);
});

function loadBookings() {
    
    const token = localStorage.getItem('accessToken') || localStorage.getItem('jwtToken');
    fetch('/api/cashier/dashboard/bookings', {
        headers: {
            'Content-Type': 'application/json',
            ...(token ? { 'Authorization': `Bearer ${token}` } : {})
        }
    })
    .then(response => {
        
        if (response.status === 401 || response.status === 403) {
            showToast('Unauthorized. Please login as cashier.', true);
            throw new Error('Unauthorized. Please login as cashier first.');
        }
        if (!response.ok) {
            throw new Error('Failed to fetch bookings. Status: ' + response.status);
        }
        return response.json();
    })
    .then(bookings => {
        
        // Store all bookings for filtering
        window.allBookings = bookings || [];
        
        // Populate metrics and modern list
        renderMetrics(window.allBookings);
        handleSearch();
    })
    .catch(error => {
        console.error('Error fetching real bookings:', error);
        const salesEmpty = document.getElementById('sales-empty');
        if (salesEmpty) {
            salesEmpty.textContent = `Error: ${error.message}`;
            salesEmpty.classList.remove('hidden');
        }
        setText('total-count', '0 tiket');
        showToast(error.message || 'Failed to load data', true);
    });
}

function handleSearch() {
    const searchRef = (document.getElementById('search-reference')?.value || '').trim().toLowerCase();
    const statusFilter = document.getElementById('status-filter')?.value || '';

    const filteredBookings = (window.allBookings || []).filter(booking => {
        const ref = String(booking.bookingReference || '').toLowerCase();
        const title = String(booking.eventTitle || '').toLowerCase();
        const matchesSearch = !searchRef || ref.includes(searchRef) || title.includes(searchRef);
        const matchesStatus = !statusFilter || booking.status === statusFilter;
        return matchesSearch && matchesStatus;
    });

    renderSalesList(filteredBookings);
    setText('total-count', `${filteredBookings.length} tiket`);
}

function renderMetrics(bookings) {
    const today = new Date();
    const isSameDay = (d1, d2) => d1.getFullYear() === d2.getFullYear() && d1.getMonth() === d2.getMonth() && d1.getDate() === d2.getDate();

    let salesToday = 0;
    let totalRevenue = 0;
    let ticketsSold = 0;
    let paidTransactions = 0;
    let pendingTransactions = 0;
    let activeMatches = new Set();

    (bookings || []).forEach(b => {
        const status = (b.status || '').toUpperCase();
        const isPaid = status === 'CONFIRMED' || status === 'COMPLETED';
        const amount = Number(b.totalAmount || 0);
        const date = b.bookingDate ? new Date(b.bookingDate) : null;

        if (isPaid) {
            paidTransactions++;
            totalRevenue += amount;
            if (date && !isNaN(date.getTime()) && isSameDay(today, date)) {
                salesToday += amount;
            }
            ticketsSold += Number(b.numberOfTickets || 0);
        } else if (status === 'PENDING') {
            pendingTransactions++;
        }

        if (status === 'CONFIRMED' || status === 'PENDING') {
            activeMatches.add(b.eventTitle || 'Match');
        }
    });

    const avgAmount = paidTransactions > 0 ? totalRevenue / paidTransactions : 0;

    setText('sales-today', formatCurrency(salesToday));
    setText('sales-compare', pendingTransactions > 0
        ? `${paidTransactions} dibayar · ${pendingTransactions} pending`
        : `${paidTransactions} transaksi dibayar`);
    setText('tickets-sold', ticketsSold.toString());
    setText('tickets-left', pendingTransactions > 0 ? `${pendingTransactions} menunggu bayar` : 'Terverifikasi');
    setText('transactions-count', paidTransactions.toString());
    setText('avg-amount', `Rata-rata ${formatCurrency(avgAmount)}`);
    setText('active-matches', activeMatches.size.toString());
    setText('upcoming-matches', `${activeMatches.size} aktif`);
}

function renderSalesList(bookings) {
    
    const list = document.getElementById('sales-list');
    const empty = document.getElementById('sales-empty');
    
    if (!list) {
        console.error('sales-list element not found');
        return;
    }

    list.innerHTML = '';

    if (!Array.isArray(bookings) || bookings.length === 0) {
        if (empty) {
            empty.textContent = 'Belum ada penjualan.';
            empty.classList.remove('hidden');
        }
        return;
    }

    if (empty) {
        empty.classList.add('hidden');
    }


    bookings.forEach(b => {
        const row = document.createElement('div');
        row.className = 'p-6 hover:bg-gray-50 border-l-4 border-blue-200 hover:border-blue-400 transition-all duration-200';
        const dateStr = b.bookingDate ? formatDateTime(b.bookingDate) : '-';
        const statusBadge = getStatusBadge(b.status);
        const pricePerTicket = b.numberOfTickets > 0 ? (b.totalAmount / b.numberOfTickets) : 0;
        const safeRef = escapeHtml(b.bookingReference || '');
        const isPending = (b.status || '').toUpperCase() === 'PENDING';
        const isConfirmed = (b.status || '').toUpperCase() === 'CONFIRMED';
        
        row.innerHTML = `
            <div class="flex items-start justify-between">
                <div class="flex items-start gap-4 flex-1">
                    <div class="w-12 h-12 rounded-full bg-gradient-to-br from-blue-100 to-blue-200 text-blue-700 flex items-center justify-center text-lg">
                        <i class="fas fa-ticket-alt" aria-hidden="true"></i>
                    </div>
                    <div class="flex-1">
                        <div class="flex items-center gap-2 mb-2">
                            <h3 class="font-semibold text-gray-900 text-lg">${escapeHtml(b.eventTitle || 'Event')}</h3>
                            <span class="inline-flex">${statusBadge}</span>
                        </div>
                        <div class="grid grid-cols-1 md:grid-cols-2 gap-4 text-sm text-gray-600">
                            <div>
                                <p><span class="font-medium">Booking Ref:</span> ${safeRef || '-'}</p>
                                <p><span class="font-medium">Tanggal:</span> ${dateStr}</p>
                            </div>
                            <div>
                                <p><span class="font-medium">Jumlah Tiket:</span> ${b.numberOfTickets || 0} tiket</p>
                                <p><span class="font-medium">Harga per Tiket:</span> ${formatCurrency(pricePerTicket)}</p>
                            </div>
                        </div>
                    </div>
                </div>
                <div class="text-right ml-4">
                    <div class="bg-green-50 rounded-lg p-3 border border-green-200">
                        <p class="text-green-700 font-bold text-xl">${formatCurrency(b.totalAmount || 0)}</p>
                        <p class="text-green-600 text-sm">${isPending ? 'Tagihan Pending' : 'Total Pembayaran'}</p>
                    </div>
                    <div class="mt-2 flex items-center justify-end gap-2">
                        ${isPending && b.id ? `<button onclick="confirmBooking(${Number(b.id)})" class="px-3 py-1 bg-emerald-600 text-white hover:bg-emerald-700 rounded-md text-xs font-semibold">Konfirmasi</button>` : ''}
                        ${isPending && b.id ? `<button onclick="cancelPendingBooking(${Number(b.id)}, '${safeRef}')" class="px-3 py-1 bg-red-50 text-red-700 border border-red-200 hover:bg-red-100 rounded-md text-xs font-semibold">Batalkan</button>` : ''}
                        ${isConfirmed && safeRef ? `<button onclick="performGateCheckIn('${safeRef}')" class="px-3 py-1 bg-blue-600 text-white hover:bg-blue-700 rounded-md text-xs font-semibold">Check In</button>` : ''}
                        <button onclick="viewTicketDetails('${safeRef}')" 
                                class="text-blue-600 hover:text-blue-800 text-sm font-medium">
                            Lihat Detail &rarr;
                        </button>
                    </div>
                </div>
            </div>
        `;
        list.appendChild(row);
    });
    
}

async function performGateCheckIn(rawInput) {
    const inputEl = document.getElementById('checkin-input');
    const resultEl = document.getElementById('checkin-result');
    const value = (rawInput || (inputEl ? inputEl.value : '') || '').trim();
    if (!value) {
        showToast('Masukkan QR payload atau booking reference terlebih dahulu.', true);
        return;
    }

    const token = localStorage.getItem('accessToken') || localStorage.getItem('jwtToken');
    const body = value.startsWith('FOOTBALLTIX|')
        ? { qrPayload: value }
        : { bookingReference: value };

    try {
        const res = await fetch('/api/cashier/dashboard/check-in', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                ...(token ? { 'Authorization': `Bearer ${token}` } : {})
            },
            body: JSON.stringify(body)
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            const reason = data.error || data.message || `Check-in ditolak (HTTP ${res.status})`;
            if (resultEl) {
                resultEl.className = 'mt-4 rounded-xl p-4 text-sm font-semibold bg-red-50 text-red-700 border border-red-200';
                resultEl.textContent = `ENTRY DENIED: ${reason}`;
                resultEl.classList.remove('hidden');
            }
            showToast(reason, true);
            return;
        }

        if (inputEl && !rawInput) inputEl.value = '';
        const sigLabel = data.signatureVerified ? 'HMAC Verified' : 'Manual Ref';
        if (resultEl) {
            resultEl.className = 'mt-4 rounded-xl p-4 text-sm font-semibold bg-emerald-50 text-emerald-800 border border-emerald-200';
            resultEl.textContent = `ENTRY GRANTED (${sigLabel}): ${data.bookingReference} | ${data.eventTitle || 'Match'} | ${data.numberOfTickets || 1} ticket(s) | Checked in by ${data.checkedInBy || 'staff'}`;
            resultEl.classList.remove('hidden');
        }
        showToast(`Check-in berhasil: ${data.bookingReference}`);
        loadBookings();
    } catch (error) {
        console.error('Gate check-in failed:', error);
        showToast('Gagal memverifikasi check-in', true);
    }
}

async function exportCashierCsv() {
    const token = localStorage.getItem('accessToken') || localStorage.getItem('jwtToken');
    const status = document.getElementById('status-filter')?.value || '';
    const url = status
        ? `/api/cashier/dashboard/bookings/export?status=${encodeURIComponent(status)}`
        : '/api/cashier/dashboard/bookings/export';
    try {
        const res = await fetch(url, {
            headers: token ? { 'Authorization': `Bearer ${token}` } : {}
        });
        if (!res.ok) {
            throw new Error(`Export failed (HTTP ${res.status})`);
        }
        const blob = await res.blob();
        const objectUrl = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = objectUrl;
        link.download = status ? `cashier-bookings-${status.toLowerCase()}.csv` : 'cashier-bookings.csv';
        document.body.appendChild(link);
        link.click();
        link.remove();
        URL.revokeObjectURL(objectUrl);
        showToast('CSV export downloaded');
    } catch (error) {
        console.error('CSV export failed:', error);
        showToast(error.message || 'Failed to export CSV', true);
    }
}

document.addEventListener('DOMContentLoaded', () => {
    const btn = document.getElementById('checkin-submit-btn');
    const input = document.getElementById('checkin-input');
    const exportBtn = document.getElementById('export-csv-btn');
    if (btn) btn.addEventListener('click', () => performGateCheckIn());
    if (exportBtn) exportBtn.addEventListener('click', exportCashierCsv);
    if (input) {
        input.addEventListener('keydown', (e) => {
            if (e.key === 'Enter') {
                e.preventDefault();
                performGateCheckIn();
            }
        });
    }
});

async function confirmBooking(bookingId) {
    if (!bookingId) return;
    if (!confirm('Konfirmasi pembayaran booking ini?')) return;

    const token = localStorage.getItem('accessToken') || localStorage.getItem('jwtToken');
    try {
        const res = await fetch(`/api/bookings/${bookingId}/confirm`, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                ...(token ? { 'Authorization': `Bearer ${token}` } : {})
            }
        });
        if (!res.ok) {
            const errData = await res.json().catch(() => ({}));
            throw new Error(errData.detail || errData.error || errData.message || `Gagal konfirmasi (HTTP ${res.status})`);
        }
        showToast('Booking berhasil dikonfirmasi!');
        loadBookings();
    } catch (error) {
        console.error('Error confirming booking:', error);
        showToast(error.message || 'Gagal mengonfirmasi booking', true);
    }
}

async function cancelPendingBooking(bookingId, bookingRef) {
    if (!bookingId) return;
    if (!confirm(`Batalkan pesanan PENDING ${bookingRef || '#' + bookingId}? Kursi akan langsung dikembalikan.`)) return;

    const token = localStorage.getItem('accessToken') || localStorage.getItem('jwtToken');
    try {
        const res = await fetch(`/api/bookings/${bookingId}/cancel`, {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                ...(token ? { 'Authorization': `Bearer ${token}` } : {})
            }
        });
        if (!res.ok) {
            const errData = await res.json().catch(() => ({}));
            throw new Error(errData.detail || errData.error || errData.message || `Gagal membatalkan (HTTP ${res.status})`);
        }
        showToast(`Booking ${bookingRef || '#' + bookingId} berhasil dibatalkan`);
        loadBookings();
    } catch (error) {
        console.error('Error cancelling pending booking:', error);
        showToast(error.message || 'Gagal membatalkan booking', true);
    }
}

function showToast(message, isError = false) {
    if (window.FT && window.FT.showToast) {
        window.FT.showToast(message, isError);
        return;
    }
    const el = document.createElement('div');
    el.style.cssText = `
        position: fixed; top: 20px; right: 20px; z-index: 10000;
        background: ${isError ? '#dc2626' : '#2563eb'}; color: #fff; padding: 12px 16px;
        border-radius: 10px; box-shadow: 0 8px 20px rgba(0,0,0,.15); font-weight:600;`;
    el.textContent = message;
    document.body.appendChild(el);
    setTimeout(() => el.remove(), 2500);
}

function setText(id, text) {
    const el = document.getElementById(id);
    if (el) el.textContent = text;
}

function formatCurrency(val) {
    if (window.FT && window.FT.formatCurrency) {
        return window.FT.formatCurrency(val);
    }
    return new Intl.NumberFormat('id-ID', { style: 'currency', currency: 'IDR', maximumFractionDigits: 0 }).format(Number(val || 0));
}

function formatDateTime(dt) {
    try { return new Date(dt).toLocaleString('id-ID', { dateStyle: 'full', timeStyle: 'short' }); } catch { return '-'; }
}

function getStatusBadge(status) {
    const s = (status || '').toUpperCase();
    const map = {
        CONFIRMED: 'bg-green-100 text-green-700',
        PENDING: 'bg-yellow-100 text-yellow-700',
        CANCELLED: 'bg-red-100 text-red-700',
        COMPLETED: 'bg-blue-100 text-blue-700'
    };
    const cls = map[s] || 'bg-gray-100 text-gray-700';
    return `<span class="px-2 py-0.5 text-xs rounded-full ${cls}">${escapeHtml(s || 'UNKNOWN')}</span>`;
}

function escapeHtml(str) {
    if (window.FT && window.FT.escapeHtml) {
        return window.FT.escapeHtml(str);
    }
    return String(str).replace(/[&<>"']/g, s => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[s]));
}

function viewTicketDetails(bookingReference) {
    const booking = (window.allBookings || []).find(b => b.bookingReference === bookingReference);
    
    if (booking) {
        showTicketModal(booking);
    } else {
        showToast('Tiket tidak ditemukan.', true);
    }
}

function showTicketModal(booking) {
    const safeRef = escapeHtml(booking.bookingReference || '');
    const isPending = (booking.status || '').toUpperCase() === 'PENDING';
    const modal = document.createElement('div');
    modal.className = 'fixed inset-0 bg-black bg-opacity-50 flex items-center justify-center z-50';
    modal.innerHTML = `
        <div class="bg-white rounded-2xl p-6 max-w-2xl w-full mx-4 max-h-[90vh] overflow-y-auto">
            <div class="flex justify-between items-center mb-6">
                <h2 class="text-2xl font-bold text-gray-900">Detail Tiket</h2>
                <button onclick="this.closest('.fixed').remove()" class="text-gray-400 hover:text-gray-600 text-2xl">&times;</button>
            </div>
            
            <div class="space-y-6">
                <div class="bg-blue-50 rounded-lg p-4">
                    <h3 class="font-semibold text-blue-900 mb-2">Informasi Event</h3>
                    <p class="text-blue-800 text-lg">${escapeHtml(booking.eventTitle || 'Event')}</p>
                </div>
                
                <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div class="bg-gray-50 rounded-lg p-4">
                        <h4 class="font-semibold text-gray-900 mb-2">Booking Information</h4>
                        <p><span class="font-medium">Reference:</span> ${safeRef || '-'}</p>
                        <p><span class="font-medium">Status:</span> ${getStatusBadge(booking.status)}</p>
                        <p><span class="font-medium">Tanggal Booking:</span> ${booking.bookingDate ? formatDateTime(booking.bookingDate) : '-'}</p>
                        ${booking.checkedInAt ? `<p><span class="font-medium">Checked In:</span> ${formatDateTime(booking.checkedInAt)} (${escapeHtml(booking.checkedInBy || 'staff')})</p>` : ''}
                    </div>
                    
                    <div class="bg-gray-50 rounded-lg p-4">
                        <h4 class="font-semibold text-gray-900 mb-2">Detail Tiket</h4>
                        <p><span class="font-medium">Jumlah Tiket:</span> ${booking.numberOfTickets || 0}</p>
                        <p><span class="font-medium">Harga per Tiket:</span> ${formatCurrency(booking.numberOfTickets > 0 ? (booking.totalAmount / booking.numberOfTickets) : 0)}</p>
                        <p><span class="font-medium">Total:</span> ${formatCurrency(booking.totalAmount || 0)}</p>
                    </div>
                </div>
                
                <div class="bg-green-50 rounded-lg p-4 border border-green-200">
                    <h4 class="font-semibold text-green-900 mb-2">Status Pembayaran</h4>
                    <div class="flex items-center gap-2">
                        ${getStatusBadge(booking.status)}
                        <span class="text-green-700 font-medium">${getStatusText(booking.status)}</span>
                    </div>
                </div>
            </div>
            
            <div class="mt-6 flex justify-end gap-3">
                <button onclick="this.closest('.fixed').remove()" 
                        class="px-4 py-2 bg-gray-500 text-white rounded-lg hover:bg-gray-600">
                    Tutup
                </button>
                ${isPending && booking.id ? `<button onclick="this.closest('.fixed').remove(); cancelPendingBooking(${Number(booking.id)}, '${safeRef}')" class="px-4 py-2 bg-red-600 text-white rounded-lg hover:bg-red-700">Batalkan Booking</button>` : ''}
                ${isPending && booking.id ? `<button onclick="this.closest('.fixed').remove(); confirmBooking(${Number(booking.id)})" class="px-4 py-2 bg-emerald-600 text-white rounded-lg hover:bg-emerald-700">Konfirmasi Booking</button>` : ''}
                <button onclick="printTicket('${safeRef}')" 
                        class="px-4 py-2 bg-blue-600 text-white rounded-lg hover:bg-blue-700">
                    Cetak Tiket
                </button>
            </div>
        </div>
    `;
    
    document.body.appendChild(modal);
}

function getStatusText(status) {
    const statusMap = {
        'CONFIRMED': 'Tiket Terkonfirmasi',
        'PENDING': 'Menunggu Konfirmasi',
        'CANCELLED': 'Dibatalkan',
        'COMPLETED': 'Selesai'
    };
    return statusMap[status] || 'Status Tidak Diketahui';
}

async function printTicket(bookingReference) {
    const token = localStorage.getItem('accessToken') || localStorage.getItem('jwtToken');
    let qrDataUrl = '';
    try {
        const res = await fetch(`/api/bookings/${encodeURIComponent(bookingReference)}/qr?size=200`, {
            headers: token ? { 'Authorization': `Bearer ${token}` } : {}
        });
        if (res.ok) {
            const blob = await res.blob();
            qrDataUrl = await new Promise((resolve, reject) => {
                const reader = new FileReader();
                reader.onloadend = () => resolve(reader.result);
                reader.onerror = reject;
                reader.readAsDataURL(blob);
            });
        }
    } catch (e) {
        console.warn('Could not load QR for ticket print:', e);
    }

    const booking = (window.allBookings || []).find(b => b.bookingReference === bookingReference);
    const printWindow = window.open('', '_blank');
    if (!printWindow) {
        showToast('Izinkan popup browser untuk mencetak tiket.', true);
        return;
    }
    printWindow.document.write(`
        <html>
        <head>
            <title>Tiket - ${escapeHtml(bookingReference)}</title>
            <style>
                body { font-family: Arial, sans-serif; margin: 20px; }
                .ticket { border: 2px solid #000; padding: 20px; max-width: 400px; }
                .header { text-align: center; font-size: 18px; font-weight: bold; margin-bottom: 16px; }
                .info { margin: 8px 0; font-size: 14px; }
                .qr { text-align: center; margin: 16px 0; }
                .footer { text-align: center; margin-top: 16px; font-size: 12px; color: #555; }
            </style>
        </head>
        <body>
            <div class="ticket">
                <div class="header">🎫 TIKET FOOTBALLTIX</div>
                ${booking ? `<div class="info"><strong>Event:</strong> ${escapeHtml(booking.eventTitle || '-')}</div>` : ''}
                <div class="info"><strong>Booking Reference:</strong> ${escapeHtml(bookingReference)}</div>
                ${booking ? `<div class="info"><strong>Jumlah Tiket:</strong> ${booking.numberOfTickets || 0}</div>` : ''}
                ${booking ? `<div class="info"><strong>Status:</strong> ${escapeHtml(booking.status || '-')}</div>` : ''}
                <div class="info"><strong>Tanggal Cetak:</strong> ${new Date().toLocaleString('id-ID')}</div>
                ${qrDataUrl ? `<div class="qr"><img src="${qrDataUrl}" alt="Ticket QR" width="160" height="160" /></div>` : ''}
                <div class="footer">Terima kasih telah menggunakan FootballTix!</div>
            </div>
        </body>
        </html>
    `);
    printWindow.document.close();
    printWindow.print();
}