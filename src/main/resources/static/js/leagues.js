// FootballTix - Leagues Page JavaScript

/* --------------------- Navigation & Auth --------------------- */
function updateNavigation() {
    if (window.FootballTixLayout) {
        window.FootballTixLayout.renderNavbar();
    }
}

function handleLogout() {
    if (window.FootballTixLayout) {
        window.FootballTixLayout.logout();
        return;
    }
    localStorage.removeItem('accessToken');
    localStorage.removeItem('userId');
    localStorage.removeItem('username');
    localStorage.removeItem('userRole');
    window.location.href = 'index.html';
}

class FootballLeaguesManager {
    constructor() {
        this.API_BASE_URL = '/api';

        // State management
        this.state = {
            leagues: [],
            filteredLeagues: [],
            currentFilter: 'all',
            currentView: 'grid',
            searchQuery: '',
            isLoading: false,
            error: null,
            stats: {
                totalLeagues: 0,
                activeLeagues: 0,
                totalTeams: 0,
                totalEvents: 0
            }
        };

        // Cache and performance
        this.cache = new Map();
        this.cacheTimeout = 5 * 60 * 1000; // 5 minutes
        this.searchDebounceTime = 300;
        this.searchTimeout = null;
        this.statsUpdateInterval = null;

        // Performance optimization
        this.intersectionObserver = null;
        this.lazyLoadedImages = new Set();

        // DOM elements cache
        this.elements = {};

        this.init();
    }

    async init() {
        try {
            this.cacheElements();
            this.setupEventListeners();
            this.setupIntersectionObserver();
            await this.loadLeagues();
            this.startRealTimeUpdates();
        } catch (error) {
            console.error('Error initializing leagues manager:', error);
            this.setState({ error: 'Failed to initialize page. Please refresh and try again.' });
        }
    }

    cacheElements() {
        const elementIds = [
            'leagues-grid', 'loading-state', 'error-state', 'empty-state',
            'search-input', 'all-filter', 'active-filter', 'england-filter',
            'spain-filter', 'germany-filter', 'italy-filter', 'france-filter',
            'grid-view', 'list-view', 'total-leagues', 'active-leagues',
            'total-teams', 'total-events'
        ];

        elementIds.forEach(id => {
            this.elements[id] = document.getElementById(id);
        });
    }

    setState(newState) {
        const prevState = { ...this.state };
        this.state = { ...this.state, ...newState };
        this.onStateChange(prevState, this.state);
    }

    onStateChange(prevState, currentState) {
        if (prevState.isLoading !== currentState.isLoading) {
            this.toggleLoading(currentState.isLoading);
        }

        if (prevState.error !== currentState.error) {
            this.showError(currentState.error);
        }

        if (prevState.filteredLeagues !== currentState.filteredLeagues) {
            this.renderLeagues(currentState.filteredLeagues);
        }

        if (prevState.stats !== currentState.stats) {
            this.updateStatsDisplay(currentState.stats);
        }
    }

    setupEventListeners() {
        const filterMapping = {
            'all-filter': 'all',
            'active-filter': 'active',
            'england-filter': 'england',
            'spain-filter': 'spain',
            'germany-filter': 'germany',
            'italy-filter': 'italy',
            'france-filter': 'france'
        };

        Object.entries(filterMapping).forEach(([elementId, filter]) => {
            const element = this.elements[elementId];
            if (element) {
                element.addEventListener('click', () => this.setFilter(filter));
            }
        });

        if (this.elements['grid-view']) {
            this.elements['grid-view'].addEventListener('click', () => this.setViewMode('grid'));
        }

        if (this.elements['list-view']) {
            this.elements['list-view'].addEventListener('click', () => this.setViewMode('list'));
        }

        if (this.elements['search-input']) {
            this.elements['search-input'].addEventListener('input', this.debounce(() => {
                this.performSearch();
            }, this.searchDebounceTime));

            this.elements['search-input'].addEventListener('keypress', (e) => {
                if (e.key === 'Enter') {
                    clearTimeout(this.searchTimeout);
                    this.performSearch();
                }
            });
        }

        document.addEventListener('keydown', (e) => {
            if (e.key === 'Escape') {
                this.closeModal();
            }

            if ((e.ctrlKey || e.metaKey) && e.key === 'k') {
                e.preventDefault();
                if (this.elements['search-input']) {
                    this.elements['search-input'].focus();
                }
            }
        });

        document.addEventListener('click', (e) => {
            if (e.target.classList.contains('modal-backdrop')) {
                this.closeModal();
            }
        });

        window.addEventListener('online', () => {
            console.log('Connection restored');
            this.refreshData();
        });

        window.addEventListener('offline', () => {
            console.log('Connection lost');
        });

        document.addEventListener('visibilitychange', () => {
            if (document.hidden) {
                this.pauseRealTimeUpdates();
            } else {
                this.resumeRealTimeUpdates();
            }
        });
    }

    setupIntersectionObserver() {
        this.intersectionObserver = new IntersectionObserver(
            (entries) => {
                entries.forEach(entry => {
                    if (entry.isIntersecting) {
                        this.lazyLoadImage(entry.target);
                    }
                });
            },
            {
                rootMargin: '50px',
                threshold: 0.1
            }
        );
    }

    lazyLoadImage(imgElement) {
        if (this.lazyLoadedImages.has(imgElement)) return;

        const src = imgElement.dataset.src;
        if (src) {
            imgElement.src = src;
            imgElement.removeAttribute('data-src');
            this.lazyLoadedImages.add(imgElement);
            this.intersectionObserver.unobserve(imgElement);
        }
    }

