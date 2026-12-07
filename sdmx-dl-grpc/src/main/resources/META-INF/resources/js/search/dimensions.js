// ========================================================================
// SDMX-DL SEARCH: STEP 2, DIMENSIONS AND CODES OF A DATASET
// ========================================================================

/**
 * Count the series of each code of the open dimension, the other dimensions keeping their selection; the counts are
 * only shown when all the series keys fit in one request
 * @param {Object} dataset - Current dataset
 */
async function loadCodeCounts(dataset) {
    const index = dataset.hot;
    if (index === null || !dataset.dimensions) {
        dataset.codeCounts = null;
        return;
    }
    const key = codeCountKey(dataset, index);
    if (dataset.codeCounts && dataset.codeCounts.index === index && dataset.codeCounts.key === key) return;
    const counts = dataset.codeCounts = { index, key, values: null };
    try {
        const result = await getJSON(apiUrl([dataset.source, dataset.flow, 'data'], {
            key,
            database: dataset.database,
            detail: 'SERIES_KEYS_ONLY',
            seriesLimit: CODE_COUNT_SERIES_LIMIT
        }));
        if (state.dataset !== dataset || dataset.codeCounts !== counts || (result.total || 0) > CODE_COUNT_SERIES_LIMIT) return;
        counts.values = new Map();
        (result.data || []).forEach(series => {
            const code = String(series.key || '').split('.')[index];
            counts.values.set(code, (counts.values.get(code) || 0) + 1);
        });
        const list = byId('code-list-' + index);
        if (list && dataset.hot === index) list.innerHTML = renderCodeRows(index);
    } catch (error) {
        console.warn('Cannot count the series of the codes', error);
    }
}

/**
 * Get the key of the current selection where a dimension is a wildcard
 * @param {Object} dataset - Current dataset
 * @param {number} index - Index of the dimension
 * @returns {string} - Key
 */
function codeCountKey(dataset, index) {
    return dataset.selection.map((codes, position) => position === index ? '' : codes.join('+')).join('.');
}

/**
 * Get the number of series of a code of the open dimension
 * @param {number} index - Index of the dimension
 * @param {string} code - Code
 * @returns {number|undefined} - Count, or undefined if unknown
 */
function codeCountOf(index, code) {
    const dataset = state.dataset;
    const counts = dataset.codeCounts;
    return counts && counts.values && counts.index === index && counts.key === codeCountKey(dataset, index)
        ? counts.values.get(code) || 0
        : undefined;
}

/**
 * Render placeholders of dimensions while loading the structure
 * @returns {string} - HTML
 */
function skeletonDimensions() {
    return Array.from({ length: 4 }, (_, index) => `
        <div class="list-group-item px-3 py-2 placeholder-glow skeleton" aria-hidden="true">
            <span class="placeholder col-${[7, 5, 8, 6][index]}"></span>
        </div>`).join('');
}

function renderDimension(dimension, index) {
    const dataset = state.dataset;
    const selected = dataset.selection[index];
    const open = dataset.hot === index;
    const available = dataset.available && dataset.available.get(dimension.id);
    const badge = selected.length
        ? `<span class="ms-auto badge text-bg-primary">${selected.length} selected</span>`
        : `<span class="ms-auto badge text-bg-light border">${available ? formatCount(available.size) + ' available' : 'all'}</span>`;
    const codeCount = Object.keys(dimension.codes).length;
    return `
        <div class="list-group-item p-0" data-dimension="${escapeHtml(dimension.id)}">
            <button class="btn w-100 text-start d-flex align-items-center gap-2 px-3 py-2 dim-toggle" type="button" aria-expanded="${open}" onclick="toggleDimension(${index})">
                ${icon(open ? 'chevron-down' : 'chevron-right', 'small')}<span class="text-truncate" title="${escapeHtml(dimension.id)}">${escapeHtml(dimension.name)}</span>${badge}
            </button>
            ${open ? `<div class="px-3 pb-2 fade-in">
                ${codeCount > 8 ? `<input class="form-control form-control-sm mb-1 code-filter" placeholder="Search ${escapeHtml(dimension.name.toLowerCase())}…" value="${escapeHtml(dataset.codeFilters[index] || '')}" oninput="filterCodes(${index}, this.value)" aria-label="Search codes">` : ''}
                ${codeCount === 0 ? `<input class="form-control form-control-sm mb-1" placeholder="Type a code and press Enter" onkeydown="if (event.key === 'Enter' && this.value.trim()) pickCode(${index}, this.value.trim(), true)" aria-label="Code">` : ''}
                <div class="code-list" id="code-list-${index}">${renderCodeRows(index)}</div>
            </div>` : ''}
        </div>`;
}

