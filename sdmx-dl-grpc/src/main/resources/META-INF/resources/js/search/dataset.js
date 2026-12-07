// ========================================================================
// SDMX-DL SEARCH: STEP 2, NARROW DOWN A DATASET
// ========================================================================

/**
 * Get the key of the current dataset selection (e.g. 'M.CHF+USD.EUR..')
 * @returns {string} - Key, with empty parts for wildcards
 */
function datasetKey() {
    const dataset = state.dataset;
    return dataset && dataset.selection ? dataset.selection.map(codes => codes.join('+')).join('.') : '';
}

/**
 * Get the dataset reference shown to and copied by the user (e.g. 'ECB/EXR/M.USD.EUR.SP00.A')
 * @param {string} key - Key, or the current one if omitted
 * @returns {string} - Reference
 */
function datasetRefText(key = datasetKey()) {
    const dataset = state.dataset;
    return `${dataset.source}/${flowIdOf(dataset.flow)}${key.replace(/\./g, '') ? '/' + key : ''}`;
}

/**
 * Open a dataset, optionally with a key and a series
 * @param {Object} ref - { source, flow, database, name?, description? }
 * @param {Object} options - { key, series, push }
 */
async function openDataset(ref, options = {}) {
    hideSuggestions();
    const push = options.push !== false;
    const current = state.dataset;
    if (current && current.dimensions && refId(current) === refId(ref)) {
        state.series = null;
        if (options.key !== undefined) applyKey(options.key);
        showView('dataset');
        renderDataset();
        refreshDataset();
        updateUrl(push);
        if (options.series) openSeries(options.series);
        return;
    }

    state.series = null;
    lastSeriesKey = null;
    const dataset = state.dataset = {
        source: ref.source,
        flow: ref.flow,
        database: ref.database || '',
        name: ref.name || '',
        description: ref.description || '',
        dimensions: null,
        attributes: [],
        selection: null,
        available: null,
        availabilityError: null,
        hot: null,
        codeCounts: null,
        codeFilters: {},
        series: [],
        seriesTotal: 0,
        unfilteredTotal: null,
        filter: '',
        grid: false,
        token: 0
    };
    byId('series-filter').value = '';
    byId('code-find').value = '';
    byId('code-hits').innerHTML = '';
    renderDatasetHeader();
    byId('dimensions').innerHTML = skeletonDimensions();
    byId('keybar').innerHTML = '';
    byId('series').innerHTML = skeletonSeriesRows();
    byId('series-grid').innerHTML = '';
    byId('series-footer').textContent = '';
    byId('more-series-btn').classList.add('d-none');
    byId('match-count').textContent = '0';
    byId('total-count').textContent = '…';
    byId('crumb-dataset-text').textContent = flowIdOf(dataset.flow);
    byId('crumb-series-text').textContent = 'Inspect a series';
    showView('dataset');
    updateUrl(push);

    try {
        const meta = await getJSON(apiUrl([dataset.source, dataset.flow, 'meta'], { database: dataset.database }));
        if (state.dataset !== dataset) return;
        const structure = meta.structure || {};
        if (meta.flow) {
            dataset.flow = meta.flow.ref || dataset.flow;
            dataset.name = meta.flow.name || dataset.name;
            dataset.description = meta.flow.description || dataset.description;
        }
        dataset.dimensions = (structure.dimensions || [])
            .slice()
            .sort((a, b) => (a.index || 0) - (b.index || 0))
            .map(dimension => ({
                id: dimension.id,
                name: dimension.name || dimension.id,
                codes: { ...((dimension.codelist && dimension.codelist.codes) || {}) }
            }));
        dataset.attributes = structure.attributes || [];
        dataset.selection = dataset.dimensions.map(() => []);
        applyKey(options.key || '');
        renderDatasetHeader();
        renderDataset();
        refreshDataset();
        updateUrl(false);
        if (options.series) openSeries(options.series);
    } catch (error) {
        if (state.dataset !== dataset) return;
        byId('dimensions').innerHTML = `<div class="p-2">${errorMessage(error.message)}<button type="button" class="btn btn-sm btn-outline-secondary mt-2" onclick="retryDataset()">${icon('arrow-clockwise')} Retry</button></div>`;
        byId('series').innerHTML = `<tr><td colspan="2">${errorMessage('Cannot open this dataset')}</td></tr>`;
    }
}

/**
 * Load again the current dataset after a failure, keeping the requested key and series
 */
