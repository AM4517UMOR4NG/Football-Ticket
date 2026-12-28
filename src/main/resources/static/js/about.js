/**
 * FootballTix: About page controller (loads live stats, company values, and team from /api/about)
 */
(function () {
    'use strict';

    const esc = (v) => window.FT ? window.FT.escapeHtml(v) : String(v ?? '').replace(/[&<>"']/g, s => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[s]));

    const ICON_MAP = {
        heart: 'fa-heart',
        lightbulb: 'fa-lightbulb',
        shield: 'fa-shield-alt',
        star: 'fa-star'
    };

    function setText(id, value) {
        const el = document.getElementById(id);
        if (el && value !== undefined && value !== null) {
            el.textContent = String(value);
        }
    }

    function renderValues(values) {
        const container = document.getElementById('values-container');
        if (!container || !Array.isArray(values)) return;
        container.innerHTML = values.map(item => {
            const icon = ICON_MAP[item.icon] || 'fa-check-circle';
            return `
                <div class="bg-white dark:bg-neutral-900 rounded-xl p-6 shadow-sm border border-neutral-200 dark:border-neutral-800">
                    <div class="w-11 h-11 rounded-lg bg-emerald-600/10 text-emerald-600 flex items-center justify-center mb-4">
                        <i class="fas ${icon} text-lg" aria-hidden="true"></i>
                    </div>
                    <h3 class="text-lg font-bold mb-2">${esc(item.title)}</h3>
                    <p class="text-sm text-neutral-600 dark:text-neutral-400 leading-relaxed">${esc(item.description)}</p>
                </div>`;
        }).join('');
    }

    function renderTeam(team) {
        const container = document.getElementById('team-container');
        if (!container || !Array.isArray(team)) return;
        container.innerHTML = team.map(member => {
            const initials = (member.name || 'FT')
                .split(/\s+/)
                .slice(0, 2)
                .map(part => part[0] || '')
                .join('')
                .toUpperCase();
            return `
                <div class="bg-white dark:bg-neutral-900 rounded-xl p-6 shadow-sm border border-neutral-200 dark:border-neutral-800 text-center">
                    <div class="w-16 h-16 mx-auto mb-4 rounded-full bg-emerald-600 text-white font-bold text-lg flex items-center justify-center">
                        ${esc(initials)}
                    </div>
                    <h3 class="text-base font-bold">${esc(member.name)}</h3>
                    <p class="text-xs font-semibold uppercase tracking-wide text-emerald-600 mt-1">${esc(member.position)}</p>
                    <p class="text-sm text-neutral-600 dark:text-neutral-400 mt-3 leading-relaxed">${esc(member.bio)}</p>
                </div>`;
        }).join('');
    }

    async function loadAboutData() {
        try {
            const [statsRes, valuesRes, teamRes] = await Promise.all([
                fetch('/api/about/stats'),
                fetch('/api/about/values'),
                fetch('/api/about/team')
            ]);

            if (statsRes.ok) {
                const stats = await statsRes.json();
                setText('total-events', stats.totalEvents ?? 0);
                setText('total-leagues', stats.totalLeagues ?? 0);
                setText('active-leagues', stats.activeLeagues ?? 0);
                if (stats.companyInfo) {
                    setText('mission-text', stats.companyInfo.mission);
                    setText('vision-text', stats.companyInfo.vision);
                }
            }

            if (valuesRes.ok) {
                const data = await valuesRes.json();
                renderValues(data.values || []);
            }

            if (teamRes.ok) {
                const data = await teamRes.json();
                setText('team-members', data.totalMembers ?? (data.team ? data.team.length : 0));
                renderTeam(data.team || []);
            }
        } catch (err) {
            console.error('Failed to load about page data:', err);
        }
    }

    document.addEventListener('DOMContentLoaded', () => {
        setText('ft-year', new Date().getFullYear());
        loadAboutData();
    });
})();