    async loadLeagues(useCache = true) {
        try {
            this.setState({ isLoading: true, error: null });

            const cacheKey = 'leagues';
            const cached = this.getFromCache(cacheKey);

            if (useCache && cached) {
                this.processLeaguesData(cached);
                return;
            }

            const response = await this.apiRequest('/leagues');
            if (!response.ok) {
                throw new Error(`HTTP ${response.status}: ${response.statusText}`);
            }
            let leagues = await response.json();

            // Fetch events for each league using the real /api/events/league/{league} endpoint
            leagues = await Promise.all(
                leagues.map(async league => {
                    try {
                        const eventsResponse = await this.apiRequest(`/events/league/${encodeURIComponent(league.id)}`);
                        if (eventsResponse.ok) {
                            league.events = await eventsResponse.json();
                        } else {
                            league.events = [];
                        }
                    } catch (error) {
                        console.warn(`Failed to fetch events for league ${league.id}:`, error);
                        league.events = [];
                    }
                    return league;
                })
            );

            this.validateLeaguesData(leagues);
            this.setCache(cacheKey, leagues);
            this.processLeaguesData(leagues);

        } catch (error) {
            console.error('Error loading leagues:', error);
            this.setState({
                error: `Failed to load leagues: ${error.message}`,
                isLoading: false
            });
        }
    }

    processLeaguesData(leagues) {
        this.setState({
            leagues,
            filteredLeagues: this.filterLeagues(leagues, this.state.currentFilter),
            isLoading: false
        });

        this.calculateStats(leagues);
    }

    validateLeaguesData(leagues) {
        if (!Array.isArray(leagues)) {
            throw new Error('Invalid response format: expected array of leagues');
        }

        leagues.forEach((league, index) => {
            if (!league.id) {
                throw new Error(`League at index ${index} missing required 'id' field`);
            }
            if (!Array.isArray(league.events)) {
                league.events = [];
            }
        });
    }

    async calculateStats(leagues) {
        const totalLeagues = leagues.length;
        const activeLeagues = leagues.filter(l => l.status === 'ACTIVE').length;
        const totalTeams = leagues.reduce((sum, l) => sum + (parseInt(l.totalTeams, 10) || 0), 0);
        const totalEvents = leagues.reduce((sum, l) => sum + (l.events?.length || 0), 0);

        this.setState({
            stats: {
                totalLeagues,
                activeLeagues,
                totalTeams,
                totalEvents
            }
        });
    }

    startRealTimeUpdates() {
        this.pauseRealTimeUpdates();
        this.statsUpdateInterval = setInterval(() => {
            if (document.visibilityState === 'visible') {
                this.refreshStats();
            }
        }, 60000);
    }

    pauseRealTimeUpdates() {
        if (this.statsUpdateInterval) {
            clearInterval(this.statsUpdateInterval);
            this.statsUpdateInterval = null;
        }
    }

    resumeRealTimeUpdates() {
        this.startRealTimeUpdates();
        this.refreshStats();
    }

    async refreshStats() {
        try {
            const response = await this.apiRequest('/events/stats');
            if (response.ok) {
                const eventStats = await response.json();
                this.setState({
                    stats: {
                        ...this.state.stats,
                        totalEvents: Number(eventStats.totalEvents ?? this.state.stats.totalEvents)
                    }
                });
            }
        } catch (error) {
            console.warn('Failed to refresh stats:', error);
        }
    }

    async refreshData() {
        await this.loadLeagues(false);
    }

    setFilter(filter) {
        this.setState({
            currentFilter: filter,
            filteredLeagues: this.filterLeagues(this.state.leagues, filter)
        });

        this.updateFilterUI(filter);
    }

    filterLeagues(leagues, filter) {
        const searchQuery = this.state.searchQuery.toLowerCase();

        let filtered = leagues.filter(league => {
            if (searchQuery) {
                const matchesSearch =
                    league.name?.toLowerCase().includes(searchQuery) ||
                    league.country?.toLowerCase().includes(searchQuery) ||
                    league.description?.toLowerCase().includes(searchQuery) ||
                    league.events?.some(event => event.title?.toLowerCase().includes(searchQuery));
                if (!matchesSearch) return false;
            }

            switch (filter) {
                case 'active':
                    return league.status === 'ACTIVE';
                case 'england':
                    return league.country?.toLowerCase() === 'england';
                case 'spain':
                    return league.country?.toLowerCase() === 'spain';
                case 'germany':
                    return league.country?.toLowerCase() === 'germany';
                case 'italy':
                    return league.country?.toLowerCase() === 'italy';
                case 'france':
                    return league.country?.toLowerCase() === 'france';
                default:
                    return true;
            }
        });

        return filtered.sort((a, b) => {
            if (a.status === 'ACTIVE' && b.status !== 'ACTIVE') return -1;
            if (b.status === 'ACTIVE' && a.status !== 'ACTIVE') return 1;

            const aTeams = parseInt(a.totalTeams) || 0;
            const bTeams = parseInt(b.totalTeams) || 0;
            if (aTeams !== bTeams) return bTeams - aTeams;

            return a.name?.localeCompare(b.name) || 0;
        });
    }