function retryDataset() {
    const dataset = state.dataset;
    if (!dataset) return;
    const params = new URLSearchParams(window.location.search);
    state.dataset = null;
    openDataset(dataset, { key: params.get('key') || '', series: params.get('series') || undefined, push: false });
}

/**
 * Select the codes of a key in the current dataset
 * @param {string} key - Key such as 'M.CHF+USD..', where empty and '*' parts are wildcards
 */
function applyKey(key) {
    const dataset = state.dataset;
    const text = String(key || '').trim();
    dataset.selection = dataset.dimensions.map(() => []);
    if (!text || text === 'all') return;
    const parts = text.split('.');
    if (parts.length !== dataset.dimensions.length) {
        notify(`Key ${text} ignored: ${dataset.dimensions.length} dimensions expected`, 'warning');
        return;
    }
    dataset.selection = parts.map(part => part && part !== '*' ? [...new Set(part.split('+').filter(Boolean))] : []);
}

function renderDatasetHeader() {
    const dataset = state.dataset;
    const source = state.sources.find(item => item.id === dataset.source);
    const sourceName = source && source.names ? (source.names.en || Object.values(source.names)[0]) : '';
    byId('dataset-source').innerHTML = sourceIcon(dataset.source, 16, 'source-logo me-1 align-text-bottom')
        + escapeHtml(sourceName ? `${dataset.source} · ${sourceName}` : dataset.source);
    byId('dataset-name').textContent = dataset.name || flowIdOf(dataset.flow);
    byId('dataset-ref').textContent = dataset.flow + (dataset.database ? ` (${dataset.database})` : '');
    byId('dataset-description').textContent = dataset.description && dataset.description !== dataset.name ? toPlainText(dataset.description) : '';
    updateFavoriteButton();
}

/**
 * Strip the markup of a description, as the plainText option of the API does, and decode the entities
 * @param {string} text - Text that may contain HTML
 * @returns {string} - Plain text
 */
function toPlainText(text) {
    const stripped = String(text || '').replace(/<[^>]*>/g, ' ');
    const decoded = new DOMParser().parseFromString(stripped, 'text/html').documentElement.textContent;
    return decoded.replace(/<[^>]*>/g, ' ').replace(/\s+/g, ' ').trim();
}

/**
 * Reload the availability of the codes and the matching series after a change of selection
 */
function refreshDataset() {
    const dataset = state.dataset;
    if (!dataset || !dataset.dimensions) return;
    const token = ++dataset.token;
    loadAvailability(dataset, token);
    loadSeries(dataset, token, false);
    loadCodeCounts(dataset);
}

/**
 * Render placeholders of series rows while loading the series
 * @returns {string} - HTML
 */
function skeletonSeriesRows() {
    return Array.from({ length: 4 }, (_, index) => `
        <tr class="skeleton" aria-hidden="true"><td class="placeholder-glow">
            <span class="placeholder col-${[6, 8, 5, 7][index]}"></span><br><span class="placeholder placeholder-xs col-4"></span>
        </td><td class="d-none d-md-table-cell placeholder-glow"><span class="placeholder placeholder-sm col-8"></span></td></tr>`).join('')
        + '<tr class="visually-hidden"><td colspan="2" role="status">Loading series…</td></tr>';
}

async function loadAvailability(dataset, token) {
    dataset.availabilityLoading = true;
    renderAvailabilityNote();
    try {
        const result = await getJSON(apiUrl([dataset.source, dataset.flow, 'availability'], {
            key: datasetKey(),
            dimension: '*',
            database: dataset.database
        }));
        if (state.dataset !== dataset || token !== dataset.token) return;
        dataset.available = new Map(itemsOf(result).map(item => [item.dimension, new Map((item.codes || []).map(code => [code.id, code.name || '']))]));
        dataset.available.forEach((codes, id) => {
            const dimension = dataset.dimensions.find(item => item.id === id);
            if (dimension) codes.forEach((name, code) => {
                if (!(code in dimension.codes)) dimension.codes[code] = name;
            });
        });
        dataset.availabilityError = null;
    } catch (error) {
        if (state.dataset !== dataset || token !== dataset.token) return;
        dataset.available = null;
        dataset.availabilityError = error.message;
    }
    dataset.availabilityLoading = false;
    renderDataset();
}

