// ========================================================================
// SDMX-DL SEARCH: NAVIGATION SHORTCUTS AND INITIALIZATION
// ========================================================================

function goSearch() {
    if (state.search.query || state.search.scope) {
        byId('q').value = state.search.query;
        setScope(state.search.scope);
        showView('search');
        updateUrl(true);
    } else {
        goHome();
    }
}

function goDataset() {
    if (!state.dataset) return;
    showView('dataset');
    updateUrl(true);
}

async function loadSources() {
    try {
        state.sources = itemsOf(await getJSON(apiUrl(['sources'])));
    } catch (error) {
        state.sources = [];
        notify('Cannot load the sources: ' + error.message, 'danger');
    }
    renderSources();
}

// ------------------------------------------------------------------------
// Source scope: none (all public sources) or several sources, persisted
// ------------------------------------------------------------------------

let scopeIds = loadStored('scope', []).filter(id => typeof id === 'string' && id);
let scopeAtOpen = '';

/**
 * Get the selected sources
 * @returns {string} - Comma-separated source ids, empty for all public sources
 */
function getScope() {
    return scopeIds.join(',');
}

/**
 * Select some sources, remember them and refresh the selector
 * @param {string|string[]} value - Comma-separated source ids or array, empty for all public sources
 */
function setScope(value) {
    const ids = Array.isArray(value) ? value : String(value || '').split(',');
    scopeIds = [...new Set(ids.map(id => id.trim()).filter(Boolean))];
    saveStored('scope', scopeIds);
    renderScopeMenu();
}

function toggleScopeSource(id, on) {
    setScope(on ? scopeIds.concat(id) : scopeIds.filter(item => item !== id));
}

function allScopeLabel() {
    return state.sources.some(source => !isPublicSource(source.id)) ? 'All public sources' : 'All sources';
}

/**
 * Fill the source selector menu, grouping the non-public sources that are searched on demand only
 */
function renderScopeMenu() {
    const open = state.sources.filter(source => isPublicSource(source.id));
    const restricted = state.sources.filter(source => !isPublicSource(source.id));
    const nameOf = source => (source.names && (source.names.en || Object.values(source.names)[0])) || '';
    const item = source => {
        const lock = !isPublicSource(source.id);
        const title = lock ? nameOf(source) + ' · ' + restrictedTitleOf(source.id) : nameOf(source);
        return `<label class="dropdown-item d-flex align-items-center gap-2 ${lock ? 'restricted' : ''}" title="${escapeHtml(title)}">
            <input class="form-check-input mt-0" type="checkbox" value="${escapeHtml(source.id)}" ${scopeIds.includes(source.id) ? 'checked' : ''} onchange="toggleScopeSource(this.value, this.checked)">
            ${lock ? icon('lock-fill') : ''}<span>${escapeHtml(source.id)}</span><span class="small text-secondary text-truncate">${escapeHtml(nameOf(source))}</span>
        </label>`;
    };
    byId('scope-menu').innerHTML =
        `<button class="dropdown-item d-flex align-items-center gap-2 scope-all" type="button" onclick="setScope('')" title="${restricted.length ? 'Restricted sources are searched only if selected' : ''}">
            ${icon(scopeIds.length ? 'circle' : 'check-circle-fill')}<span>${allScopeLabel()}</span>
        </button><div class="dropdown-divider"></div>`
        + (restricted.length
            ? `<h6 class="dropdown-header">Public</h6>${open.map(item).join('')}`
                + `<h6 class="dropdown-header">Restricted · may ask for credentials</h6>${restricted.map(item).join('')}`
            : open.map(item).join(''));
    const label = scopeIds.length === 0 ? allScopeLabel()
        : scopeIds[0] + (scopeIds.length > 1 ? ` +${scopeIds.length - 1}` : '');
    byId('scope-label').textContent = label;
    updateScopeStyle();
}

/**
 * Fill the source selector and the subtitle
 */
function renderSources() {
    const open = state.sources.filter(source => isPublicSource(source.id));
    const restricted = state.sources.filter(source => !isPublicSource(source.id));
    if (state.sources.length) {
        scopeIds = scopeIds.filter(id => state.sources.some(source => source.id === id));
    }
    renderScopeMenu();
    const count = state.sources.length;
    byId('hero-subtitle').textContent = restricted.length
        ? `One search across ${open.length} public source${open.length === 1 ? '' : 's'} · ${restricted.length} restricted on demand`
        : `One search across ${count} statistical source${count === 1 ? '' : 's'}`;
}

/**
 * Highlight the source selector when a restricted source is selected
 */
function updateScopeStyle() {
    const scope = byId('scope');
    const restricted = scopeIds.filter(id => !isPublicSource(id));
    scope.classList.toggle('scope-restricted', restricted.length > 0);
    scope.title = restricted.length
        ? restricted.map(id => `${id}: ${restrictedTitleOf(id)}`).join('\n')
        : (scopeIds.length ? scopeIds.join(', ') : allScopeLabel());
}

function showHelp() {
    bootstrap.Modal.getOrCreateInstance(byId('help-modal')).show();
}

function initSearchPage() {
    const q = byId('q');
    q.addEventListener('input', showSuggestions);
    q.addEventListener('keydown', onSearchKeyDown);
    q.addEventListener('focus', () => { if (q.value.trim()) showSuggestions(); });
    q.addEventListener('blur', () => setTimeout(hideSuggestions, 150));

    byId('code-find').addEventListener('input', event => findCodes(event.target.value));
    byId('series-filter').addEventListener('input', event => onSeriesFilter(event.target.value));
    byId('range').addEventListener('click', event => {
        const button = event.target.closest('button[data-years]');
        if (button) setRange(Number(button.dataset.years));
    });
    const scopeDropdown = byId('scope-dropdown');
    scopeDropdown.addEventListener('show.bs.dropdown', () => { scopeAtOpen = getScope(); });
    scopeDropdown.addEventListener('hidden.bs.dropdown', () => {
        if (getScope() !== scopeAtOpen) onScopeChange();
    });
    byId('series-tabs').addEventListener('click', event => {
        const link = event.target.closest('[data-tab]');
        if (!link) return;
        event.preventDefault();
        showSeriesTab(link.dataset.tab);
    });

    document.addEventListener('keydown', event => {
        const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(document.activeElement.tagName);
        const modal = document.querySelector('.modal.show');
        if (modal || event.ctrlKey || event.metaKey || event.altKey) return;
        if (event.key === '/' && !typing) {
            event.preventDefault();
            q.focus();
            q.select();
        } else if (event.key === '?' && !typing) {
            event.preventDefault();
            showHelp();
        } else if (event.key === 'Escape' && state.series) {
            closeSeries();
        } else if (state.series && !typing && (event.key === 'f' || event.key === 'F')) {
            event.preventDefault();
            toggleDrawerExpanded();
        } else if (state.series && !typing && (event.key === 'ArrowDown' || event.key === 'ArrowUp')) {
            event.preventDefault();
            stepSeries(event.key === 'ArrowDown' ? 1 : -1);
        } else if ((event.key === 'Enter' || event.key === ' ') && event.target.matches('.result[tabindex], .series-row[tabindex]')) {
            event.preventDefault();
            event.target.click();
        }
    });
    window.addEventListener('popstate', routeFromUrl);
    window.addEventListener('storage', () => {
        updateCompareBadge();
        if (state.view === 'landing') renderHome();
    });

    updateCompareBadge();
    renderHome();
    loadSeriesExportFormats();
}

document.addEventListener('DOMContentLoaded', async () => {
    initSearchPage();
    await loadSources();
    routeFromUrl();
});