    updateFilterUI(activeFilter) {
        const filterConfig = {
            'all': 'all-filter',
            'active': 'active-filter',
            'england': 'england-filter',
            'spain': 'spain-filter',
            'germany': 'germany-filter',
            'italy': 'italy-filter',
            'france': 'france-filter'
        };

        Object.entries(filterConfig).forEach(([filter, elementId]) => {
            const element = this.elements[elementId];
            if (element) {
                element.className = filter === activeFilter
                    ? 'px-4 py-2 bg-gradient-to-r from-blue-600 to-blue-800 text-white rounded-full text-sm font-medium transition-all duration-300 shadow-md hover:shadow-lg'
                    : 'px-4 py-2 bg-gray-100 text-gray-700 hover:bg-gray-200 rounded-full text-sm font-medium transition-all duration-300';
            }
        });
    }

    setViewMode(mode) {
        this.setState({ currentView: mode });

        const grid = this.elements['leagues-grid'];
        if (!grid) return;

        if (mode === 'grid') {
            grid.className = 'grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6 transition-all duration-500';
            this.updateViewButton('grid-view', true);
            this.updateViewButton('list-view', false);
        } else {
            grid.className = 'space-y-4 transition-all duration-500';
            this.updateViewButton('grid-view', false);
            this.updateViewButton('list-view', true);
        }
    }

    updateViewButton(buttonId, isActive) {
        const button = this.elements[buttonId];
        if (button) {
            button.className = isActive
                ? 'px-4 py-2 bg-gradient-to-r from-blue-600 to-blue-800 text-white rounded-full text-sm font-medium transition-all duration-300 shadow-md'
                : 'px-4 py-2 bg-gray-100 text-gray-700 hover:bg-gray-200 rounded-full text-sm font-medium transition-all duration-300';
        }
    }

    async performSearch() {
        const query = this.elements['search-input']?.value?.trim() || '';

        this.setState({
            searchQuery: query,
            filteredLeagues: this.filterLeagues(this.state.leagues, this.state.currentFilter)
        });

        if (query) {
            try {
                const response = await this.apiRequest(`/leagues/search?query=${encodeURIComponent(query)}`);
                if (response.ok) {
                    const searchResults = await response.json();
                    const merged = this.mergeLeagues(this.state.leagues, searchResults);
                    this.setState({
                        leagues: merged,
                        filteredLeagues: this.filterLeagues(merged, this.state.currentFilter)
                    });
                }
            } catch (error) {
                console.warn('Server-side search failed:', error);
            }
        }
    }

    mergeLeagues(existing, newLeagues) {
        const existingIds = new Set(existing.map(l => l.id));
        const merged = [...existing];

        newLeagues.forEach(league => {
            if (!existingIds.has(league.id)) {
                merged.push(league);
            }
        });

        return merged;
    }

    renderLeagues(leagues) {
        const grid = this.elements['leagues-grid'];
        if (!grid) return;

        if (leagues.length === 0) {
            this.showEmptyState();
            return;
        }

        this.hideEmptyState();

        const fragment = document.createDocumentFragment();

        leagues.forEach(league => {
            const cardElement = this.createLeagueCardElement(league);
            fragment.appendChild(cardElement);
        });

        grid.innerHTML = '';
        grid.appendChild(fragment);
    }

    createLeagueCardElement(league) {
        const card = document.createElement('div');
        card.className = 'league-card bg-white rounded-2xl shadow-xl overflow-hidden transition-all duration-300 hover:shadow-2xl ';
        card.dataset.leagueId = league.id;

        card.innerHTML = this.createLeagueCardHTML(league);

        const images = card.querySelectorAll('img[data-src]');
        images.forEach(img => {
            this.intersectionObserver.observe(img);
        });

        return card;
    }

