'use strict';

/*
 * Release check: the page (index.html <meta name="sclad-build">) and this script must come from the same release
 * (BUILD here = VERSION in sw.js; BuildVersionTest keeps the three equal). A phone that still shows an older page
 * would break on elements that page does not have, so the app drops its saved copy and reloads once.
 */
const BUILD = 'v18';
(() => {
    const page = document.querySelector('meta[name="sclad-build"]')?.content;
    if (page === BUILD) { sessionStorage.removeItem('sclad.reloadedFor'); return; }
    if (!navigator.onLine || sessionStorage.getItem('sclad.reloadedFor') === BUILD) return;   // offline: keep going
    sessionStorage.setItem('sclad.reloadedFor', BUILD);
    console.warn(`Page ${page ?? 'unknown'} / script ${BUILD} differ — refreshing the app`);
    const clear = async () => {
        for (const r of await navigator.serviceWorker?.getRegistrations?.() ?? []) await r.update().catch(() => {});
        for (const k of await caches.keys()) if (k.startsWith('sclad-shell-')) await caches.delete(k);
    };
    clear().finally(() => location.reload());
    throw new Error('sclad: reloading to the new release');
})();

const API = '/api/v1/tally-reports';
const ROWS = 15;
// tally settings — replaced by /api/v1/settings after sign-in (cached for offline use)
let settings = normaliseSettings(JSON.parse(localStorage.getItem('sclad.settings') || 'null')
    ?? {packageTypes: ['CASE', 'PAL', 'CAGE'], minColumns: 10, maxColumns: 40});

/** Package types are objects {code, name, icon}; older cached settings had plain codes. */
function normaliseSettings(s) {
    s.packageTypes = (s.packageTypes ?? []).map(p => typeof p === 'string' ? {code: p} : p);
    return s;
}
const packageType = code => settings.packageTypes.find(p => p.code === code);
let cols = settings.minColumns;
const REMARK_ROWS = 8;
const YES_NO = ['cleaningDone', 'hazmatLabelsRemoved', 'weighed', 'sorted'];
const TEXT_FIELDS = ['pageNumber', 'pageCount', 'vesselName', 'workManager', 'containerNumber', 'storekeeperName',
    'containerSize', 'customer', 'forkliftOperators', 'seal1', 'seal2', 'workers', 'manifest', 'gush',
    'unloadingDate', 'startTime', 'endTime', 'signature', 'closedByName', 'closedDate'];
const NUMERIC = new Set(['pageNumber', 'pageCount']);

const $ = (sel, root = document) => root.querySelector(sel);
const form = $('#form');
let current = null; // the loaded report (response) or null for a new one

// ---------------------------------------------------------------- tally table (automatic)
function buildLines() {
    const body = $('#linesBody');
    for (let r = 1; r <= ROWS; r++) {
        body.insertAdjacentHTML('beforeend', `
            <tr data-line="${r}">
                <td class="no">${r}</td>
                <td class="type"><select data-f="packageType" data-i18n-aria="packageType"></select></td>
                <td class="marks"><input data-f="marks" data-i18n-aria="marks"></td>
                <td class="add"><button type="button" class="add-load" data-i18n-title="addLoad" tabindex="-1"><span class="msr">add</span></button></td>
                <td class="total">0</td>
                <td class="pal"><input type="number" min="0" inputmode="numeric" data-f="pallets" data-i18n-aria="pallets"></td>
            </tr>`);
    }
    fillPackageTypes();
    setColumns(settings.minColumns);

    body.addEventListener('change', e => {
        if (e.target.dataset.f === 'packageType') recalc();
    });
    body.addEventListener('input', e => {
        const tr = e.target.closest('tr');
        if (e.target.dataset.f === 'pallets') e.target.dataset.manual = e.target.value === '' ? '' : '1';
        rowTouched(tr);
        if (e.target.dataset.c !== undefined) {
            autoStartTime();
            growColumnsIfFull();
        }
        recalc();
    });
    // tap an empty count cell -> it is ready for the count of that load (each load differs: 32, then 34)
    body.addEventListener('click', e => {
        const cell = e.target.closest('input[data-c]');
        if (cell && cell.value === '' && !form.classList.contains('readonly')) {
            rowTouched(cell.closest('tr'));
            autoStartTime();
        }
        const add = e.target.closest('.add-load');
        if (add && !form.classList.contains('readonly')) addLoad(add.closest('tr'));
    });
}

/** The package type's name in the screen language (English / Russian names fall back to the Hebrew one). */
function packageTypeName(p) {
    return (lang === 'en' && p.nameEn) || (lang === 'ru' && p.nameRu) || p.name || '';
}

function fillPackageTypes() {
    document.querySelectorAll('#linesBody select[data-f=packageType]').forEach(sel => {
        const keep = sel.value;
        sel.innerHTML = '<option value=""></option>';
        settings.packageTypes.forEach(p => { const n = packageTypeName(p); sel.add(new Option(n ? `${p.code} · ${n}` : p.code, p.code)); });
        if (keep && !packageType(keep)) sel.add(new Option(keep, keep));     // a type that was deactivated later
        sel.value = keep;
    });
}

