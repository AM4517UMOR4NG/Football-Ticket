(function () {
    'use strict';

    const API_BASE = '/api';
    const REDIRECT_URL = 'index.html';
    const SESSION_KEYS = ['accessToken', 'userId', 'userData', 'userRole', 'username', 'loginTime', 'sessionExpiry'];

    const els = {
        form: document.getElementById('loginForm'),
        btn: document.getElementById('loginBtn'),
        overlay: document.getElementById('loadingOverlay'),
        username: document.getElementById('username'),
        password: document.getElementById('password'),
        alert: document.getElementById('alert')
    };

    function setLoading(active) {
        if (els.btn) {
            els.btn.disabled = active;
            els.btn.textContent = active ? 'SIGNING IN...' : 'SIGN IN';
        }
        if (els.overlay) els.overlay.classList.toggle('hidden', !active);
    }

    function showAlert(message, type = 'error') {
        if (!els.alert) return;
        els.alert.textContent = message;
        els.alert.className = `alert ${type}`;
        els.alert.classList.remove('hidden');
        clearTimeout(els.alert._timer);
        els.alert._timer = setTimeout(() => els.alert.classList.add('hidden'), 5000);
    }

    function showToast(message, bgColor, durationMs = 4000) {
        const toast = document.createElement('div');
        toast.style.cssText = `position:fixed;top:20px;right:20px;background:${bgColor};color:#fff;padding:14px 20px;border-radius:8px;box-shadow:0 6px 18px rgba(0,0,0,0.18);z-index:10000;max-width:380px;font-size:14px;font-weight:500;`;
        toast.textContent = message;
        document.body.appendChild(toast);
        setTimeout(() => toast.remove(), durationMs);
    }

    function showError(message) {
        showAlert(message, 'error');
        showToast(message, '#dc2626', 4500);
    }

    function showSuccess(message) {
        showAlert(message, 'success');
        showToast(message, '#0e9f57', 2800);
    }

    function persistAuthSession(data) {
        const resolvedUserId = data.userId ?? data.id;
        localStorage.removeItem('sessionExpiry');
        if (data.accessToken) localStorage.setItem('accessToken', data.accessToken);
        if (resolvedUserId != null) localStorage.setItem('userId', String(resolvedUserId));
        localStorage.setItem('userData', JSON.stringify(data.user || {
            id: resolvedUserId,
            username: data.username,
            email: data.email,
            fullName: data.fullName,
            role: data.role
        }));
        if (data.role) localStorage.setItem('userRole', data.role);
        if (data.username) localStorage.setItem('username', data.username);
        localStorage.setItem('loginTime', new Date().toISOString());
    }

    function resolvePostLoginUrl(role) {
        const requested = new URLSearchParams(window.location.search).get('redirect');
        if (requested && /^[a-z0-9_-]+\.html(\?[a-zA-Z0-9_=&%-]+)?$/i.test(requested)) {
            return requested;
        }
        const normalizedRole = String(role || '').toUpperCase();
        if (normalizedRole === 'ADMIN') return 'admin-dashboard.html';
        if (normalizedRole === 'CASHIER') return 'cashier-dashboard.html';
        return REDIRECT_URL;
    }

    function handleLoginSuccess(response) {
        const payload = response.data || {};
        persistAuthSession(payload);
        const dest = resolvePostLoginUrl(payload.role);
        showSuccess('Login successful! Redirecting...');
        setTimeout(() => { window.location.href = dest; }, 1200);
    }

    function resolveLoginError(error) {
        if (error.response) {
            const { status, data } = error.response;
            if (status === 401) return 'Invalid username or password';
            if (status === 429) return 'Too many login attempts. Please try again later.';
            if (data?.message) return data.message;
        } else if (error.request) {
            return 'Unable to connect to server. Please check your connection.';
        }
        return 'Login failed. Please try again.';
    }

    async function handleLoginSubmit(e) {
        e.preventDefault();
        const username = els.username ? els.username.value.trim() : '';
        const password = els.password ? els.password.value : '';

        if (!username || !password) {
            showError('Please enter both username and password');
            return;
        }

        setLoading(true);
        try {
            const res = await axios.post(`${API_BASE}/auth/login`, { username, password }, {
                timeout: 10000,
                headers: { 'Content-Type': 'application/json' }
            });
            handleLoginSuccess(res);
        } catch (error) {
            setLoading(false);
            showError(resolveLoginError(error));
        }
    }

    async function handleGoogleCredentialResponse(response) {
        setLoading(true);
        try {
            const res = await axios.post(`${API_BASE}/auth/google`, {
                credential: response.credential
            }, {
                timeout: 15000,
                headers: { 'Content-Type': 'application/json' }
            });
            handleLoginSuccess(res);
        } catch (error) {
            setLoading(false);
            showError(error?.response?.data?.message || 'Google authentication failed. Please try again.');
        }
    }

    async function initializeGoogleSignIn() {
        try {
            const { data } = await axios.get(`${API_BASE}/auth/google/client-id`);
            const clientId = data?.clientId;
            if (typeof google !== 'undefined' && google.accounts && clientId) {
                google.accounts.id.initialize({
                    client_id: clientId,
                    callback: handleGoogleCredentialResponse
                });
                const container = document.getElementById('googleContainer');
                if (container) {
                    google.accounts.id.renderButton(container, {
                        theme: 'filled_black', size: 'large', type: 'standard', text: 'signin_with', shape: 'rectangular'
                    });
                }
            }
        } catch (error) {
            console.error('Failed to fetch Google Client ID', error);
        }
    }

    async function checkExistingSession() {
        const token = localStorage.getItem('accessToken');
        if (!token) return;
        try {
            const res = await axios.get(`${API_BASE}/auth/verify`, {
                headers: { Authorization: `Bearer ${token}` },
                timeout: 5000
            });
            if (res.status === 200 && res.data) {
                const dest = resolvePostLoginUrl(res.data.role || localStorage.getItem('userRole'));
                showSuccess('Welcome back! Redirecting...');
                setTimeout(() => { window.location.href = dest; }, 900);
            }
        } catch (err) {
            if (err?.response?.status === 401 || err?.response?.status === 403) {
                SESSION_KEYS.forEach(k => localStorage.removeItem(k));
            }
        }
    }

    if (els.form) els.form.addEventListener('submit', handleLoginSubmit);

    window.addEventListener('load', () => {
        if (els.username) els.username.focus();
        initializeGoogleSignIn();
        checkExistingSession();
    });
})();