    createLeagueCardHTML(league) {
        const rawName = league.name || 'Unknown League';
        const safeName = this.escapeHtml(rawName);
        const safeCountry = this.escapeHtml(league.country || 'Unknown');
        const safeDescription = this.escapeHtml(league.description || 'No description available');
        const totalTeams = parseInt(league.totalTeams, 10) || 0;
        const foundedYear = parseInt(league.foundedYear, 10) || 'N/A';
        const seasonStart = this.escapeHtml(league.seasonStart || 'TBD');
        const seasonEnd = this.escapeHtml(league.seasonEnd || 'TBD');
        const status = league.status === 'ACTIVE' ? 'ACTIVE' : 'INACTIVE';
        const eventCount = league.events?.length || 0;

        const logoUrl = league.logoUrl || this.generateLogoSvg(rawName);
        const bannerUrl = league.bannerUrl || this.generateBannerSvg(rawName);

        return `
            <div class="relative">
                <div class="league-banner h-56 bg-gradient-to-br from-blue-600 to-emerald-800 overflow-hidden">
                    <img src="${bannerUrl}" alt="${safeName} banner" data-league-name="${safeName}" onerror="this.onerror=null;this.src=leaguesManager.generateBannerSvg(this.dataset.leagueName || 'League')" class="w-full h-full object-cover opacity-60 transition-transform duration-500 hover:scale-105" />
                    <div class="absolute inset-0 bg-gradient-to-b from-transparent to-black/70"></div>
                    <div class="absolute bottom-4 left-4 right-4">
                        <div class="flex items-center space-x-4">
                            <div class="w-14 h-14 bg-white/90 rounded-xl flex items-center justify-center shadow-lg transform hover:scale-110 transition-transform duration-300">
                                <img data-src="${logoUrl}" data-league-name="${safeName}" alt="${safeName} logo" class="w-10 h-10 object-contain" src="data:image/svg+xml,%3Csvg xmlns=%22http://www.w3.org/2000/svg%22 viewBox=%220 0 24 24%22%3E%3Cpath d=%22M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z%22 fill=%22%23d1d5db%22/%3E%3C/svg%3E" onerror="this.onerror=null;this.src=leaguesManager.generateLogoSvg(this.dataset.leagueName || 'League')">
                            </div>
                            <div class="min-w-0 flex-1">
                                <h3 class="text-2xl font-bold text-white drop-shadow-lg truncate">${safeName}</h3>
                                <p class="text-blue-100 text-sm drop-shadow truncate">${safeCountry}</p>
                            </div>
                        </div>
                    </div>
                    <div class="absolute top-4 right-4">
                        <span class="px-3 py-1 rounded-full text-xs font-medium ${status === 'ACTIVE' ? 'bg-green-500/80 text-white animate-pulse' : 'bg-gray-500/80 text-white'} backdrop-blur-sm">${status}</span>
                    </div>
                </div>
            </div>
            <div class="p-6">
                <p class="text-gray-600 text-sm line-clamp-2 mb-4">${safeDescription}</p>
                <div class="grid grid-cols-3 gap-3 mb-6">
                    <div class="text-center p-3 bg-blue-50 rounded-xl">
                        <div class="text-xl font-bold text-blue-600">${totalTeams.toLocaleString()}</div>
                        <div class="text-xs text-gray-500">Teams</div>
                    </div>
                    <div class="text-center p-3 bg-green-50 rounded-xl">
                        <div class="text-xl font-bold text-green-600">${eventCount.toLocaleString()}</div>
                        <div class="text-xs text-gray-500">Events</div>
                    </div>
                    <div class="text-center p-3 bg-emerald-50 rounded-xl">
                        <div class="text-xl font-bold text-emerald-600">${foundedYear}</div>
                        <div class="text-xs text-gray-500">Founded</div>
                    </div>
                </div>
                <div class="space-y-3 mb-6">
                    <div class="flex justify-between text-sm">
                        <span class="text-gray-600 font-medium">Season:</span>
                        <span class="font-medium text-gray-800">${seasonStart} - ${seasonEnd}</span>
                    </div>
                </div>
                <div class="flex space-x-3">
                    <button onclick="leaguesManager.viewLeagueDetails(${Number(league.id)})" class="flex-1 bg-gradient-to-r from-blue-600 to-blue-800 hover:from-blue-700 hover:to-blue-900 text-white px-4 py-3 rounded-xl font-medium transition-all duration-300 transform hover:scale-105 shadow-md hover:shadow-lg focus:outline-none focus:ring-2 focus:ring-blue-500 focus:ring-offset-2">
                        <span class="flex items-center justify-center">
                            <svg class="w-4 h-4 mr-2" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15 12a3 3 0 11-6 0 3 3 0 016 0z"></path>
                                <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M2.458 12C3.732 7.943 7.523 5 12 5c4.478 0 8.268 2.943 9.542 7-1.274 4.057-5.064 7-9.542 7-4.477 0-8.268-2.943-9.542-7z"></path>
                            </svg>
                            Details
                        </span>
                    </button>
                    <button onclick="leaguesManager.viewLeagueEvents(${Number(league.id)})" class="px-4 py-3 bg-white border-2 border-blue-600 text-blue-600 hover:bg-blue-50 rounded-xl font-medium transition-all duration-300 focus:outline-none focus:ring-2 focus:ring-blue-500 focus:ring-offset-2">
                        <span class="flex items-center justify-center">
                            <svg class="w-4 h-4 mr-2" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M8 7V3m8 4V3m-9 8h10M5 21h14a2 2 0 002-2V7a2 2 0 00-2-2H5a2 2 0 00-2 2v12a2 2 0 002 2z"></path>
                            </svg>
                            Events
                        </span>
                    </button>
                </div>
            </div>
        `;
    }

    async viewLeagueDetails(leagueId) {
        if (!leagueId) {
            this.setState({ error: 'Invalid league ID' });
            return;
        }

        try {
            const buttons = document.querySelectorAll(`[data-league-id="${leagueId}"] button`);
            buttons.forEach(btn => {
                btn.disabled = true;
                btn.classList.add('loading');
            });

            const [leagueResponse, eventCountResponse, leagueEventsResponse] = await Promise.allSettled([
                this.apiRequest(`/leagues/${encodeURIComponent(leagueId)}`),
                this.apiRequest(`/leagues/${encodeURIComponent(leagueId)}/events/count`),
                this.apiRequest(`/events/league/${encodeURIComponent(leagueId)}`)
            ]);

            if (leagueResponse.status === 'rejected' || !leagueResponse.value.ok) {
                throw new Error('Failed to fetch league details');
            }

            const league = await leagueResponse.value.json();

            let allLeagueEvents = [];
            if (leagueEventsResponse.status === 'fulfilled' && leagueEventsResponse.value.ok) {
                allLeagueEvents = await leagueEventsResponse.value.json();
            }

            let eventCount = allLeagueEvents.length;
            if (eventCountResponse.status === 'fulfilled' && eventCountResponse.value.ok) {
                const eventCountData = await eventCountResponse.value.json();
                eventCount = eventCountData.eventCount ?? eventCount;
            }

            const recentEvents = Array.isArray(allLeagueEvents) ? allLeagueEvents.slice(0, 5) : [];

            this.createLeagueModal(league, eventCount, recentEvents);

            buttons.forEach(btn => {
                btn.disabled = false;
                btn.classList.remove('loading');
            });

        } catch (error) {
            console.error('Error fetching league details:', error);
            this.setState({ error: `Failed to load league details: ${error.message}` });

            const buttons = document.querySelectorAll(`[data-league-id="${leagueId}"] button`);
            buttons.forEach(btn => {
                btn.disabled = false;
                btn.classList.remove('loading');
            });
        }
    }