/** Re-shapes the table to n count columns, keeping the values already typed. */
function setColumns(n) {
    cols = Math.min(Math.max(n, settings.minColumns), settings.maxColumns);
    const head = $('#countHead');
    head.innerHTML = Array.from({length: cols}, (_, i) => `<th class="c-cnt">${i + 1}</th>`).join('')
        + '<th class="c-add"></th><th class="c-tot" data-i18n="total"></th>';
    $('#countsHeader').colSpan = cols + 2;
    $('#sumLabel').colSpan = 3 + cols + 1;   // lineNo + type + marks, then the count columns and the "+"
    document.querySelectorAll('#linesBody tr').forEach(tr => {
        const r = tr.dataset.line;
        const existing = [...tr.querySelectorAll('[data-c]')].map(i => i.value);
        tr.querySelectorAll('td.cnt').forEach(td => td.remove());
        const anchor = $('td.add', tr);
        for (let i = 0; i < cols; i++) {
            const td = document.createElement('td');
            td.className = 'cnt';
            td.innerHTML = `<input type="number" min="0" inputmode="numeric" placeholder=" " data-c="${i}" aria-label="${r}.${i + 1}">`;
            td.firstChild.value = existing[i] ?? '';
            anchor.before(td);
        }
    });
    applyLanguage($('#linesTable'));
    labelCells();
}

/*
 * Phones show every line as a card (CSS, max-width 640px). The cells keep their place in the table, so the
 * counting code is the same on every screen; these labels name each cell inside the card.
 */
function labelCells() {
    const label = (sel, key) => document.querySelectorAll(sel).forEach(td => { td.dataset.label = t(key); });
    label('#linesBody td.type', 'packageType');
    label('#linesBody td.marks', 'marks');
    label('#linesBody td.pal', 'pallets');
    label('#linesBody td.total', 'total');
    label('#grandTotal', 'totalPackages');
    label('#palletTotal', 'palletsShort');
    label('#remarksBody td.rm-no', 'serial');
    label('#remarksBody td.rm-dmg', 'damageRemarks');
    label('#remarksBody td.rm-qty', 'quantityRemarks');
}

/** Phones: hide the empty lines after the first empty one, so the list is as long as the work done. */
function markSpareLines() {
    const rows = [...document.querySelectorAll('#linesBody tr')];
    const used = tr => isRowFilled(tr) || $('[data-f=packageType]', tr).value !== '';
    let last = -1;
    rows.forEach((tr, i) => { if (used(tr)) last = i; });
    rows.forEach((tr, i) => tr.classList.toggle('spare', i > last + 1));
}

function rowCounts(tr) { return [...tr.querySelectorAll('[data-c]')]; }

/** First input on a row: default package type. */
function rowTouched(tr) {
    const type = $('[data-f=packageType]', tr);
    if (!type.value && settings.packageTypes.length) type.value = settings.packageTypes[0].code;
}

/** "+" : jump to the next empty column of the row, ready for its count to be typed. */
function addLoad(tr) {
    let cell = rowCounts(tr).find(i => i.value === '');
    if (!cell) {
        if (cols >= settings.maxColumns) return;
        setColumns(cols + 1);
        cell = rowCounts(tr).find(i => i.value === '');
    }
    if (!cell) return;
    rowTouched(tr);
    autoStartTime();
    cell.focus();
    cell.select();
}

/** When any row reaches its last column, open one more (up to the configured maximum). */
function growColumnsIfFull() {
    const full = [...document.querySelectorAll('#linesBody tr')].some(tr => rowCounts(tr).at(-1).value !== '');
    if (full && cols < settings.maxColumns) setColumns(cols + 1);
}

function autoStartTime() {
    const st = form.elements.startTime;
    if (!st.value && !form.classList.contains('readonly')) st.value = new Date().toTimeString().slice(0, 5);
}

function addRemarkRow(data = {}) {
    const body = $('#remarksBody');
    const tr = document.createElement('tr');
    tr.innerHTML = `
        <td class="rm-no"><input type="number" min="1" inputmode="numeric" data-f="lineNo" value="${data.lineNo ?? body.children.length + 1}"></td>
        <td class="rm-dmg"><input data-f="damageRemark" maxlength="500"></td>
        <td class="rm-qty"><input data-f="quantityRemark" maxlength="500"></td>
        <td class="row-acts"><button type="button" class="row-cam"><span class="msr">photo_camera</span><span class="cam-badge" hidden></span></button><button type="button" class="row-del" title="${t('deleteRow')}"><span class="msr">close</span></button></td>`;
    $('[data-f=damageRemark]', tr).value = data.damageRemark ?? '';
    $('[data-f=quantityRemark]', tr).value = data.quantityRemark ?? '';
    $('.row-del', tr).onclick = () => tr.remove();
    const cam = $('.row-cam', tr);
    cam.onclick = () => pickPhoto(true, Number($('[data-f=lineNo]', tr).value) || null);
    cam.title = t('photoForLine', $('[data-f=lineNo]', tr).value);
    $('[data-f=lineNo]', tr).addEventListener('input', () => { cam.title = t('photoForLine', $('[data-f=lineNo]', tr).value); renderPhotos(); });
    body.appendChild(tr);
    labelCells();
    markSpareRemarks();
    return tr;
}

