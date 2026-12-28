/**
 * FootballTix: FAQ accordion and live search filter
 */
(function () {
    'use strict';

    window.toggleFAQ = function toggleFAQ(button) {
        const item = button?.closest('.faq-item');
        const answer = item?.querySelector('.faq-answer');
        const icon = button?.querySelector('i, svg');
        if (!answer) return;

        const willOpen = answer.classList.contains('hidden');
        answer.classList.toggle('hidden', !willOpen);
        button.setAttribute('aria-expanded', String(willOpen));
        if (icon) {
            icon.style.transform = willOpen ? 'rotate(180deg)' : '';
        }
    };

    document.addEventListener('DOMContentLoaded', () => {
        const searchInput = document.getElementById('faq-search');
        if (!searchInput) return;

        searchInput.addEventListener('input', () => {
            const query = searchInput.value.trim().toLowerCase();
            document.querySelectorAll('.faq-category').forEach(category => {
                let visibleCount = 0;
                category.querySelectorAll('.faq-item').forEach(item => {
                    const matches = !query || item.textContent.toLowerCase().includes(query);
                    item.classList.toggle('hidden', !matches);
                    if (matches) visibleCount++;
                });
                category.classList.toggle('hidden', visibleCount === 0);
            });
        });
    });
})();