    viewLeagueEvents(leagueId) {
        if (!leagueId) {
            this.setState({ error: 'Invalid league ID' });
            return;
        }
        window.location.href = `events.html?league=${encodeURIComponent(leagueId)}`;
    }

    createLeagueModal(league, eventCount, recentEvents = []) {
        const rawName = league.name || 'Unknown League';
        const safeName = this.escapeHtml(rawName);
        const safeCountry = this.escapeHtml(league.country || 'Unknown');
        const safeDescription = this.escapeHtml(league.description || 'No description available');
        const safeSeasonStart = this.escapeHtml(league.seasonStart || 'TBD');
        const safeSeasonEnd = this.escapeHtml(league.seasonEnd || 'TBD');
        const safeStatus = this.escapeHtml(league.status || 'INACTIVE');
        const foundedYear = parseInt(league.foundedYear, 10) || 'N/A';
        const logoUrl = league.logoUrl || this.generateLogoSvg(rawName);
        const bannerUrl = league.bannerUrl || this.generateBannerSvg(rawName);

        const recentEventsHTML = recentEvents.length > 0
            ? recentEvents.map(event => `
                <div class="flex justify-between items-center py-3 px-4 bg-gray-50 rounded-lg mb-2 hover:bg-gray-100 transition-all duration-200">
                    <div>
                        <div class="font-medium text-sm text-gray-800">${this.escapeHtml(event.title || 'Untitled Event')}</div>
                        <div class="text-xs text-gray-500">${this.formatDate(event.eventDate)}</div>
                    </div>
                    <span class="px-3 py-1 rounded-full text-xs font-medium ${event.status === 'UPCOMING' || event.status === 'ACTIVE' ? 'bg-blue-100 text-blue-800' :
                    event.status === 'LIVE' ? 'bg-red-100 text-red-800 animate-pulse' :
                        'bg-gray-100 text-gray-800'
                }">
                        ${this.escapeHtml(event.status || 'SCHEDULED')}
                    </span>
                </div>
            `).join('')
            : '<div class="text-gray-500 text-sm text-center py-4 bg-gray-50 rounded-lg">No recent events</div>';

        const modalHTML = `
            <div class="fixed inset-0 bg-black/60 flex items-center justify-center z-50 p-4 modal-backdrop" style="animation: fadeIn 0.3s ease-out;">
                <div class="bg-white rounded-2xl max-w-5xl w-full max-h-[90vh] overflow-y-auto shadow-2xl" style="animation: slideUp 0.3s ease-out;">
                    <div class="relative">
                        <div class="league-banner h-72 bg-gradient-to-br from-blue-600 to-emerald-800 overflow-hidden">
                            <img src="${bannerUrl}" alt="${safeName} banner" data-league-name="${safeName}" onerror="this.onerror=null;this.src=leaguesManager.generateBannerSvg(this.dataset.leagueName || 'League')" class="w-full h-full object-cover opacity-70 transition-transform duration-500 hover:scale-105" />
                            <div class="absolute inset-0 bg-gradient-to-b from-transparent to-black/80"></div>
                            <div class="absolute bottom-6 left-6 right-6">
                                <div class="flex items-center space-x-4">
                                    <div class="w-20 h-20 bg-white/90 rounded-xl flex items-center justify-center shadow-lg transform hover:scale-110 transition-transform duration-300">
                                        <img src="${logoUrl}" alt="${safeName} logo" data-league-name="${safeName}" class="w-14 h-14 object-contain" onerror="this.onerror=null;this.src=leaguesManager.generateLogoSvg(this.dataset.leagueName || 'League')">
                                    </div>
                                    <div class="min-w-0 flex-1">
                                        <h2 class="text-3xl font-bold text-white drop-shadow-lg truncate">${safeName}</h2>
                                        <p class="text-blue-100 text-lg drop-shadow truncate">${safeCountry}</p>
                                    </div>
                                </div>
                            </div>
                            <button onclick="leaguesManager.closeModal()" class="absolute top-4 right-4 text-white hover:text-gray-200 p-2 rounded-full bg-black/30 hover:bg-black/50 transition-all focus:outline-none focus:ring-2 focus:ring-white focus:ring-offset-2 focus:ring-offset-transparent">
                                <svg class="w-6 h-6" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                    <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M6 18L18 6M6 6l12 12"></path>
                                </svg>
                            </button>
                        </div>
                    </div>
                    <div class="p-6">
                        <div class="grid grid-cols-1 lg:grid-cols-3 gap-6 mb-6">
                            <div class="lg:col-span-2">
                                <h3 class="text-xl font-semibold mb-4 flex items-center text-gray-800">
                                    <svg class="w-5 h-5 mr-2 text-blue-600" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                        <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M13 16h-1v-4h-1m1-4h.01M21 12a9 9 0 11-18 0 9 9 0 0118 0z"></path>
                                    </svg>
                                    League Information
                                </h3>
                                <div class="grid grid-cols-1 md:grid-cols-2 gap-4 mb-6">
                                    <div class="bg-blue-50 p-4 rounded-xl">
                                        <div class="text-2xl font-bold text-blue-600">${foundedYear}</div>
                                        <div class="text-sm text-gray-600">Founded</div>
                                    </div>
                                    <div class="bg-green-50 p-4 rounded-xl">
                                        <div class="text-2xl font-bold text-green-600">${(league.totalTeams || 0).toLocaleString()}</div>
                                        <div class="text-sm text-gray-600">Total Teams</div>
                                    </div>
                                    <div class="bg-emerald-50 p-4 rounded-xl">
                                        <div class="text-2xl font-bold text-emerald-600" id="modal-event-count">${eventCount.toLocaleString()}</div>
                                        <div class="text-sm text-gray-600">Total Events</div>
                                    </div>
                                    <div class="bg-gray-50 p-4 rounded-xl">
                                        <div class="flex items-center">
                                            <span class="px-3 py-1 rounded-full text-sm font-medium ${league.status === 'ACTIVE' ? 'bg-green-100 text-green-800 animate-pulse' : 'bg-gray-100 text-gray-800'}">
                                                ${safeStatus}
                                            </span>
                                        </div>
                                        <div class="text-sm text-gray-600 mt-1">Status</div>
                                    </div>
                                </div>
                                <div class="space-y-3">
                                    <div class="flex justify-between items-center py-2 border-b border-gray-200">
                                        <span class="text-gray-600 font-medium">Season Duration:</span>
                                        <span class="font-medium text-gray-800">${safeSeasonStart} - ${safeSeasonEnd}</span>
                                    </div>
                                    <div class="pt-2">
                                        <span class="text-gray-600 font-medium">Description:</span>
                                        <p class="text-gray-700 leading-relaxed mt-2">${safeDescription}</p>
                                    </div>
                                </div>
                            </div>
                            <div>
                                <h3 class="text-xl font-semibold mb-4 flex items-center text-gray-800">
                                    <svg class="w-5 h-5 mr-2 text-blue-600" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                        <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M8 7V3m8 4V3m-9 8h10M5 21h14a2 2 0 002-2V7a2 2 0 00-2-2H5a2 2 0 00-2 2v12a2 2 0 002 2z"></path>
                                    </svg>
                                    Recent Events
                                </h3>
                                <div class="bg-white rounded-xl p-4 max-h-80 overflow-y-auto shadow-inner">
                                    ${recentEventsHTML}
                                </div>
                            </div>
                        </div>
                        <div class="flex space-x-3 pt-4 border-t border-gray-200">
                            <button onclick="leaguesManager.viewLeagueEvents(${Number(league.id)})" class="flex-1 bg-gradient-to-r from-blue-600 to-blue-800 hover:from-blue-700 hover:to-blue-900 text-white px-6 py-3 rounded-xl font-medium transition-all duration-300 transform hover:scale-105 shadow-md hover:shadow-lg focus:outline-none focus:ring-2 focus:ring-blue-500 focus:ring-offset-2">
                                <span class="flex items-center justify-center">
                                    <svg class="w-5 h-5 mr-2" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                        <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M8 7V3m8 4V3m-9 8h10M5 21h14a2 2 0 002-2V7a2 2 0 00-2-2H5a2 2 0 00-2 2v12a2 2 0 002 2z"></path>
                                    </svg>
                                    View All Events
                                </span>
                            </button>
                            <button onclick="leaguesManager.closeModal()" class="px-6 py-3 border-2 border-gray-300 text-gray-700 hover:bg-gray-50 rounded-xl font-medium transition-all duration-300 focus:outline-none focus:ring-2 focus:ring-gray-500 focus:ring-offset-2">
                                Close
                            </button>
                        </div>
                    </div>
                </div>
            </div>
        `;

        document.body.insertAdjacentHTML('beforeend', modalHTML);

        const modals = document.querySelectorAll('.modal-backdrop');
        const modal = modals[modals.length - 1];
        if (modal) {
            this.setupModalFocusTrap(modal);
        }
    }