/** Phones: like the lines, show the remarks with text plus one empty remark (and any opened with "add row"). */
function markSpareRemarks() {
    const empty = tr => !$('[data-f=damageRemark]', tr).value.trim() && !$('[data-f=quantityRemark]', tr).value.trim();
    let shownEmpty = false;
    document.querySelectorAll('#remarksBody tr').forEach(tr => {
        const spare = empty(tr) && !tr.classList.contains('keep') && shownEmpty;
        if (empty(tr) && !tr.classList.contains('keep')) shownEmpty = true;
        tr.classList.toggle('spare', spare);
    });
}

function buildYesNo() {
    document.querySelectorAll('.yesno').forEach(el => {
        const n = el.dataset.name;
        el.insertAdjacentHTML('beforeend', `
            <div class="segmented">
                <input type="radio" name="${n}" id="${n}Y" value="true"><label for="${n}Y" data-i18n="yes"></label>
                <input type="radio" name="${n}" id="${n}N" value="false"><label for="${n}N" data-i18n="no"></label>
            </div>`);
    });
}

// ---------------------------------------------------------------- totals
/** "4 × 15 + 12" — equal loads in a row grouped, so the worker sees how the total was reached. */
function totalFormula(values) {
    const parts = [];
    values.forEach(v => {
        const last = parts.at(-1);
        if (last && last.v === v) last.n++; else parts.push({v, n: 1});
    });
    return parts.map(p => p.n > 1 ? `${p.n} × ${p.v}` : String(p.v)).join(' + ');
}

/** Line total (and its formula on phones); flashes when it changes after a tap, an add or a typed number. */
function showLineTotal(tr, sum) {
    const td = $('.total', tr);
    const values = rowCounts(tr).filter(i => i.value !== '').map(i => Number(i.value) || 0);
    const formula = values.length > 1 ? totalFormula(values) + ' =' : '';
    if (td.dataset.sum === String(sum) && td.dataset.formula === formula) return;
    const changed = td.dataset.sum !== undefined && td.dataset.sum !== String(sum);
    td.dataset.sum = sum;
    td.dataset.formula = formula;
    td.innerHTML = '<span class="tot-calc" dir="ltr"></span><b class="tot-v"></b>';
    $('.tot-calc', td).textContent = formula;
    $('.tot-v', td).textContent = sum;
    if (changed) flash(td);
}

function flash(el) {
    el.classList.remove('flash');
    void el.offsetWidth;                      // restart the animation
    el.classList.add('flash');
}

function recalc() {
    let grand = 0, pallets = 0, loads = 0;
    document.querySelectorAll('#linesBody tr').forEach(tr => {
        let sum = 0, rowLoads = 0;
        rowCounts(tr).forEach(i => { if (i.value !== '') { sum += Number(i.value) || 0; rowLoads++; } });
        showLineTotal(tr, sum);
        // pallets / cages = one per load, unless typed by hand
        const pal = $('[data-f=pallets]', tr);
        if (!pal.dataset.manual) pal.value = rowLoads ? rowLoads : '';
        pal.classList.toggle('auto', !pal.dataset.manual && rowLoads > 0);
        grand += sum;
        loads += rowLoads;
        pallets += Number(pal.value) || 0;
        tr.classList.toggle('filled', isRowFilled(tr));
    });
    if ($('#grandTotal').textContent !== String(grand)) { flash($('#barTotal')); }
    $('#grandTotal').textContent = grand;
    $('#barTotalV').textContent = grand.toLocaleString();
    $('#barLoadsV').textContent = loads;
    $('#palletTotal').textContent = pallets;
    $('#loadsChip').textContent = `${loads} ${t('loads')}`;
    $('#kpiTotal').textContent = grand.toLocaleString();
    $('#kpiLoads').textContent = loads;
    $('#kpiPallets').textContent = pallets;
    $('#kpiLines').textContent = [...document.querySelectorAll('#linesBody tr')].filter(isRowFilled).length;
    markSpareLines();
    renderHero();
    renderSheet();
}

/** Summary header: container number, direction and shipment details, updated as the clerk types. */
function renderHero() {
    const el = form.elements;
    const exp = el.direction.value === 'EXPORT';
    $('#heroDir').textContent = exp ? 'north_east' : 'south_west';
    $('#hero').classList.toggle('export', exp);
    $('#heroTitle').textContent = el.containerNumber.value.trim() || t('newReport');
    $('#heroSub').textContent = [t(exp ? 'export' : 'import'), el.vesselName.value, el.customer.value,
        el.containerSize.value, el.unloadingDate.value].map(v => (v ?? '').trim()).filter(Boolean).join(' · ');
}
form.addEventListener('input', renderHero);
form.addEventListener('change', renderHero);
document.addEventListener('languagechange', renderHero);
document.addEventListener('languagechange', labelCells);
document.addEventListener('languagechange', () => fillPackageTypes());

/** A row counts only when marks or a count is entered (defaults alone don't make a line). */
function isRowFilled(tr) {
    return $('[data-f=marks]', tr).value.trim() !== '' || rowCounts(tr).some(i => i.value !== '');
}

