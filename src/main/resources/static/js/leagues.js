/**
 * FootballTix: Leagues catalog controller
 */
(function () {
    'use strict';

    const esc = (v) => window.FT ? window.FT.escapeHtml(v) : String(v ?? '').replace(/[&<>"']/g, s => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[s]));

    const state = {
        leagues: [],
        filter: 'all',
        query: '',
        view: 'grid'
    };

    const FILTER_MAP = {
        'all-filter': 'all',
        'active-filter': 'active',
        'england-filter': 'england',
        'spain-filter': 'spain',
        'germany-filter': 'germany',
        'italy-filter': 'italy',
        'france-filter': 'france'
    };

    function setVisible(id, show) {
        const el = document.getElementById(id);
        if (el) el.classList.toggle('hidden', !show);
    }

    function setText(id, val) {
        const el = document.getElementById(id);
        if (el) el.textContent = String(val);
    }

    function updateFilterButtons() {
        Object.entries(FILTER_MAP).forEach(([btnId, filterKey]) => {
            const btn = document.getElementById(btnId);
            if (!btn) return;
            const active = state.filter === filterKey;
            btn.classList.toggle('bg-blue-700', active);
            btn.classList.toggle('text-white', active);
            btn.classList.toggle('bg-gray-100', !active);
            btn.classList.toggle('text-gray-700', !active);
        });
    }

    function getFilteredLeagues() {
        const q = state.query.trim().toLowerCase();
        return state.leagues.filter(league => {
            const country = (league.country || '').toLowerCase();
            const status = (league.status || 'ACTIVE').toUpperCase();
            if (state.filter === 'active' && status !== 'ACTIVE') return false;
            if (!['all', 'active'].includes(state.filter) && !country.includes(state.filter)) return false;
            if (q) {
                const haystack = `${league.name || ''} ${league.country || ''} ${league.description || ''}`.toLowerCase();
                if (!haystack.includes(q)) return false;
            }
            return true;
        });
    }

    function renderLeagues() {
        const grid = document.getElementById('leagues-grid');
        if (!grid) return;

        const items = getFilteredLeagues();
        setVisible('loading-state', false);
        setVisible('error-state', false);
        setVisible('empty-state', items.length === 0);

        if (state.view === 'list') {
            grid.className = 'grid grid-cols-1 gap-4';
        } else {
            grid.className = 'grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-8';
        }

        if (items.length === 0) {
            grid.innerHTML = '';
            return;
        }

        grid.innerHTML = items.map(league => {
            const active = (league.status || 'ACTIVE').toUpperCase() === 'ACTIVE';
            const badgeClass = active ? 'bg-emerald-100 text-emerald-800' : 'bg-gray-100 text-gray-700';
            const matchesHref = `events.html?league=${encodeURIComponent(league.name || '')}`;
            return `
                <article class="bg-white dark:bg-neutral-900 rounded-xl shadow-sm border border-neutral-200 dark:border-neutral-800 overflow-hidden flex flex-col justify-between p-6 hover:shadow-md transition-shadow">
                    <div>
                        <div class="flex items-start justify-between gap-3 mb-3">
                            <div>
                                <h3 class="text-xl font-bold">${esc(league.name)}</h3>
                                <p class="text-sm text-neutral-500 mt-0.5"><i class="fas fa-globe mr-1" aria-hidden="true"></i>${esc(league.country || 'International')}</p>
                            </div>
                            <span class="px-2.5 py-1 rounded-full text-xs font-semibold ${badgeClass}">${esc(league.status || 'ACTIVE')}</span>
                        </div>
                        <p class="text-sm text-neutral-600 dark:text-neutral-400 leading-relaxed mb-4">
                            ${esc(league.description || 'Official league fixtures available for matchday booking.')}
                        </p>
                    </div>
                    <div>
                        <div class="grid grid-cols-2 gap-3 text-xs text-neutral-500 border-t border-neutral-200 dark:border-neutral-800 pt-3 mb-4">
                            <div>Teams: <strong class="text-neutral-900 dark:text-neutral-100">${esc(league.totalTeams ?? '-')}</strong></div>
                            <div>Founded: <strong class="text-neutral-900 dark:text-neutral-100">${esc(league.foundedYear ?? '-')}</strong></div>
                        </div>
                        <a href="${matchesHref}" class="block w-full text-center bg-emerald-600 hover:bg-emerald-700 text-white font-semibold py-2.5 px-4 rounded-lg transition-colors">
                            View Matches <i class="fas fa-arrow-right ml-1" aria-hidden="true"></i>
                        </a>
                    </div>
                </article>`;
        }).join('');
    }

    function updateStats(eventStats) {
        const total = state.leagues.length;
        const active = state.leagues.filter(l => (l.status || 'ACTIVE').toUpperCase() === 'ACTIVE').length;
        const totalTeams = state.leagues.reduce((sum, l) => sum + (Number(l.totalTeams) || 0), 0);
        setText('total-leagues', total);
        setText('active-leagues', active);
        setText('total-teams', totalTeams);
        if (eventStats && eventStats.totalEvents !== undefined) {
            setText('total-events', eventStats.totalEvents);
        }
    }

    async function loadLeagues() {
        setVisible('loading-state', true);
        setVisible('error-state', false);
        setVisible('empty-state', false);

        try {
            const [leaguesRes, statsRes] = await Promise.all([
                fetch('/api/leagues'),
                fetch('/api/events/stats').catch(() => null)
            ]);
            if (!leaguesRes.ok) throw new Error(`HTTP ${leaguesRes.status}`);
            state.leagues = await leaguesRes.json();
            const eventStats = statsRes && statsRes.ok ? await statsRes.json() : null;
            updateStats(eventStats);
            renderLeagues();
        } catch (err) {
            console.error('Failed to load leagues:', err);
            setVisible('loading-state', false);
            setVisible('error-state', true);
        }
    }

    function searchLeagues() {
        const input = document.getElementById('search-input');
        state.query = input ? input.value : '';
        renderLeagues();
    }

    document.addEventListener('DOMContentLoaded', () => {
        Object.entries(FILTER_MAP).forEach(([btnId, filterKey]) => {
            const btn = document.getElementById(btnId);
            if (btn) {
                btn.addEventListener('click', () => {
                    state.filter = filterKey;
                    updateFilterButtons();
                    renderLeagues();
                });
            }
        });

        const searchInput = document.getElementById('search-input');
        if (searchInput) {
            searchInput.addEventListener('input', searchLeagues);
            searchInput.addEventListener('keydown', (e) => {
                if (e.key === 'Enter') searchLeagues();
            });
        }

        const gridBtn = document.getElementById('grid-view');
        const listBtn = document.getElementById('list-view');
        if (gridBtn) gridBtn.addEventListener('click', () => { state.view = 'grid'; renderLeagues(); });
        if (listBtn) listBtn.addEventListener('click', () => { state.view = 'list'; renderLeagues(); });

        updateFilterButtons();
        loadLeagues();
    });

    window.loadLeagues = loadLeagues;
    window.searchLeagues = searchLeagues;
})();