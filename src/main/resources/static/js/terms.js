/**
 * FootballTix: Terms page reading progress and smooth anchor navigation
 */
(function () {
    'use strict';

    document.addEventListener('DOMContentLoaded', () => {
        const bar = document.createElement('div');
        bar.setAttribute('aria-hidden', 'true');
        bar.style.cssText = 'position:fixed;top:0;left:0;height:3px;width:0;background:#0e9f57;z-index:60;transition:width 0.1s linear;';
        document.body.appendChild(bar);

        const updateProgress = () => {
            const scrollable = document.documentElement.scrollHeight - window.innerHeight;
            const pct = scrollable > 0 ? Math.min(100, Math.max(0, (window.scrollY / scrollable) * 100)) : 0;
            bar.style.width = pct + '%';
        };
        window.addEventListener('scroll', updateProgress, { passive: true });
        updateProgress();

        document.querySelectorAll('a[href^="#"]').forEach(link => {
            link.addEventListener('click', (e) => {
                const targetId = link.getAttribute('href').slice(1);
                const target = targetId ? document.getElementById(targetId) : null;
                if (target) {
                    e.preventDefault();
                    target.scrollIntoView({ behavior: 'smooth', block: 'start' });
                }
            });
        });
    });
})();