// ---------------------------------------------------------------- form <-> JSON
function readForm() {
    const fd = new FormData(form);
    const body = {direction: fd.get('direction')};
    TEXT_FIELDS.forEach(f => {
        const v = (fd.get(f) ?? '').toString().trim();
        body[f] = v === '' ? null : (NUMERIC.has(f) ? Number(v) : v);
    });
    YES_NO.forEach(f => body[f] = fd.get(f) === null ? null : fd.get(f) === 'true');

    body.lines = [...document.querySelectorAll('#linesBody tr')].filter(isRowFilled).map(tr => ({
        lineNo: Number(tr.dataset.line),
        packageType: $('[data-f=packageType]', tr).value || null,
        marks: $('[data-f=marks]', tr).value || null,
        counts: rowCounts(tr).map(i => i.value === '' ? null : Number(i.value)),
        pallets: $('[data-f=pallets]', tr).value === '' ? null : Number($('[data-f=pallets]', tr).value)
    }));
    body.remarks = [...document.querySelectorAll('#remarksBody tr')]
        .map(tr => ({
            lineNo: Number($('[data-f=lineNo]', tr).value) || 1,
            damageRemark: $('[data-f=damageRemark]', tr).value || null,
            quantityRemark: $('[data-f=quantityRemark]', tr).value || null
        }))
        .filter(r => r.damageRemark || r.quantityRemark);
    return body;
}

/** r = the server report (or null for a new one); data = what to show (a device copy may differ from r). */
function fillForm(r, content = r) {
    form.reset();
    localId = null;                         // outbox.js: openLocal() sets it again after filling
    document.querySelectorAll('.field.invalid').forEach(f => f.classList.remove('invalid'));
    const data = content ?? {direction: 'IMPORT', unloadingDate: today(), pageNumber: 1, pageCount: 1,
        storekeeperName: me?.fullName ?? null};
    form.elements.direction.value = data.direction;
    TEXT_FIELDS.forEach(f => form.elements[f].value = data[f] == null ? '' : String(data[f]).slice(0, f.endsWith('Time') ? 5 : undefined));
    YES_NO.forEach(f => { if (data[f] != null) form.elements[f].value = String(data[f]); });

    const lines = data.lines ?? [];
    const widest = Math.max(0, ...lines.map(l => (l.counts ?? []).length));
    setColumns(Math.max(settings.minColumns, widest + 1));
    document.querySelectorAll('#linesBody tr').forEach(tr => {
        tr.querySelectorAll('input, select').forEach(i => i.value = '');
        delete $('[data-f=pallets]', tr).dataset.manual;
    });
    lines.forEach(l => {
        const tr = $(`#linesBody tr[data-line="${l.lineNo}"]`);
        if (!tr) return;
        const type = $('[data-f=packageType]', tr);
        if (l.packageType && ![...type.options].some(o => o.value === l.packageType)) {
            type.insertAdjacentHTML('beforeend', `<option>${l.packageType}</option>`);
        }
        type.value = l.packageType ?? '';
        $('[data-f=marks]', tr).value = l.marks ?? '';
        const pal = $('[data-f=pallets]', tr);
        pal.value = l.pallets ?? '';
        if (l.pallets != null && l.pallets !== l.loads) pal.dataset.manual = '1';
        rowCounts(tr).forEach((i, idx) => i.value = l.counts?.[idx] ?? '');
    });

    $('#remarksBody').innerHTML = '';
    const remarks = data.remarks ?? [];
    remarks.forEach(addRemarkRow);
    for (let i = remarks.length; i < REMARK_ROWS; i++) addRemarkRow({lineNo: i + 1});

    current = r;
    const closed = r?.status === 'CLOSED';
    form.classList.toggle('readonly', closed);
    $('#btnSave').disabled = closed;
    $('#btnClose').hidden = !r || closed;
    $('#btnDelete').hidden = !r || closed;
    $('#btnAddRemark').disabled = closed;
    document.querySelectorAll('.people-input').forEach(i => i.disabled = closed);
    renderAllPeople();
    renderStatusChip();
    recalc();
    highlightActive();
    if (!r || r.id !== photosOf) { photosOf = r?.id ?? null; loadPhotos(); } else renderPhotos();
}
let photosOf = null;   // report whose photos are shown (saving the same report does not reload them)

function renderStatusChip() {
    const chip = $('#statusChip');
    chip.hidden = !current && !localId;
    if (localId) {
        chip.className = 'chip status local';
        chip.textContent = t('localChip') + (current ? ` #${current.id}` : '');
    } else if (current) {
        const closed = current.status === 'CLOSED';
        chip.className = 'chip status ' + (closed ? 'closed' : 'draft');
        chip.textContent = closed ? t('closed') : `${t('draft')} #${current.id}`;
    }
}

const today = () => new Date().toISOString().slice(0, 10);

// ---------------------------------------------------------------- API
const csrfToken = () => document.cookie.split('; ').find(c => c.startsWith('XSRF-TOKEN='))?.split('=')[1];

async function api(url, options = {}) {
    const method = (options.method || 'GET').toUpperCase();
    const headers = {'Content-Type': 'application/json', 'Accept-Language': lang};
    if (method !== 'GET') headers['X-XSRF-TOKEN'] = decodeURIComponent(csrfToken() ?? '');
    let res;
    try {
        res = await fetch(url, {...options, headers, credentials: 'same-origin'});
    } catch (networkError) {
        const err = new Error(t(method !== 'GET' ? 'offlineSave' : 'offline'));
        err.offline = true;                                   // no network (not a server error)
        throw err;
    }
    if (res.status === 204) return null;
    const json = await res.json().catch(() => null);
    if (res.status === 401 && !url.startsWith('/api/auth/')) {
        showLogin();          // session expired
    }
    if (!res.ok) {
        const err = new Error(json?.detail || `HTTP ${res.status}`);
        err.fields = json?.errors;
        throw err;
    }
    return json;
}