    setupModalFocusTrap(modal) {
        const focusableElements = modal.querySelectorAll(
            'button, [href], input, select, textarea, [tabindex]:not([tabindex="-1"])'
        );
        const firstFocusable = focusableElements[0];
        const lastFocusable = focusableElements[focusableElements.length - 1];

        if (firstFocusable) firstFocusable.focus();

        modal.addEventListener('keydown', (e) => {
            if (e.key === 'Tab' && focusableElements.length > 0) {
                if (e.shiftKey) {
                    if (document.activeElement === firstFocusable) {
                        lastFocusable.focus();
                        e.preventDefault();
                    }
                } else {
                    if (document.activeElement === lastFocusable) {
                        firstFocusable.focus();
                        e.preventDefault();
                    }
                }
            }
        });
    }

    closeModal() {
        const modals = document.querySelectorAll('.modal-backdrop');
        const modal = modals[modals.length - 1];
        if (modal) {
            modal.style.animation = 'fadeOut 0.3s ease-out forwards';
            setTimeout(() => {
                modal.remove();
            }, 300);
        }
    }

    updateStatsDisplay(stats) {
        const elements = {
            'total-leagues': stats.totalLeagues,
            'active-leagues': stats.activeLeagues,
            'total-teams': stats.totalTeams,
            'total-events': stats.totalEvents
        };

        Object.entries(elements).forEach(([elementId, value]) => {
            const element = this.elements[elementId];
            if (element && element.textContent !== value.toLocaleString()) {
                element.style.transform = 'scale(1.1)';
                element.style.color = '#3B82F6';
                element.textContent = value.toLocaleString();

                setTimeout(() => {
                    element.style.transform = 'scale(1)';
                    element.style.color = '';
                }, 300);
            }
        });
    }

    toggleLoading(isLoading) {
        const loadingState = this.elements['loading-state'];
        const grid = this.elements['leagues-grid'];

        if (isLoading) {
            loadingState?.classList.remove('hidden');
            grid?.classList.add('hidden');
        } else {
            loadingState?.classList.add('hidden');
            grid?.classList.remove('hidden');
        }
    }

