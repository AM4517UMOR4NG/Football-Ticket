// FAQ Page JavaScript

document.addEventListener('DOMContentLoaded', function () {
    // Auth logic for Sign In/Out button
    handleAuthUI();
    // Initialize FAQ functionality
    initializeFAQ();

    // Initialize search functionality
    initializeSearch();

    // Initialize contact buttons
    initializeContactButtons();
});

function handleAuthUI() {
    if (window.FootballTixLayout) {
        window.FootballTixLayout.renderNavbar();
        return;
    }
    const loginLink = document.getElementById('login-link');
    const logoutLink = document.getElementById('logout-link');
    const token = getStoredData('accessToken') || getStoredData('jwtToken');
    if (token) {
        if (loginLink) loginLink.style.display = 'none';
        if (logoutLink) logoutLink.classList.remove('hidden');
    } else {
        if (loginLink) loginLink.style.display = 'inline-block';
        if (logoutLink) logoutLink.classList.add('hidden');
    }
}

function getStoredData(key) {
    try {
        return localStorage.getItem(key);
    } catch (error) {
        console.error('Error accessing localStorage:', error);
        return null;
    }
}

// FAQ Toggle Functionality
function toggleFAQ(button) {
    const faqItem = button?.closest('.faq-item');
    const answer = faqItem?.querySelector('.faq-answer');
    if (!faqItem || !answer) return;

    // Toggle active state
    const isOpening = answer.classList.contains('hidden');
    button.classList.toggle('active', isOpening);
    button.setAttribute('aria-expanded', String(isOpening));

    // Toggle answer visibility
    if (isOpening) {
        answer.classList.remove('hidden');
        answer.classList.add('show');

        // Animate the answer
        setTimeout(() => {
            answer.style.maxHeight = answer.scrollHeight + 'px';
        }, 10);
    } else {
        answer.style.maxHeight = '0px';
        setTimeout(() => {
            answer.classList.add('hidden');
            answer.classList.remove('show');
        }, 300);
    }
}

// Search Functionality
function initializeSearch() {
    const searchInput = document.getElementById('faq-search');
    if (!searchInput) return;

    searchInput.addEventListener('input', function () {
        const searchTerm = this.value.toLowerCase();
        const faqItems = document.querySelectorAll('.faq-item');

        faqItems.forEach(item => {
            const question = (item.querySelector('.faq-question span')?.textContent || item.querySelector('.faq-question')?.textContent || '').toLowerCase();
            const answer = (item.querySelector('.faq-answer')?.textContent || '').toLowerCase();

            if (!searchTerm || question.includes(searchTerm) || answer.includes(searchTerm)) {
                item.style.display = 'block';
                item.style.opacity = '1';
            } else {
                item.style.opacity = '0.3';
                // Hide completely if search term is long enough
                if (searchTerm.length > 2) {
                    item.style.display = 'none';
                }
            }
        });

        // Show/hide categories based on visible items
        updateCategoryVisibility();
    });
}

// Update category visibility based on search results
function updateCategoryVisibility() {
    const categories = document.querySelectorAll('.faq-category');

    categories.forEach(category => {
        const items = Array.from(category.querySelectorAll('.faq-item'));
        const hasVisibleItems = items.some(item =>
            item.style.opacity !== '0.3' && item.style.display !== 'none'
        );

        category.style.display = hasVisibleItems ? 'block' : 'none';
    });
}

// Contact Button Functionality
function initializeContactButtons() {
    // Live Chat Button (valid DOM query instead of non-standard jQuery :contains())
    const liveChatBtn = Array.from(document.querySelectorAll('button')).find(
        btn => btn.textContent && btn.textContent.includes('Start Chat')
    );
    if (liveChatBtn) {
        liveChatBtn.addEventListener('click', function () {
            showNotification('Live chat feature coming soon!', 'info');
        });
    }

    // Email Support Button
    const emailBtn = document.querySelector('a[href^="mailto:"]');
    if (emailBtn) {
        emailBtn.addEventListener('click', function () {
            trackEvent('faq_email_support_click');
        });
    }

    // Phone Support Button
    const phoneBtn = document.querySelector('a[href^="tel:"]');
    if (phoneBtn) {
        phoneBtn.addEventListener('click', function () {
            trackEvent('faq_phone_support_click');
        });
    }
}

// Show notification
function showNotification(message, type = 'info') {
    // Create notification element
    const notification = document.createElement('div');
    notification.className = `fixed top-4 right-4 p-4 rounded-lg shadow-lg z-50 transition-all duration-300 transform translate-x-full`;

    // Set background color based on type
    switch (type) {
        case 'success':
            notification.className += ' bg-green-500 text-white';
            break;
        case 'error':
            notification.className += ' bg-red-500 text-white';
            break;
        case 'warning':
            notification.className += ' bg-yellow-500 text-white';
            break;
        default:
            notification.className += ' bg-blue-500 text-white';
    }

    notification.textContent = message;

    // Add to page
    document.body.appendChild(notification);

    // Animate in
    setTimeout(() => {
        notification.classList.remove('translate-x-full');
    }, 100);

    // Remove after 3 seconds
    setTimeout(() => {
        notification.classList.add('translate-x-full');
        setTimeout(() => {
            notification.remove();
        }, 300);
    }, 3000);
}

// Track events for analytics
function trackEvent(eventName, data = {}) {
    console.log('Event tracked:', eventName, data);

    if (typeof gtag !== 'undefined') {
        gtag('event', eventName, data);
    }

    if (window.analytics) {
        window.analytics.track(eventName, data);
    }
}

// Initialize FAQ with keyboard navigation
function initializeFAQ() {
    const faqItems = document.querySelectorAll('.faq-item');

    faqItems.forEach((item, index) => {
        const button = item.querySelector('.faq-question');
        const answer = item.querySelector('.faq-answer');
        if (!button || !answer) return;

        // Add keyboard navigation
        button.addEventListener('keydown', function (e) {
            if (e.key === 'Enter' || e.key === ' ') {
                e.preventDefault();
                toggleFAQ(this);
            }
        });

        // Add ARIA attributes for accessibility
        const questionId = `faq-question-${index}`;
        const answerId = `faq-answer-${index}`;

        button.id = questionId;
        answer.id = answerId;

        button.setAttribute('aria-expanded', 'false');
        button.setAttribute('aria-controls', answerId);
        answer.setAttribute('aria-labelledby', questionId);
    });
}

// Smooth scroll to section
function scrollToSection(sectionId) {
    const section = document.getElementById(sectionId);
    if (section) {
        section.scrollIntoView({
            behavior: 'smooth',
            block: 'start'
        });
    }
}

// Export functions for global access
window.FAQ = {
    toggleFAQ,
    scrollToSection,
    showNotification,
    trackEvent
};

// Add keyboard shortcuts
document.addEventListener('keydown', function (e) {
    // Ctrl/Cmd + K to focus search
    if ((e.ctrlKey || e.metaKey) && e.key === 'k') {
        e.preventDefault();
        const searchInput = document.getElementById('faq-search');
        if (searchInput) {
            searchInput.focus();
        }
    }

    // Escape to clear search
    if (e.key === 'Escape') {
        const searchInput = document.getElementById('faq-search');
        if (searchInput && searchInput.value) {
            searchInput.value = '';
            searchInput.dispatchEvent(new Event('input'));
        }
    }
});