async function loadList() {
    const q = encodeURIComponent($('#search').value.trim());
    const page = await api(`${API}?size=50&q=${q}`);
    renderHistory(page.content);                              // sheet.js: grouped by container
    highlightActive();
}

function highlightActive() {
    document.querySelectorAll('#reportList .doc').forEach(b =>
        b.classList.toggle('active', !localId && !!current && Number(b.dataset.id) === current.id && b.dataset.view === docView));
    renderOutbox();
}

// Phone + tablet (<1100px): the report list is an overlay drawer, closed by default; desktop: always-visible side panel.
const NARROW = window.matchMedia('(max-width: 1099px)');
const isNarrow = () => NARROW.matches;
function setDrawer(open) {
    $('#drawer').classList.toggle('hidden', !open);
    $('#drawerScrim').hidden = !(open && isNarrow());
}
function closeDrawerOnMobile() { if (isNarrow()) setDrawer(false); }

async function open(id, view = 'report') {
    closeDrawerOnMobile();
    try {
        await flushSave();
        if (current?.id !== id) { fillForm(await api(`${API}/${id}`)); saveState(null); }
        setDocView(view);
    }
    catch (e) { snack(e.message, true); }
}

async function save(ev) {
    ev.preventDefault();
    if (await persist()) snack(t('saved'));
}

/** Save the form (create or update). Returns false (and shows why) when it could not be saved. */
let lastSaveOffline = false;
async function persist() {
    if (current?.status === 'CLOSED') return true;            // read-only: nothing to save
    await flushSave();                                        // counts from the sheet first, never after
    document.querySelectorAll('.field.invalid').forEach(f => f.classList.remove('invalid'));
    if (!form.elements.containerNumber.value.trim()) {
        form.elements.containerNumber.closest('.field').classList.add('invalid');
        snack(t('containerRequired'), true);
        return false;
    }
    lastSaveOffline = false;
    const wasLocal = localId;
    try {
        const body = JSON.stringify(readForm());
        const saved = current
            ? await api(`${API}/${current.id}`, {method: 'PUT', body})
            : await api(API, {method: 'POST', body});
        fillForm(saved);
        if (wasLocal) dropLocal(wasLocal);                // the device copy is on the server now
        await loadList().catch(() => {});
        return true;
    } catch (e) {
        if (e.offline) {                                  // no network: keep it on the device, send later
            lastSaveOffline = true;
            saveLocal(true);
            return false;
        }
        Object.keys(e.fields ?? {}).forEach(f => form.elements[f]?.closest('.field')?.classList.add('invalid'));
        snack(e.message, true);
        return false;
    }
}

// ---------------------------------------------------------------- export & share
/** Download the saved report from the server as a File (labels in the UI language). */
async function fetchExport(format) {
    const res = await fetch(`${API}/${current.id}/export?format=${format}`,
        {headers: {'Accept-Language': lang}, credentials: 'same-origin'});
    if (!res.ok) {
        const json = await res.json().catch(() => null);
        throw new Error(json?.detail || `HTTP ${res.status}`);
    }
    const cd = res.headers.get('Content-Disposition') ?? '';
    const star = /filename\*=UTF-8''([^;]+)/i.exec(cd)?.[1];
    const plain = /filename="?([^";]+)"?/i.exec(cd)?.[1];
    const name = star ? decodeURIComponent(star)
        : plain && !plain.startsWith('=?') ? plain
        : `tally-${current.containerNumber || current.id}-${current.id}.${format}`;
    const blob = await res.blob();
    return new File([blob], name, {type: blob.type});
}

function downloadFile(file) {
    const a = document.createElement('a');
    a.href = URL.createObjectURL(file);
    a.download = file.name;
    document.body.appendChild(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(a.href), 30_000);
}

/** Short text for WhatsApp / e-mail: container, direction, shipment and totals. */
function shareText() {
    const r = current;
    const dir = t(r.direction === 'EXPORT' ? 'export' : 'import');
    return [`${t('appTitle')} — ${r.containerNumber}`,
        [dir, r.vesselName, r.customer, r.unloadingDate].filter(Boolean).join(' · '),
        `${t('totalPackages')}: ${r.totalPackages} · ${t('palletsShort')}: ${r.totalPallets}`,
        r.status === 'CLOSED' ? t('closed') : t('draft')].join('\n');
}

/** Share the PDF through the phone's share sheet (WhatsApp, Gmail, Outlook…). False when not supported. */
async function shareNative(file) {
    if (!navigator.canShare?.({files: [file]})) return false;
    try {
        await navigator.share({files: [file], title: file.name, text: shareText()});
    } catch (e) {
        if (e.name === 'AbortError') return true;          // the user closed the share sheet
        return false;
    }
    return true;
}

