const API_BASE = '/sdmx-dl/v2';

// ========================================================================
// UTILITY FUNCTIONS
// ========================================================================

/**
 * Escape HTML special characters to prevent XSS, in both text and attribute values
 * @param {string} text - Text to escape
 * @returns {string} - Escaped text
 */
function escapeHtml(text) {
    if (text === undefined || text === null) return '';
    return String(text)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

/**
 * Encode a value as a JavaScript string literal usable in an inline event handler attribute,
 * e.g. onclick="doSomething(${jsArg(value)})"
 * @param {string} value - Value to encode
 * @returns {string} - Escaped string literal
 */
function jsArg(value) {
    return escapeHtml(JSON.stringify(value === undefined || value === null ? '' : String(value)));
}

// ========================================================================
// UI HELPERS
// ========================================================================

/**
 * Build the HTML of a Bootstrap icon
 * @param {string} name - Icon name without the 'bi-' prefix (e.g. 'search')
 * @param {string} extraClass - Optional additional CSS classes
 * @returns {string} - HTML of the icon
 */
function icon(name, extraClass = '') {
    return `<i class="bi bi-${escapeHtml(name)}${extraClass ? ' ' + escapeHtml(extraClass) : ''}" aria-hidden="true"></i>`;
}

/**
 * Build the HTML of an error message
 * @param {string} message - Error message (escaped)
 * @returns {string} - HTML of the message
 */
function errorMessage(message) {
    return `<div class="alert alert-danger my-3" role="alert">${icon('exclamation-circle')} Error: ${escapeHtml(message)}</div>`;
}

/**
 * Build the HTML of a neutral placeholder message (no data, loading, ...)
 * @param {string} message - Message (escaped)
 * @returns {string} - HTML of the message
 */
function placeholderMessage(message) {
    return `<div class="placeholder-message">${escapeHtml(message)}</div>`;
}

/**
 * Build the HTML of a loading indicator
 * @param {string} message - Message (escaped)
 * @returns {string} - HTML of the indicator
 */
function loadingMessage(message = 'Loading...') {
    return `<div class="placeholder-message"><span class="spinner-border spinner-border-sm me-2" aria-hidden="true"></span><span role="status">${escapeHtml(message)}</span></div>`;
}

/**
 * Show a short notification at the bottom of the page
 * @param {string} message - Message to display
 * @param {string} variant - 'success', 'danger', 'warning' or 'info'
 */
function notify(message, variant = 'success') {
    const container = document.getElementById('toast-container');
    if (!container || typeof bootstrap === 'undefined') {
        console.log(message);
        return;
    }
    const icons = { success: 'check-circle', danger: 'exclamation-circle', warning: 'exclamation-triangle', info: 'info-circle' };
    const toast = document.createElement('div');
    toast.className = `toast align-items-center text-bg-${variant} border-0`;
    toast.setAttribute('role', variant === 'danger' ? 'alert' : 'status');
    toast.setAttribute('aria-live', 'polite');
    toast.innerHTML = `<div class="d-flex"><div class="toast-body">${icon(icons[variant] || 'info-circle')} ${escapeHtml(message)}</div>`
        + `<button type="button" class="btn-close${variant === 'warning' ? '' : ' btn-close-white'} me-2 m-auto" data-bs-dismiss="toast" aria-label="Close"></button></div>`;
    container.appendChild(toast);
    toast.addEventListener('hidden.bs.toast', () => toast.remove());
    bootstrap.Toast.getOrCreateInstance(toast, { delay: variant === 'danger' ? 6000 : 2500 }).show();
}

/**
 * Briefly highlight a tab button, e.g. after sending it some values
 * @param {string} tabName - Name of the tab
 */
function flashTab(tabName) {
    const tab = document.querySelector(`.tab[data-tab="${tabName}"]`);
    if (!tab) return;
    tab.classList.remove('tab-flash');
    void tab.offsetWidth;
    tab.classList.add('tab-flash');
    setTimeout(() => tab.classList.remove('tab-flash'), 1000);
}

/**
 * Close the Bootstrap dropdown containing the given element, if any
 * @param {Element|string} elementOrId - Element (or its id) inside or wrapping the dropdown
 */
function closeDropdown(elementOrId) {
    const element = typeof elementOrId === 'string' ? document.getElementById(elementOrId) : elementOrId;
    if (!element || typeof bootstrap === 'undefined') return;
    const toggle = element.querySelector('[data-bs-toggle="dropdown"]')
        || element.closest('.dropdown, .dropup')?.querySelector('[data-bs-toggle="dropdown"]');
    if (toggle) {
        bootstrap.Dropdown.getOrCreateInstance(toggle).hide();
    }
}

let plotlyPromise = null;

/**
 * Load the bundled Plotly library on first use
 * @returns {Promise<Object>} - The Plotly global object
 */
function loadPlotly() {
    if (typeof Plotly !== 'undefined') {
        return Promise.resolve(Plotly);
    }
    if (!plotlyPromise) {
        plotlyPromise = new Promise((resolve, reject) => {
            const script = document.createElement('script');
            script.src = '/webjars/plotly.js-dist-min/plotly.min.js';
            script.onload = () => resolve(Plotly);
            script.onerror = () => {
                plotlyPromise = null;
                reject(new Error('Failed to load the charting library'));
            };
            document.head.appendChild(script);
        });
    }
    return plotlyPromise;
}

/**
 * Plotly layout and config matching the current color theme
 * @returns {Object} - { layout, config } to merge into chart options
 */
function plotlyTheme() {
    const style = getComputedStyle(document.documentElement);
    const text = style.getPropertyValue('--bs-body-color').trim() || '#1a1a1a';
    const grid = style.getPropertyValue('--bs-border-color').trim() || '#dee2e6';
    const muted = style.getPropertyValue('--bs-secondary-color').trim() || '#6c757d';
    const primary = style.getPropertyValue('--bs-primary').trim() || '#004495';
    const dark = document.documentElement.getAttribute('data-bs-theme') === 'dark';
    const colorway = dark
        ? ['#5b9bd5', '#ec5f95', '#a3c76a', '#f2cd5c', '#62bdf3', '#a8c7e8', '#b39ddb', '#f4a26b']
        : ['#004495', '#db2269', '#89af44', '#ecbd29', '#29a3ee', '#002d5a', '#7b5ea7', '#e8743b'];
    return {
        layout: {
            colorway,
            paper_bgcolor: 'rgba(0,0,0,0)',
            plot_bgcolor: 'rgba(0,0,0,0)',
            font: { family: 'system-ui, -apple-system, "Segoe UI", Roboto, sans-serif', color: text },
            xaxis: { gridcolor: grid, linecolor: grid, zerolinecolor: grid },
            yaxis: { gridcolor: grid, linecolor: grid, zerolinecolor: grid },
            modebar: { bgcolor: 'rgba(0,0,0,0)', color: muted, activecolor: primary }
        },
        config: {
            responsive: true,
            displaylogo: false,
            showSendToCloud: false
        }
    };
}

/**
 * Apply the current color theme to all rendered Plotly charts
 */
function restylePlotlyCharts() {
    if (typeof Plotly === 'undefined') return;
    const { layout } = plotlyTheme();
    document.querySelectorAll('.js-plotly-plot').forEach(chart => {
        Plotly.relayout(chart, {
            colorway: layout.colorway,
            'font.color': layout.font.color,
            'xaxis.gridcolor': layout.xaxis.gridcolor,
            'xaxis.linecolor': layout.xaxis.linecolor,
            'xaxis.zerolinecolor': layout.xaxis.zerolinecolor,
            'yaxis.gridcolor': layout.yaxis.gridcolor,
            'yaxis.linecolor': layout.yaxis.linecolor,
            'yaxis.zerolinecolor': layout.yaxis.zerolinecolor,
            'modebar.color': layout.modebar.color,
            'modebar.activecolor': layout.modebar.activecolor
        });
    });
}

document.addEventListener('themechange', restylePlotlyCharts);

// ========================================================================
// VIEW CONTROL FUNCTIONS
// ========================================================================

/**
 * Show URL parameters help modal
 */
function showUrlParamsHelp() {
    const modal = document.getElementById('url-params-modal');
    if (modal && typeof bootstrap !== 'undefined') {
        closeDropdown('view-menu');
        bootstrap.Modal.getOrCreateInstance(modal).show();
    }
}

/**
 * Close URL parameters help modal
 */
function closeUrlParamsHelp() {
    const modal = document.getElementById('url-params-modal');
    if (modal && typeof bootstrap !== 'undefined') {
        bootstrap.Modal.getOrCreateInstance(modal).hide();
    }
}

/**
 * Toggle header visibility
 */
function toggleHeader() {
    const container = document.querySelector('.container');
    const button = document.getElementById('toggle-header-btn');
    const url = new URL(window.location);

    if (container.classList.contains('hide-header')) {
        // Show header
        container.classList.remove('hide-header');
        button.classList.remove('active');
        url.searchParams.delete('hideHeader');
    } else {
        // Hide header
        container.classList.add('hide-header');
        button.classList.add('active');
        url.searchParams.set('hideHeader', 'true');
    }

    // Update URL without page reload
    window.history.pushState({}, '', url);
}

/**
 * Toggle other tabs visibility
 */
function toggleOtherTabs() {
    const tabsContainer = document.querySelector('.tabs');
    const button = document.getElementById('toggle-tabs-btn');
    const url = new URL(window.location);

    if (tabsContainer.classList.contains('hide-others')) {
        // Show all tabs
        tabsContainer.classList.remove('hide-others');
        button.classList.remove('active');
        url.searchParams.delete('hideOtherTabs');
    } else {
        // Hide other tabs
        tabsContainer.classList.add('hide-others');
        button.classList.add('active');
        url.searchParams.set('hideOtherTabs', 'true');
    }

    // Update URL without page reload
    window.history.pushState({}, '', url);
}

/**
 * Initialize button states based on current URL parameters
 */
function initializeViewControls() {
    const urlParams = new URLSearchParams(window.location.search);
    const hideHeader = urlParams.get('hideHeader') === 'true';
    const hideOtherTabs = urlParams.get('hideOtherTabs') === 'true';

    const headerBtn = document.getElementById('toggle-header-btn');
    const tabsBtn = document.getElementById('toggle-tabs-btn');

    if (hideHeader && headerBtn) {
        headerBtn.classList.add('active');
    }

    if (hideOtherTabs && tabsBtn) {
        tabsBtn.classList.add('active');
    }
}

/**
 * Build an absolute REST v2 URL from path segments and query parameters
 * @param {Array<string>} segments - Path segments (encoded individually)
 * @param {Object} params - Query parameters; empty values are skipped, arrays are repeated
 * @param {string} suffix - Optional raw suffix appended to the last segment (e.g. ':script')
 * @returns {string} - Absolute URL
 */
function apiUrl(segments, params = {}, suffix = '') {
    const path = segments.map(segment => encodeURIComponent(segment)).join('/');
    const url = new URL(`${API_BASE}/${path}${suffix}`, window.location.origin);
    Object.entries(params).forEach(([name, value]) => {
        (Array.isArray(value) ? value : [value]).forEach(item => {
            if (item !== undefined && item !== null && String(item).trim() !== '') {
                url.searchParams.append(name, String(item).trim());
            }
        });
    });
    return url.href;
}

/**
 * Build the icon of a source, served by the local server (bundled or declared by the source, SDMX logo otherwise)
 * @param {string} id - Source id
 * @param {number} size - Size in CSS pixels; the 2x variant is requested for high-density screens
 * @param {string} className - Optional CSS classes
 * @returns {string} - HTML of the image, hidden if it cannot be loaded
 */
function sourceIcon(id, size, className = '') {
    const url1x = apiUrl([id, 'icon'], { size });
    const url2x = apiUrl([id, 'icon'], { size: size * 2 });
    return `<img src="${escapeHtml(url1x)}" srcset="${escapeHtml(url1x)} 1x, ${escapeHtml(url2x)} 2x" alt="" width="${size}" height="${size}" loading="lazy" class="${escapeHtml(className)}" onerror="this.style.display='none'">`;
}

/**
 * GET a REST v2 URL and parse its JSON response, turning errors into exceptions
 * @param {string} url - Absolute URL built with apiUrl
 * @param {Object} options - { signal: optional AbortSignal to cancel the request }
 * @returns {Promise<Object>} - Response JSON
 */
async function getJSON(url, options = {}) {
    const response = await fetch(url, { headers: { 'Accept': 'application/json' }, signal: options.signal });

    if (!response.ok) {
        // errors are problem details (RFC 9457)
        const problem = await response.json().catch(() => ({}));
        throw new Error(problem.detail || problem.title || `HTTP ${response.status}: ${response.statusText}`);
    }

    return response.json();
}

/**
 * Get the items of a REST v2 list response; empty lists are omitted from the JSON
 * @param {Object} result - List response with 'items' and 'total'
 * @returns {Array} - Items, possibly empty
 */
function itemsOf(result) {
    return (result && result.items) || [];
}

let exportFormatsPromise = null;

/**
 * Load the data export formats of the server, once
 * @returns {Promise<Array>} - Formats made of 'format', 'mediaType', 'fileExtension' and 'properties'; empty on error
 */
function loadExportFormats() {
    if (!exportFormatsPromise) {
        exportFormatsPromise = getJSON(apiUrl(['export', 'formats']))
            .then(itemsOf)
            .catch(error => {
                console.error('Failed to load export formats:', error);
                return [];
            });
    }
    return exportFormatsPromise;
}

/**
 * Build the URL exporting a data set in a format
 * @param {string} source - Source id
 * @param {string} flow - Flow reference
 * @param {Object} query - Data query parameters (key, database, start, end, firstN, lastN, detail, ...)
 * @param {string} format - Export format id
 * @returns {string} - Absolute URL
 */
function exportDataUrl(source, flow, query, format) {
    return apiUrl([source, flow], { ...query, format }, '/data:export');
}

/**
 * Download a file served by the REST API, notifying errors instead of saving them
 * @param {string} url - Absolute URL
 * @returns {Promise<void>}
 */
async function downloadFromApi(url) {
    try {
        const response = await fetch(url);
        if (!response.ok) {
            const problem = await response.json().catch(() => ({}));
            throw new Error(problem.detail || problem.title || `HTTP ${response.status}: ${response.statusText}`);
        }
        const match = /filename="?([^";]+)"?/.exec(response.headers.get('Content-Disposition') || '');
        const href = URL.createObjectURL(await response.blob());
        const link = document.createElement('a');
        link.href = href;
        link.download = match ? match[1] : '';
        document.body.appendChild(link);
        link.click();
        link.remove();
        setTimeout(() => URL.revokeObjectURL(href), 0);
    } catch (error) {
        notify('Download failed: ' + error.message, 'danger');
    }
}