    showError(message) {
        if (!message) return;

        const errorState = this.elements['error-state'];
        if (errorState) {
            const errorElement = errorState.querySelector('.text-red-600');
            if (errorElement) errorElement.textContent = message;
            errorState.classList.remove('hidden');
        }

        setTimeout(() => {
            if (errorState) {
                errorState.classList.add('hidden');
            }
        }, 5000);
    }

    showEmptyState() {
        const emptyState = this.elements['empty-state'];
        const grid = this.elements['leagues-grid'];

        emptyState?.classList.remove('hidden');
        grid?.classList.add('hidden');
    }

    hideEmptyState() {
        const emptyState = this.elements['empty-state'];
        const grid = this.elements['leagues-grid'];

        emptyState?.classList.add('hidden');
        grid?.classList.remove('hidden');
    }

    async apiRequest(endpoint, options = {}, retryCount = 0) {
        const MAX_RETRIES = 3;
        const url = `${this.API_BASE_URL}${endpoint}`;
        const defaultOptions = {
            headers: this.getDefaultHeaders(),
            credentials: 'same-origin',
            ...options
        };

        const response = await fetch(url, defaultOptions);

        if (response.status === 429 && retryCount < MAX_RETRIES) {
            const retryAfterSec = Math.max(1, Math.min(30, parseInt(response.headers.get('Retry-After') || '5', 10) || 5));
            await this.delay(retryAfterSec * 1000);
            return this.apiRequest(endpoint, options, retryCount + 1);
        }

        return response;
    }

    getDefaultHeaders() {
        return {
            'Accept': 'application/json',
            'Content-Type': 'application/json',
            'X-Requested-With': 'XMLHttpRequest'
        };
    }

    setCache(key, data) {
        this.cache.set(key, {
            data,
            timestamp: Date.now()
        });
    }

    getFromCache(key) {
        const cached = this.cache.get(key);
        if (cached && (Date.now() - cached.timestamp) < this.cacheTimeout) {
            return cached.data;
        }
        this.cache.delete(key);
        return null;
    }

    debounce(func, delay) {
        let timeoutId;
        return (...args) => {
            clearTimeout(timeoutId);
            timeoutId = setTimeout(() => func.apply(this, args), delay);
        };
    }

    delay(ms) {
        return new Promise(resolve => setTimeout(resolve, ms));
    }

    formatDate(dateString) {
        try {
            const date = new Date(dateString);
            if (isNaN(date.getTime())) return dateString || 'TBD';
            return date.toLocaleDateString('en-US', {
                month: 'short',
                day: 'numeric',
                year: 'numeric',
                hour: '2-digit',
                minute: '2-digit'
            });
        } catch {
            return dateString || 'TBD';
        }
    }

    escapeHtml(text) {
        const div = document.createElement('div');
        div.textContent = text == null ? '' : String(text);
        return div.innerHTML;
    }

    generateLogoSvg(name) {
        const safeInput = String(name || 'L');
        const initial = encodeURIComponent(safeInput.charAt(0).toUpperCase());
        const colors = ['%233B82F6', '%2310B981', '%23F59E0B', '%23EF4444', '%230e9f57', '%2306B6D4'];
        const color = colors[safeInput.length % colors.length];

        return `data:image/svg+xml,%3Csvg xmlns=%22http://www.w3.org/2000/svg%22 viewBox=%220 0 80 80%22%3E%3Cdefs%3E%3ClinearGradient id=%22grad%22 x1=%220%25%22 y1=%220%25%22 x2=%22100%25%22 y2=%22100%25%22%3E%3Cstop offset=%220%25%22 style=%22stop-color:${color};stop-opacity:1%22 /%3E%3Cstop offset=%22100%25%22 style=%22stop-color:${color};stop-opacity:0.8%22 /%3E%3C/linearGradient%3E%3C/defs%3E%3Ccircle cx=%2240%22 cy=%2240%22 r=%2235%22 fill=%22url(%23grad)%22/%3E%3Ctext x=%2250%25%22 y=%2250%25%22 text-anchor=%22middle%22 dy=%22.3em%22 fill=%22white%22 font-size=%2228%22 font-family=%22Arial, sans-serif%22 font-weight=%22bold%22%3E${initial}%3C/text%3E%3C/svg%3E`;
    }

    generateBannerSvg(name) {
        const safeInput = String(name || 'League');
        const colors = ['%231E40AF', '%23059669', '%23D97706', '%23DC2626', '%230e9f57', '%230891B2'];
        const color1 = colors[safeInput.length % colors.length];
        const color2 = colors[(safeInput.length + 1) % colors.length];

        return `data:image/svg+xml,%3Csvg xmlns=%22http://www.w3.org/2000/svg%22 viewBox=%220 0 800 300%22%3E%3Cdefs%3E%3ClinearGradient id=%22bgGrad%22 x1=%220%25%22 y1=%220%25%22 x2=%22100%25%22 y2=%22100%25%22%3E%3Cstop offset=%220%25%22 style=%22stop-color:${color1};stop-opacity:1%22 /%3E%3Cstop offset=%22100%25%22 style=%22stop-color:${color2};stop-opacity:1%22 /%3E%3C/linearGradient%3E%3C/defs%3E%3Crect width=%22800%22 height=%22300%22 fill=%22url(%23bgGrad)%22/%3E%3Ctext x=%2250%25%22 y=%2250%25%22 text-anchor=%22middle%22 dy=%22.3em%22 fill=%22white%22 font-size=%2236%22 font-family=%22Arial, sans-serif%22 font-weight=%22bold%22 opacity=%220.8%22%3E${encodeURIComponent(safeInput)}%3C/text%3E%3C/svg%3E`;
    }