async function shareReport(kind) {
    if (!(await persist())) {
        // offline: the report is on the device; the browser can still print / "save as PDF" the screen
        if (lastSaveOffline) setTimeout(() => snack(t('exportOffline'), true, {label: t('printPdf'), run: () => window.print()}), 2500);
        return;
    }
    if (kind === 'email') return openMailDialog();
    if (kind === 'json') return exportReportFile();
    snack(t('preparing'));
    try {
        const file = await fetchExport(kind === 'docx' ? 'docx' : 'pdf');
        if (kind === 'pdf' || kind === 'docx') {
            downloadFile(file);
            snack(t('downloaded'));
            return;
        }
        if (await shareNative(file)) return;
        // desktop: download the PDF and open WhatsApp Web with the text ready, the user attaches the file
        downloadFile(file);
        window.open(`https://wa.me/?text=${encodeURIComponent(shareText())}`, '_blank', 'noopener');
        snack(t('attachHint'));
    } catch (e) {
        snack(e.message, true);
    }
}

async function closeTally() {
    await flushSave();
    const items = sheetItems(), counted = items.reduce((s, i) => s + countedOf(i.lineNo), 0), declared = items.reduce((s, i) => s + i.declared, 0);
    const differs = items.some(i => countedOf(i.lineNo) !== i.declared);
    if (!confirm(differs ? t('closeMismatch', counted, declared) : t('confirmClose'))) return;
    try {
        // persist pending edits first, then close
        await api(`${API}/${current.id}`, {method: 'PUT', body: JSON.stringify(readForm())});
        fillForm(await api(`${API}/${current.id}/close`, {method: 'POST'}));
        await loadList();
        snack(t('tallyClosed'));
    } catch (e) { snack(e.message, true); }
}

async function remove() {
    if (!confirm(t(current.sheet ? 'confirmDeleteBoth' : 'confirmDelete'))) return;
    await flushSave();
    try {
        await api(`${API}/${current.id}`, {method: 'DELETE'});
        fillForm(null);
        await loadList();
        snack(t('deleted'));
    } catch (e) { snack(e.message, true); }
}

let snackTimer;
function snack(msg, error = false, action = null) {
    const s = $('#snackbar');
    s.textContent = msg;
    if (action) {
        const b = document.createElement('button');
        b.className = 'snack-action';
        b.textContent = action.label;
        b.onclick = action.run;
        s.appendChild(b);
    }
    s.className = 'snackbar show' + (error ? ' error' : '');
    clearTimeout(snackTimer);
    snackTimer = setTimeout(() => s.classList.remove('show'), 3500);
}

// ---------------------------------------------------------------- language menu
function buildLanguageMenu() {
    const menu = $('#langMenu');
    LANGS.forEach(l => {
        const li = document.createElement('li');
        li.setAttribute('role', 'menuitemradio');
        li.dataset.lang = l.code;
        li.innerHTML = `<img class="flag" src="${l.flag}" alt=""><span lang="${l.code}"></span><span class="msr check">check</span>`;
        li.children[1].textContent = l.label;
        li.onclick = () => { setLanguage(l.code); menu.hidden = true; };
        menu.appendChild(li);
    });
    $('#btnLang').onclick = e => { e.stopPropagation(); closeMenus(menu); menu.hidden = !menu.hidden; };
    // the same flags as big buttons on the login screen
    const row = $('#loginFlags');
    LANGS.forEach(l => {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'flag-choice';
        b.dataset.lang = l.code;
        b.title = l.label;
        b.innerHTML = `<img class="flag" src="${l.flag}" alt=""><span lang="${l.code}"></span>`;
        b.lastElementChild.textContent = l.label;
        b.onclick = () => setLanguage(l.code);
        row.appendChild(b);
    });
    document.addEventListener('click', () => closeMenus());
    markLanguage();
}

function closeMenus(except) {
    document.querySelectorAll('.menu').forEach(m => { if (m !== except) m.hidden = true; });
}

function markLanguage() {
    document.querySelectorAll('#langMenu li').forEach(li => li.setAttribute('aria-checked', li.dataset.lang === lang));
    document.querySelectorAll('.flag-choice').forEach(b => b.classList.toggle('selected', b.dataset.lang === lang));
    $('#langFlag').src = LANGS.find(l => l.code === lang).flag;
}

// ---------------------------------------------------------------- full screen
function buildFullscreen() {
    const root = document.documentElement;
    if (!root.requestFullscreen) return;           // e.g. iPhone Safari: use "Add to Home Screen" instead
    const btn = $('#btnFullscreen');
    btn.hidden = false;
    btn.onclick = () => document.fullscreenElement ? document.exitFullscreen() : root.requestFullscreen().catch(() => {});
    const sync = () => {
        const on = !!document.fullscreenElement;
        $('#fsIcon').textContent = on ? 'fullscreen_exit' : 'fullscreen';
        btn.dataset.i18nTitle = on ? 'exitFullscreen' : 'fullscreen';
        btn.title = t(btn.dataset.i18nTitle);
    };
    document.addEventListener('fullscreenchange', sync);
    sync();
}

// ---------------------------------------------------------------- sign-in / user
let me = null;

function showLogin() {
    me = null;
    $('#loginView').hidden = false;
    document.body.classList.add('signed-out');
    hidePasswords();
    setTimeout(() => $('#loginForm').elements.username.focus(), 50);
}

