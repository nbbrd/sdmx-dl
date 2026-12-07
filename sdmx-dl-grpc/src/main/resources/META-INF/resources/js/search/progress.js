// ========================================================================
// SDMX-DL SEARCH: STEP 1, PROGRESS, SOURCE STATUS AND FAILURES
// ========================================================================

/**
 * Explain a failure of a source in plain words
 * @param {Object} failure - Failure with reason and message
 * @returns {string} - Explanation
 */
function failureLabelOf(failure) {
    switch (failure.reason) {
        case 'UPSTREAM_TIMEOUT':
            return 'did not answer in time';
        case 'UPSTREAM_UNREACHABLE':
            return 'is unreachable, it may be down';
        case 'UPSTREAM_HTTP_ERROR':
            return 'answered with an error';
        case 'RESOURCE_NOT_FOUND':
            return 'has no such resource';
        default:
            return 'could not be searched';
    }
}

/**
 * Render placeholders of result cards while searching
 * @returns {string} - HTML
 */
function skeletonResults() {
    return Array.from({ length: 3 }, () => `
        <div class="card skeleton" aria-hidden="true">
            <div class="card-body py-3 placeholder-glow">
                <div class="d-flex align-items-start gap-3">
                    <span class="placeholder rounded flex-none" style="width: 40px; height: 40px"></span>
                    <div class="flex-grow-1">
                        <span class="placeholder col-6"></span>
                        <span class="placeholder placeholder-sm col-10 mt-2"></span>
                        <span class="placeholder placeholder-sm col-8"></span>
                    </div>
                </div>
            </div>
        </div>`).join('');
}

function startProgress() {
    const search = state.search;
    clearInterval(search.ticker);
    search.ticker = setInterval(tickProgress, 250);
    renderSearchStatus();
}

function stopProgress() {
    const search = state.search;
    clearInterval(search.ticker);
    search.busy = false;
    search.controller = null;
}

/**
 * Move the progress bar and the countdown towards the search timeout, which bounds the waiting time
 */
function tickProgress() {
    const search = state.search;
    const bar = byId('search-progress-bar');
    const time = byId('search-progress-time');
    if (!bar || !time) return;
    const elapsed = performance.now() - search.started;
    bar.style.width = Math.min(100, elapsed / SEARCH_TIMEOUT_MS * 100).toFixed(1) + '%';
    time.textContent = `${Math.max(0, Math.ceil((SEARCH_TIMEOUT_MS - elapsed) / 1000))} s left`;
}

/**
 * Render the progress of the search, or the offer to show the results of the slow sources
 */
function renderSearchStatus() {
    const search = state.search;
    const plural = count => count === 1 ? '' : 's';
    let html = '';
    if (search.busy) {
        const pending = search.pending;
        const label = pending.length
            ? `${pending.length} slow source${plural(pending.length)} (${pending.map(escapeHtml).join(', ')}) still searching, results will be added when ${pending.length === 1 ? 'it answers' : 'they answer'}`
            : (search.scope ? `Searching ${escapeHtml(search.scope.replace(/,/g, ', '))}…` : 'Searching all sources…');
        html = `
            <div class="search-progress card card-body py-2 mb-2 small">
                <div class="d-flex align-items-center gap-2">
                    <span class="spinner-border spinner-border-sm text-primary flex-none" aria-hidden="true"></span>
                    <span class="flex-grow-1">${label}</span>
                    <span id="search-progress-time" class="text-secondary text-nowrap"></span>
                    <button type="button" class="btn btn-sm btn-outline-secondary py-0" onclick="stopSearch()">${icon('stop-circle')} Stop</button>
                </div>
                <div class="progress mt-2" role="progressbar" aria-label="Search time"><div id="search-progress-bar" class="progress-bar"></div></div>
            </div>`;
    } else if (search.update) {
        const update = search.update;
        html = `
            <div class="alert alert-info py-2 small d-flex align-items-center gap-2 fade-in">
                ${icon('plus-circle')}
                <span class="flex-grow-1">${formatCount(update.added)} more dataset${plural(update.added)} from ${update.answered.map(escapeHtml).join(', ') || 'slow sources'}</span>
                <button type="button" class="btn btn-sm btn-primary py-0" onclick="applySearchUpdate()">Show</button>
            </div>`;
    }
    byId('search-status').innerHTML = html;
    tickProgress();
}

function renderFailures() {
    const search = state.search;
    const pending = search.pending;
    const failures = search.failures.filter(failure => failure.database || !pending.includes(failure.source));
    const sources = [...new Set(failures.map(failure => failure.source))];
    const retry = list => search.busy ? '' : `<button type="button" class="btn btn-sm btn-outline-warning py-0 ms-2 retry-btn" onclick="event.stopPropagation(); event.preventDefault(); retrySources(${escapeHtml(JSON.stringify(list))})">${icon('arrow-clockwise')} Retry</button>`;
    byId('failures').innerHTML = failures.length ? `
        <details class="alert alert-warning py-2 small"${failures.length === 1 ? ' open' : ''}>
            <summary>${icon('exclamation-triangle')} ${sources.length === 1 ? `${escapeHtml(sources[0])} ${failureLabelOf(failures[0])}` : `${sources.length} sources could not be searched`}${retry(sources)}</summary>
            <ul class="mb-0 mt-2">${failures.map(failure => `<li><b>${escapeHtml(failure.source)}</b>${failure.database ? ' / ' + escapeHtml(failure.database) : ''} ${failureLabelOf(failure)}${sources.length > 1 ? retry([failure.source]) : ''}<div class="text-body-secondary">${escapeHtml(failure.message || failure.reason)}</div></li>`).join('')}</ul>
        </details>` : '';
}
