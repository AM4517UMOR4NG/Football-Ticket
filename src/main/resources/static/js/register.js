(function () {
    'use strict';

    const API_BASE = '/api';

    const els = {
        form: document.getElementById('registerForm'),
        btn: document.getElementById('registerBtn'),
        password: document.getElementById('password'),
        togglePassword: document.getElementById('togglePassword'),
        eyeIcon: document.getElementById('eyeIcon'),
        passwordStrength: document.getElementById('passwordStrength'),
        strengthBar: document.getElementById('strengthBar'),
        strengthLevel: document.getElementById('strengthLevel'),
        agreeTerms: document.getElementById('agreeTerms'),
        termsModal: document.getElementById('termsModal'),
        closeModal: document.getElementById('closeModal'),
        acceptTerms: document.getElementById('acceptTerms'),
        declineTerms: document.getElementById('declineTerms'),
        modalBackdrop: document.getElementById('modalBackdrop'),
        termsLink: document.querySelector('.terms-link'),
        alert: document.getElementById('alert'),
        loadingOverlay: document.getElementById('loadingOverlay')
    };

    function showAlert(message, type = 'error') {
        if (!els.alert) return;
        els.alert.textContent = message;
        els.alert.className = `alert ${type}`;
        els.alert.classList.remove('hidden');
        clearTimeout(els.alert._timer);
        els.alert._timer = setTimeout(() => els.alert.classList.add('hidden'), 5000);
    }

    function setLoading(show) {
        if (els.btn) els.btn.disabled = show;
        if (els.loadingOverlay) els.loadingOverlay.classList.toggle('hidden', !show);
    }

    function setTermsModalVisible(visible) {
        if (!els.termsModal) return;
        els.termsModal.classList.toggle('hidden', !visible);
        document.body.style.overflow = visible ? 'hidden' : '';
    }

    function updatePasswordStrength(password) {
        let score = 0;
        if (password.length >= 8) score++;
        if (password.length >= 12) score++;
        if (/[a-z]/.test(password)) score++;
        if (/[A-Z]/.test(password)) score++;
        if (/[0-9]/.test(password)) score++;
        if (/[^A-Za-z0-9]/.test(password)) score++;

        const levelClass = score >= 5 ? 'strong' : score >= 3 ? 'medium' : 'weak';
        const level = score >= 5 ? 'Strong' : score >= 3 ? 'Medium' : 'Weak';
        if (els.strengthBar) els.strengthBar.className = `strength-bar-fill ${levelClass}`;
        if (els.strengthLevel) {
            els.strengthLevel.textContent = level;
            els.strengthLevel.className = levelClass;
        }
    }

    function initPasswordControls() {
        if (els.togglePassword && els.password && els.eyeIcon) {
            els.togglePassword.addEventListener('click', (e) => {
                e.preventDefault();
                const showPlain = els.password.type === 'password';
                els.password.type = showPlain ? 'text' : 'password';
                els.eyeIcon.style.opacity = showPlain ? '0.7' : '1';
                els.togglePassword.setAttribute('aria-label', showPlain ? 'Hide password' : 'Show password');
            });
        }
        if (els.password && els.passwordStrength) {
            els.password.addEventListener('input', () => {
                const pwd = els.password.value;
                els.passwordStrength.classList.toggle('hidden', pwd.length === 0);
                if (pwd.length > 0) updatePasswordStrength(pwd);
            });
        }
    }

    function initTermsModal() {
        els.termsLink?.addEventListener('click', (e) => {
            e.preventDefault();
            setTermsModalVisible(true);
        });
        els.closeModal?.addEventListener('click', () => setTermsModalVisible(false));
        els.modalBackdrop?.addEventListener('click', () => setTermsModalVisible(false));
        els.acceptTerms?.addEventListener('click', () => {
            if (els.agreeTerms) els.agreeTerms.checked = true;
            setTermsModalVisible(false);
            showAlert('Terms & Conditions accepted', 'success');
        });
        els.declineTerms?.addEventListener('click', () => {
            if (els.agreeTerms) els.agreeTerms.checked = false;
            setTermsModalVisible(false);
        });
        document.addEventListener('keydown', (e) => {
            if (e.key === 'Escape' && els.termsModal && !els.termsModal.classList.contains('hidden')) {
                setTermsModalVisible(false);
            }
        });
    }

    async function handleRegisterSubmit(e) {
        e.preventDefault();
        if (els.agreeTerms && !els.agreeTerms.checked) {
            showAlert('Please agree to the Terms & Conditions', 'error');
            return;
        }

        const username = document.getElementById('username')?.value.trim() || '';
        const email = document.getElementById('email')?.value.trim() || '';
        const fullName = document.getElementById('fullName')?.value.trim() || '';
        const phoneNumber = document.getElementById('phoneNumber')?.value.trim() || '';
        const password = els.password?.value || '';

        if (!username || !email || !fullName || !password) {
            showAlert('Please fill in all required fields', 'error');
            return;
        }
        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
            showAlert('Please enter a valid email address', 'error');
            return;
        }
        if (password.length < 8) {
            showAlert('Password must be at least 8 characters long', 'error');
            return;
        }

        setLoading(true);
        try {
            await axios.post(`${API_BASE}/auth/register`, {
                username, email, fullName, phoneNumber: phoneNumber || null, password
            });
            showAlert('Registration successful! Redirecting to login...', 'success');
            setTimeout(() => { window.location.href = 'login.html'; }, 1400);
        } catch (error) {
            const data = error?.response?.data;
            const fieldErrors = data?.fieldErrors && typeof data.fieldErrors === 'object'
                ? Object.values(data.fieldErrors).join('. ')
                : '';
            showAlert(fieldErrors || data?.message || data?.error || 'Registration failed. Please try again.', 'error');
        } finally {
            setLoading(false);
        }
    }

    async function handleGoogleCredentialResponse(response) {
        setLoading(true);
        try {
            const { data = {} } = await axios.post(`${API_BASE}/auth/google`, {
                credential: response.credential
            }, { timeout: 15000, headers: { 'Content-Type': 'application/json' } });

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

            showAlert('Google sign-up successful! Redirecting...', 'success');
            setTimeout(() => { window.location.href = 'index.html'; }, 1200);
        } catch (error) {
            setLoading(false);
            showAlert(error?.response?.data?.message || 'Google registration failed. Please try again.', 'error');
        }
    }

    async function initializeGoogleSignUp() {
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
                        theme: 'filled_black', size: 'large', type: 'standard', text: 'signup_with', shape: 'rectangular'
                    });
                }
            }
        } catch (error) {
            console.error('Failed to fetch Google Client ID', error);
        }
    }

    document.addEventListener('DOMContentLoaded', () => {
        initPasswordControls();
        initTermsModal();
        els.form?.addEventListener('submit', handleRegisterSubmit);
    });

    window.addEventListener('load', initializeGoogleSignUp);
})();
