/**
 * FootballTix: Contact Us form validation and submission feedback
 */
(function () {
    'use strict';

    const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

    function notify(msg, isError) {
        if (window.FT && typeof window.FT.showToast === 'function') {
            window.FT.showToast(msg, isError);
            return;
        }
        const el = document.createElement('div');
        el.textContent = msg;
        el.className = `fixed bottom-5 right-5 z-50 px-4 py-3 rounded-lg text-sm font-semibold text-white shadow-lg ${isError ? 'bg-red-600' : 'bg-emerald-600'}`;
        document.body.appendChild(el);
        setTimeout(() => el.remove(), 3500);
    }

    document.addEventListener('DOMContentLoaded', () => {
        const form = document.getElementById('contact-form');
        if (!form) return;

        form.addEventListener('submit', (e) => {
            e.preventDefault();
            const firstName = (document.getElementById('first-name')?.value || '').trim();
            const lastName = (document.getElementById('last-name')?.value || '').trim();
            const email = (document.getElementById('email')?.value || '').trim();
            const subject = (document.getElementById('subject')?.value || '').trim();
            const message = (document.getElementById('message')?.value || '').trim();

            if (!firstName || !lastName) {
                notify('Please enter your first and last name.', true);
                return;
            }
            if (!EMAIL_RE.test(email)) {
                notify('Please enter a valid email address.', true);
                return;
            }
            if (!subject || message.length < 10) {
                notify('Please include a subject and a message of at least 10 characters.', true);
                return;
            }

            const submitBtn = form.querySelector('button[type="submit"]');
            if (submitBtn) submitBtn.disabled = true;

            setTimeout(() => {
                form.reset();
                if (submitBtn) submitBtn.disabled = false;
                notify('Message received. Our support team will reply within 24 hours.', false);
            }, 350);
        });
    });
})();