async function startApp(user) {
    me = user;
    $('#loginView').hidden = true;
    document.body.classList.remove('signed-out');
    $('#userName').textContent = user.fullName;
    $('#userRole').textContent = `${user.username} · ${t('role' + user.role)}`;
    $('#miUsers').hidden = user.role !== 'ADMIN';
    $('#btnAdmin').hidden = user.role !== 'ADMIN';
    localStorage.setItem('sclad.me', JSON.stringify(user));       // lets the app open without network next time
    await Promise.all([refreshSettings(), loadDirectory()]);
    fillForm(null);
    await loadList().catch(e => snack(e.message, true));
    loadMailContacts();
    syncOutbox();                                                 // reports kept on the device while offline
}

/** Settings incl. the active package types (also after the admin changed them). */
async function refreshSettings() {
    try {
        settings = normaliseSettings(await api('/api/v1/settings'));
        localStorage.setItem('sclad.settings', JSON.stringify(settings));
        fillPackageTypes();
    } catch (e) { /* offline: keep cached settings */ }
}

async function login(ev) {
    ev.preventDefault();
    const f = ev.target;
    const username = f.elements.username.value.trim(), password = f.elements.password.value;
    $('#loginError').textContent = '';
    if (!username || !password) return $('#loginError').textContent = t('fillLogin');
    try {
        const user = await api('/api/auth/login', {method: 'POST', body: JSON.stringify({username, password})});
        f.reset();
        await startApp(user);
    } catch (e) {
        $('#loginError').textContent = e.message;
    }
}

async function logout() {
    const pending = outbox().length;
    if (pending && !confirm(t('logoutPending', pending))) return;
    localStorage.removeItem('sclad.me');
    try { await api('/api/auth/logout', {method: 'POST'}); } catch (e) { /* offline: still clear locally */ }
    navigator.serviceWorker?.controller?.postMessage('clearApi');
    current = null;
    $('#reportList').innerHTML = '';
    showLogin();
}

async function checkSession() {
    try {
        const user = await api('/api/auth/me');
        user ? await startApp(user) : showLogin();
    } catch (e) {
        const cached = JSON.parse(localStorage.getItem('sclad.me') || 'null');
        if (e.offline && cached) {                    // no network: keep working, save on the device
            await startApp(cached);
            snack(t('offlineStart'));
            return;
        }
        showLogin();
        $('#loginError').textContent = e.message;
    }
}

// ---------------------------------------------------------------- users (admin dialog, tab "users"; see admin.js)

async function renderUsers() {
    const list = await api('/api/v1/users');
    const body = $('#usersBody');
    body.innerHTML = '';
    list.forEach(u => {
        const tr = document.createElement('tr');
        tr.innerHTML = `
            <td class="mono"></td>
            <td><input data-f="fullName"></td>
            <td><select data-f="role"><option value="CLERK">${t('roleCLERK')}</option><option value="ADMIN">${t('roleADMIN')}</option></select></td>
            <td class="center"><input type="checkbox" data-f="enabled"></td>
            <td><input type="password" data-f="password" autocomplete="new-password" placeholder="${t('passwordHint')}"></td>
            <td><button type="button" class="icon-btn small-icon" title="${t('save')}"><span class="msr">save</span></button></td>`;
        tr.children[0].textContent = u.username;
        $('[data-f=fullName]', tr).value = u.fullName;
        $('[data-f=role]', tr).value = u.role;
        $('[data-f=enabled]', tr).checked = u.enabled;
        $('button', tr).onclick = async () => {
            const pw = $('[data-f=password]', tr).value;
            try {
                await api(`/api/v1/users/${u.id}`, {method: 'PUT', body: JSON.stringify({
                    fullName: $('[data-f=fullName]', tr).value, role: $('[data-f=role]', tr).value,
                    enabled: $('[data-f=enabled]', tr).checked, password: pw || null})});
                snack(t('userSaved'));
                await renderUsers();
            } catch (e) { snack(e.message, true); }
        };
        body.appendChild(tr);
    });
}

async function addUser(ev) {
    ev.preventDefault();
    const f = ev.target;
    try {
        await api('/api/v1/users', {method: 'POST', body: JSON.stringify({
            username: f.elements.username.value.trim(), fullName: f.elements.fullName.value.trim(),
            role: f.elements.role.value, password: f.elements.password.value})});
        f.reset();
        snack(t('userSaved'));
        await renderUsers();
    } catch (e) {
        Object.keys(e.fields ?? {}).forEach(k => f.elements[k]?.closest('.field')?.classList.add('invalid'));
        snack(e.message, true);
    }
}

// ---------------------------------------------------------------- wiring
buildLines();
buildYesNo();
initPeople();
initPhotos();
initCalc();
initAdmin();
initOutbox();
initTransfer();
initTheme();
initMail();
initGuide();
initSheet();
initSheetLoader();
buildLanguageMenu();
buildFullscreen();
applyLanguage();
fillForm(null);
$('#loginForm').addEventListener('submit', login);
$('#btnUser').onclick = e => { e.stopPropagation(); closeMenus($('#userMenu')); $('#userMenu').hidden = !$('#userMenu').hidden; };
$('#miLogout').onclick = logout;
$('#miUsers').onclick = () => openUsers('employees');
$('#btnAdmin').onclick = () => { closeDrawerOnMobile(); openUsers('employees'); };