async function loadSeries(dataset, token, append) {
    const offset = append ? dataset.series.length : 0;
    if (!append) {
        dataset.seriesLoading = true;
        renderSeriesList();
    }
    byId('more-series-btn').disabled = true;
    try {
        const result = await getJSON(apiUrl([dataset.source, dataset.flow, 'data'], {
            key: datasetKey(),
            database: dataset.database,
            detail: 'NO_DATA',
            seriesOffset: offset || undefined,
            seriesLimit: SERIES_PAGE_SIZE
        }));
        if (state.dataset !== dataset || token !== dataset.token) return;
        const series = (result.data || []).map(item => ({ key: item.key, meta: item.meta || {} }));
        dataset.series = append ? dataset.series.concat(series) : series;
        dataset.seriesTotal = result.total || 0;
        dataset.seriesError = null;
        if (dataset.selection.every(codes => codes.length === 0)) {
            dataset.unfilteredTotal = dataset.seriesTotal;
        } else if (dataset.unfilteredTotal === null) {
            loadUnfilteredTotal(dataset);
        }
    } catch (error) {
        if (state.dataset !== dataset || token !== dataset.token) return;
        if (!append) {
            dataset.series = [];
            dataset.seriesTotal = 0;
        }
        dataset.seriesError = error.message;
    }
    if (!append) dataset.seriesLoading = false;
    byId('more-series-btn').disabled = false;
    renderDataset();
}

async function loadUnfilteredTotal(dataset) {
    dataset.unfilteredTotal = undefined;
    try {
        const result = await getJSON(apiUrl([dataset.source, dataset.flow, 'data'], {
            key: dataset.dimensions.map(() => '').join('.'),
            database: dataset.database,
            detail: 'SERIES_KEYS_ONLY',
            seriesLimit: 1
        }));
        if (state.dataset !== dataset) return;
        dataset.unfilteredTotal = result.total || 0;
        renderDataset();
    } catch (error) {
        console.warn('Cannot count the series of the dataset', error);
    }
}

function loadMoreSeries() {
    const dataset = state.dataset;
    if (dataset) loadSeries(dataset, dataset.token, true);
}

// ------------------------------------------------------------------------
// Rendering
// ------------------------------------------------------------------------

/**
 * Render the dimensions, the key, the counters and the series of the current dataset
 */
function renderDataset() {
    const dataset = state.dataset;
    if (!dataset || !dataset.dimensions) return;
    byId('dimensions').innerHTML = dataset.dimensions.map((dimension, index) => renderDimension(dimension, index)).join('')
        || '<div class="list-group-item small text-secondary">No dimension</div>';
    renderKeyBar();
    renderAvailabilityNote();

    const total = dataset.seriesTotal;
    const unfiltered = dataset.unfilteredTotal;
    byId('match-count').textContent = dataset.seriesLoading ? '…' : formatCount(total);
    byId('total-count').textContent = typeof unfiltered === 'number' ? formatCount(unfiltered) : '…';
    byId('match-bar').style.width = (typeof unfiltered === 'number' && unfiltered > 0 ? Math.max(2, total / unfiltered * 100) : 100) + '%';
    byId('crumb-dataset-text').textContent = `${flowIdOf(dataset.flow)} · ${formatCount(total)} series`;
    byId('keyline').innerHTML = `<code>${escapeHtml(datasetRefText())}</code>`;
    renderSeriesList();
}

function renderAvailabilityNote() {
    const dataset = state.dataset;
    const note = byId('availability-note');
    if (dataset.availabilityLoading) {
        note.innerHTML = `<span class="spinner-border spinner-border-sm" aria-hidden="true"></span> Checking which codes have data…`;
    } else if (dataset.availabilityError) {
        note.innerHTML = `${icon('info-circle')} Availability unknown for this source, all codes are shown. <span class="text-body-tertiary">(${escapeHtml(dataset.availabilityError)})</span>`;
    } else {
        note.textContent = 'Each selection narrows the list — pick codes on the left, or click a part of the key. Codes without data are greyed out.';
    }
}

/**
 * Get the title and subtitle of a series, from its TITLE attribute and the labels of its codes
 * @param {Object} series - Series with key and meta
 * @returns {{title: string, subtitle: string}} - Labels
 */