/**
 * Render the dropdown items of the export formats
 * @param {Array} formats - Export formats
 * @param {string} onclickTemplate - JS call receiving the format id as argument, e.g. 'downloadDataExport'
 * @returns {string} - HTML of the items
 */
function exportFormatItems(formats, onclickTemplate) {
    return formats.map(format => {
        const id = escapeHtml(format.format);
        const extension = format.fileExtension ? ` <span class="text-body-secondary small">.${escapeHtml(format.fileExtension)}</span>` : '';
        const description = format.description ? `<div class="small text-body-secondary text-wrap" style="max-width: 20rem">${escapeHtml(format.description)}</div>` : '';
        return `<li><a class="dropdown-item export-item d-flex gap-2" href="#" data-format="${id}" title="${escapeHtml(format.mediaType || '')}"`
            + ` onclick="event.preventDefault(); ${onclickTemplate}(${jsArg(format.format)})">${icon('file-earmark-arrow-down')}<span><span class="fw-medium">${id.toUpperCase()}</span>${extension}${description}</span></a></li>`;
    }).join('');
}

/**
 * Convert the code items of a REST v2 codes response to a map
 * @param {Object} result - Response with 'items' made of 'id' and optional 'name'
 * @returns {Object} - Map of code id to name (empty name when the code has no label)
 */
function codesOf(result) {
    return Object.fromEntries(itemsOf(result).map(code => [code.id, code.name || '']));
}

/**
 * Copy a shell command that performs the given GET request
 * @param {string} dropdownId - ID of the copy dropdown (closed and used for feedback)
 * @param {string} url - Absolute URL of the request
 * @param {string} shell - 'bash', 'cmd' or 'powershell'
 */
function copyRequestCommand(dropdownId, url, shell) {
    closeDropdown(dropdownId);

    if (!url) {
        notify('No request data available.', 'warning');
        return;
    }

    let command;
    let message;
    switch (shell) {
        case 'bash':
            command = `curl '${url.replace(/'/g, "'\\''")}'`;
            message = 'cURL (bash) copied!';
            break;
        case 'cmd':
            command = `curl "${url}"`;
            message = 'cURL (cmd) copied!';
            break;
        default:
            command = `Invoke-RestMethod -Uri '${url.replace(/'/g, "''")}'`;
            message = 'PowerShell copied!';
    }

    navigator.clipboard.writeText(command).then(() => {
        showCopyFeedback(dropdownId, message);
    }).catch(err => {
        notify('Failed to copy: ' + err, 'danger');
    });
}