    destroy() {
        this.pauseRealTimeUpdates();

        if (this.intersectionObserver) {
            this.intersectionObserver.disconnect();
        }

        this.cache.clear();
        clearTimeout(this.searchTimeout);
    }
}

// Enhanced CSS (unchanged from previous, included for completeness)
const advancedStyles = document.createElement('style');
advancedStyles.textContent = `
    .line-clamp-2 {
        display: -webkit-box;
        -webkit-line-clamp: 2;
        -webkit-box-orient: vertical;
        overflow: hidden;
    }
    .line-clamp-3 {
        display: -webkit-box;
        -webkit-line-clamp: 3;
        -webkit-box-orient: vertical;
        overflow: hidden;
    }
    
    .league-card {
        transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
        will-change: transform, box-shadow;
        background: linear-gradient(145deg, #ffffff, #f8fafc);
    }
    
    .league-card:hover {
        transform: translateY(-6px);
        box-shadow: 0 20px 40px -10px rgba(0, 0, 0, 0.15);
    }
    
    .loading {
        position: relative;
        pointer-events: none;
    }
    
    .loading::after {
        content: '';
        position: absolute;
        inset: 0;
        background: rgba(255, 255, 255, 0.9);
        display: flex;
        align-items: center;
        justify-content: center;
        border-radius: inherit;
    }
    
    .loading::before {
        content: '';
        position: absolute;
        top: 50%;
        left: 50%;
        width: 24px;
        height: 24px;
        margin: -12px 0 0 -12px;
        border: 3px solid #3B82F6;
        border-top: 3px solid transparent;
        border-radius: 50%;
        animation: spin 0.8s linear infinite;
        z-index: 1;
    }
    
    @keyframes spin {
        0% { transform: rotate(0deg); }
        100% { transform: rotate(360deg); }
    }
    
    @keyframes fadeIn {
        from {
            opacity: 0;
            transform: scale(0.95);
        }
        to {
            opacity: 1;
            transform: scale(1);
        }
    }
    
    @keyframes fadeOut {
        from {
            opacity: 1;
            transform: scale(1);
        }
        to {
            opacity: 0;
            transform: scale(0.95);
        }
    }
    
    @keyframes slideUp {
        from {
            opacity: 0;
            transform: translateY(30px);
        }
        to {
            opacity: 1;
            transform: translateY(0);
        }
    }
    
    .modal-backdrop {
        backdrop-filter: blur(6px);
    }
    
    .league-banner {
        background-blend-mode: multiply;
        transition: all 0.5s ease;
    }
    
    html {
        scroll-behavior: smooth;
    }
    
    .modal-backdrop ::-webkit-scrollbar {
        width: 10px;
    }
    
    .modal-backdrop ::-webkit-scrollbar-track {
        background: #f1f5f9;
        border-radius: 5px;
    }
    
    .modal-backdrop ::-webkit-scrollbar-thumb {
        background: #3B82F6;
        border-radius: 5px;
    }
    
    .modal-backdrop ::-webkit-scrollbar-thumb:hover {
        background: #2563EB;
    }
    
    .animate-pulse {
        animation: pulse 1.5s cubic-bezier(0.4, 0, 0.6, 1) infinite;
    }
    
    @keyframes pulse {
        0%, 100% { opacity: 1; transform: scale(1); }
        50% { opacity: 0.8; transform: scale(1.03); }
    }
    
    .league-card, .modal-backdrop .bg-white {
        border: 1px solid rgba(0, 0, 0, 0.05);
        backdrop-filter: blur(10px);
    }
    
    button {
        position: relative;
        overflow: hidden;
    }
    
    button::after {
        content: '';
        position: absolute;
        top: 50%;
        left: 50%;
        width: 0;
        height: 0;
        background: rgba(255, 255, 255, 0.2);
        border-radius: 50%;
        transform: translate(-50%, -50%);
        transition: width 0.4s ease, height 0.4s ease;
    }
    
    button:hover::after {
        width: 200%;
        height: 200%;
    }
    
    #total-leagues, #active-leagues, #total-teams, #total-events {
        transition: transform 0.3s ease, color 0.3s ease;
    }
    
    #search-input:focus {
        box-shadow: 0 0 0 3px rgba(59, 130, 246, 0.3);
        transition: all 0.2s ease;
    }
    
    [id$="-filter"] {
        transition: all 0.3s ease;
        position: relative;
    }
    
    [id$="-filter"]:hover {
        transform: translateY(-2px);
        box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.1);
    }
`;
document.head.appendChild(advancedStyles);

// Initialize the application
let leaguesManager;
document.addEventListener('DOMContentLoaded', function () {
    updateNavigation();
    leaguesManager = new FootballLeaguesManager();
    window.leaguesManager = leaguesManager;
});

function searchLeagues() {
    if (leaguesManager) {
        leaguesManager.performSearch();
    }
}

function loadLeagues() {
    if (!leaguesManager) return;
    if (leaguesManager.elements['search-input']) {
        leaguesManager.elements['search-input'].value = '';
    }
    leaguesManager.setState({ searchQuery: '', currentFilter: 'all' });
    leaguesManager.updateFilterUI('all');
    leaguesManager.loadLeagues(false);
}

// Cleanup on page unload
window.addEventListener('beforeunload', function () {
    if (leaguesManager) {
        leaguesManager.destroy();
    }
});

// Export for global access
window.FootballLeaguesManager = FootballLeaguesManager;
window.searchLeagues = searchLeagues;
window.loadLeagues = loadLeagues;