// "what is this?" buttons: a short explanation with an example (keys <name>Help in i18n.js, a list of lines)
function showHelp(name) {
    $('#helpTitle').textContent = t(name);
    const body = $('#helpBody');
    body.innerHTML = '';
    const lines = I18N[lang]?.[`${name}Help`] ?? I18N.he[`${name}Help`] ?? [];
    lines.forEach((line, i) => {
        const p = document.createElement('p');
        if (i === lines.length - 2) p.className = 'example';          // the worked example stands out
        p.textContent = line;
        body.appendChild(p);
    });
    $('#helpDialog').showModal();
}
document.addEventListener('click', e => {
    const b = e.target.closest('.th-help[data-help]');
    if (b) { e.preventDefault(); showHelp(b.dataset.help); }
});
$('#btnHelpClose').onclick = $('#btnHelpOk').onclick = () => $('#helpDialog').close();
$('#btnUsersClose').onclick = () => $('#usersDialog').close();
$('#addUserForm').addEventListener('submit', addUser);
form.addEventListener('submit', save);
$('#btnNew').onclick = async () => { closeDrawerOnMobile(); await flushSave(); fillForm(null); };
closeDrawerOnMobile();
$('#btnClose').onclick = closeTally;
$('#btnDelete').onclick = remove;
document.querySelectorAll('#shareBar [data-share]').forEach(b => b.onclick = async () => {
    if (b.disabled) return;
    b.disabled = true;                                     // no double downloads while the file is generated
    try { await shareReport(b.dataset.share); } finally { b.disabled = false; }
});
$('#btnAddRemark').onclick = () => {
    const visible = [...document.querySelectorAll('#remarksBody tr.spare')];
    if (visible.length) visible[0].classList.add('keep');   // phone: show the next hidden empty remark first
    else addRemarkRow().classList.add('keep');
    markSpareRemarks();
};
$('#remarksBody').addEventListener('input', markSpareRemarks);
$('#btnPrint').onclick = () => window.print();
$('#btnMenu').onclick = () => setDrawer($('#drawer').classList.contains('hidden'));
$('#drawerScrim').onclick = () => setDrawer(false);
document.addEventListener('keydown', e => { if (e.key === 'Escape' && isNarrow()) setDrawer(false); });
// crossing the breakpoint (rotating a tablet, resizing a window): desktop shows the list, phone/tablet hides it
NARROW.addEventListener('change', () => setDrawer(!isNarrow()));

// show / hide password ("eye") on every password field
function setPasswordVisible(b, show) {
    b.parentElement.querySelector('input').type = show ? 'text' : 'password';
    b.setAttribute('aria-pressed', String(show));
    b.querySelector('.msr').textContent = show ? 'visibility_off' : 'visibility';
    b.dataset.i18nTitle = b.dataset.i18nAria = show ? 'hidePassword' : 'showPassword';
    b.title = t(b.dataset.i18nTitle); b.setAttribute('aria-label', b.title);
}
const hidePasswords = () => document.querySelectorAll('.pw-eye').forEach(b => setPasswordVisible(b, false));
document.querySelectorAll('.pw-eye').forEach(b => {
    b.onclick = () => { setPasswordVisible(b, b.getAttribute('aria-pressed') !== 'true'); b.parentElement.querySelector('input').focus(); };
    // a reset form (after sign-in, after adding a user) always goes back to a masked password
    b.closest('form')?.addEventListener('reset', () => setPasswordVisible(b, false));
});
document.addEventListener('languagechange', () => {
    markLanguage();
    renderStatusChip();
    if (me) {
        $('#userRole').textContent = `${me.username} · ${t('role' + me.role)}`;
        loadList().catch(e => snack(e.message, true));
    }
});
let searchTimer;
$('#search').addEventListener('input', () => { clearTimeout(searchTimer); searchTimer = setTimeout(loadList, 250); });
checkSession();

// ---------------------------------------------------------------- PWA
function updateOnline() { $('#offlineBanner').hidden = navigator.onLine; }
window.addEventListener('online', () => { updateOnline(); if (me) loadList().catch(() => {}); });
window.addEventListener('offline', updateOnline);
updateOnline();

let installPrompt = null;
window.addEventListener('beforeinstallprompt', e => {
    e.preventDefault();
    installPrompt = e;
    $('#btnInstall').hidden = false;
});
$('#btnInstall').onclick = async () => {
    if (!installPrompt) return;
    installPrompt.prompt();
    await installPrompt.userChoice;
    installPrompt = null;
    $('#btnInstall').hidden = true;
};
window.addEventListener('appinstalled', () => $('#btnInstall').hidden = true);

if ('serviceWorker' in navigator) {
    window.addEventListener('load', async () => {
        try {
            const reg = await navigator.serviceWorker.register('/sw.js');
            reg.addEventListener('updatefound', () => {
                const sw = reg.installing;
                sw?.addEventListener('statechange', () => {
                    if (sw.state === 'installed' && navigator.serviceWorker.controller) {
                        snack(t('updateReady'), false, {label: t('reload'), run: () => location.reload()});
                    }
                });
            });
        } catch (e) {
            console.warn('Service worker registration failed', e);
        }
    });
}