function renderCodeRows(index) {
    const dataset = state.dataset;
    const dimension = dataset.dimensions[index];
    const selected = dataset.selection[index];
    const available = dataset.available && dataset.available.get(dimension.id);
    const filter = (dataset.codeFilters[index] || '').toLowerCase();
    let codes = Object.entries(dimension.codes);
    selected.filter(code => !(code in dimension.codes)).forEach(code => codes.push([code, '']));
    if (filter) codes = codes.filter(([code, name]) => (code + ' ' + name).toLowerCase().includes(filter));
    if (available) codes.sort((a, b) => (available.has(a[0]) || selected.includes(a[0]) ? 0 : 1) - (available.has(b[0]) || selected.includes(b[0]) ? 0 : 1));

    const rows = codes.slice(0, CODE_RENDER_LIMIT).map(([code, name], position) => {
        const checked = selected.includes(code);
        const usable = checked || !available || available.has(code);
        const count = codeCountOf(index, code);
        const id = `code-${index}-${position}`;
        return `<div class="form-check d-flex">
            <input class="form-check-input me-2" type="checkbox" id="${id}" ${checked ? 'checked' : ''} ${usable ? '' : 'disabled'} onchange="pickCode(${index}, ${jsArg(code)}, this.checked)">
            <label class="form-check-label small flex-grow-1 d-flex gap-2 ${usable ? '' : 'text-secondary'}" for="${id}" title="${usable ? '' : 'No data with the current selection'}"><span><code>${escapeHtml(code)}</code> ${escapeHtml(name)}</span>${count !== undefined ? `<span class="ms-auto text-secondary code-count" title="Series with this code">${formatCount(count)}</span>` : ''}</label>
        </div>`;
    }).join('');
    const more = codes.length > CODE_RENDER_LIMIT ? `<div class="small text-secondary">${formatCount(codes.length - CODE_RENDER_LIMIT)} more, refine the search</div>` : '';
    return rows + more || '<div class="small text-secondary">No code</div>';
}

function renderKeyBar() {
    const dataset = state.dataset;
    byId('keybar').innerHTML = dataset.dimensions.map((dimension, index) => {
        const codes = dataset.selection[index];
        const part = `<span class="key-part ${codes.length ? '' : 'wild'} ${dataset.hot === index ? 'hot' : ''}" title="${escapeHtml(dimension.name)}" onclick="toggleDimension(${index})">${escapeHtml(codes.length ? codes.join('+') : '*')}</span>`;
        return part + (index < dataset.dimensions.length - 1 ? '<span class="text-secondary">.</span>' : '');
    }).join('');
}

function toggleDimension(index) {
    const dataset = state.dataset;
    dataset.hot = dataset.hot === index ? null : index;
    loadCodeCounts(dataset);
    renderDataset();
    if (dataset.hot !== null) {
        const input = document.querySelector(`[data-dimension="${CSS.escape(dataset.dimensions[index].id)}"] .code-filter`);
        if (input) input.focus();
    }
}

function filterCodes(index, text) {
    state.dataset.codeFilters[index] = text;
    byId('code-list-' + index).innerHTML = renderCodeRows(index);
}

/**
 * Select or unselect a code of a dimension, then refresh the dataset
 * @param {number} index - Index of the dimension
 * @param {string} code - Code
 * @param {boolean} on - Select the code if true, unselect it otherwise
 */
function pickCode(index, code, on) {
    const dataset = state.dataset;
    const codes = new Set(dataset.selection[index]);
    if (on) codes.add(code); else codes.delete(code);
    dataset.selection[index] = [...codes];
    renderDataset();
    refreshDataset();
    updateUrl(false);
}

function resetDimensions() {
    const dataset = state.dataset;
    if (!dataset || !dataset.dimensions) return;
    dataset.selection = dataset.dimensions.map(() => []);
    dataset.codeFilters = {};
    renderDataset();
    refreshDataset();
    updateUrl(false);
}

/**
 * Find codes in all the dimensions of the current dataset
 * @param {string} text - Text to find in code ids and labels
 */
function findCodes(text) {
    const dataset = state.dataset;
    const query = text.trim().toLowerCase();
    if (!query || !dataset || !dataset.dimensions) {
        byId('code-hits').innerHTML = '';
        return;
    }
    const hits = [];
    dataset.dimensions.forEach((dimension, index) => Object.entries(dimension.codes).forEach(([code, name]) => {
        if ((code + ' ' + name).toLowerCase().includes(query)) hits.push({ index, dimension, code, name });
    }));
    byId('code-hits').innerHTML = hits.slice(0, 8).map(hit => `
        <a href="#" class="list-group-item list-group-item-action px-1 py-1 small d-flex gap-2" onclick="event.preventDefault(); pickFoundCode(${hit.index}, ${jsArg(hit.code)})">
            <span class="text-truncate">${highlight(hit.name || hit.code, query)}</span>
            <span class="ms-auto text-secondary text-nowrap">${escapeHtml(hit.dimension.name)} · <code>${escapeHtml(hit.code)}</code></span>
        </a>`).join('') || '<div class="small text-secondary px-1">No code found</div>';
}

function pickFoundCode(index, code) {
    state.dataset.hot = index;
    byId('code-find').value = '';
    byId('code-hits').innerHTML = '';
    pickCode(index, code, true);
}