function seriesLabels(series) {
    const dataset = state.dataset;
    const parts = String(series.key || '').split('.');
    const varying = dataset.dimensions
        .map((dimension, index) => ({ dimension, index }))
        .filter(({ index }) => dataset.selection[index].length !== 1)
        .map(({ dimension, index }) => dimension.codes[parts[index]] || parts[index])
        .filter(Boolean);
    const title = series.meta.TITLE || series.meta.TITLE_COMPL || '';
    return title
        ? { title, subtitle: varying.join(' · ') }
        : { title: varying.join(' — ') || series.key, subtitle: '' };
}

function filteredSeries() {
    const dataset = state.dataset;
    const filter = dataset.filter.toLowerCase();
    if (!filter) return dataset.series;
    return dataset.series.filter(series => {
        const labels = seriesLabels(series);
        return (series.key + ' ' + labels.title + ' ' + labels.subtitle).toLowerCase().includes(filter);
    });
}

function renderSeriesList() {
    const dataset = state.dataset;
    const list = filteredSeries();
    const selectedKey = state.series && state.series.key;
    if (dataset.seriesLoading) {
        byId('series').innerHTML = skeletonSeriesRows();
        byId('series-grid').innerHTML = Array.from({ length: 3 }, () => `<div class="col-sm-6 col-xl-4"><div class="card h-100 skeleton" aria-hidden="true"><div class="card-body p-2 placeholder-glow">
            <span class="placeholder col-8"></span><span class="placeholder placeholder-xs col-5"></span>
        </div></div></div>`).join('');
        byId('series-footer').textContent = '';
        byId('more-series-btn').classList.add('d-none');
        return;
    }
    const empty = dataset.seriesError
        ? `${errorMessage(dataset.seriesError)}<button type="button" class="btn btn-sm btn-outline-secondary mt-2" onclick="event.stopPropagation(); refreshDataset()">${icon('arrow-clockwise')} Retry</button>`
        : `No series match this selection. <a href="#" onclick="event.preventDefault(); resetDimensions()">Reset</a>`;

    byId('series').innerHTML = list.map(series => {
        const labels = seriesLabels(series);
        return `<tr class="series-row ${series.key === selectedKey ? 'selected' : ''}" data-key="${escapeHtml(series.key)}" tabindex="0" onclick="openSeries(${jsArg(series.key)})">
            <td><div class="fw-semibold">${highlight(labels.title, dataset.filter)}</div>${labels.subtitle ? `<div class="small text-secondary">${highlight(labels.subtitle, dataset.filter)}</div>` : ''}</td>
            <td class="d-none d-md-table-cell"><code class="small">${highlight(series.key, dataset.filter)}</code></td>
        </tr>`;
    }).join('') || `<tr><td colspan="2" class="text-center text-secondary py-4">${empty}</td></tr>`;

    byId('series-grid').innerHTML = list.map(series => {
        const labels = seriesLabels(series);
        return `<div class="col-sm-6 col-xl-4"><div class="card result h-100 ${series.key === selectedKey ? 'border-primary' : ''}" tabindex="0" onclick="openSeries(${jsArg(series.key)})"><div class="card-body p-2">
            <div class="fw-semibold small">${highlight(labels.title, dataset.filter)}</div>
            ${labels.subtitle ? `<div class="small text-secondary">${highlight(labels.subtitle, dataset.filter)}</div>` : ''}
            <code class="small text-secondary">${highlight(series.key, dataset.filter)}</code>
        </div></div></div>`;
    }).join('') || `<div class="col-12 text-center text-secondary py-4">${empty}</div>`;

    byId('series-footer').textContent = dataset.filter
        ? `${list.length} of ${dataset.series.length} loaded series match “${dataset.filter}” (${formatCount(dataset.seriesTotal)} in total)`
        : `Showing ${formatCount(dataset.series.length)} of ${formatCount(dataset.seriesTotal)} series`;
    byId('more-series-btn').classList.toggle('d-none', dataset.series.length >= dataset.seriesTotal);
    updateSeriesPosition();
}

// ------------------------------------------------------------------------
// Interactions
// ------------------------------------------------------------------------

function setGridMode(grid) {
    state.dataset.grid = grid;
    byId('list-mode-btn').classList.toggle('active', !grid);
    byId('grid-mode-btn').classList.toggle('active', grid);
    byId('series-table').classList.toggle('d-none', grid);
    byId('series-grid').classList.toggle('d-none', !grid);
}

function copyDatasetKey() {
    if (state.dataset) copyToClipboard(datasetRefText(), 'Key copied to clipboard');
}

function onSeriesFilter(text) {
    state.dataset.filter = text.trim();
    renderSeriesList();
}
