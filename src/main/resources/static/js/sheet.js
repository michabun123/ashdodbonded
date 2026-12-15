'use strict';

/*
 * SHEET TALLY dashboard. A container has two documents: the sheet (what the papers declare) and the tally report (what
 * was counted). Item N of the sheet is line N of the report, and the count is stored only in the report line:
 *  - a tap on a card writes a load into the report's table, exactly as if it was typed there;
 *  - a number typed in the report moves the card.
 * So there is nothing to synchronise. Taps are saved by themselves (or kept on the device without network).
 * Loaded before app.js; uses its helpers ($, api, API, t, snack, current, readForm, recalc...) only at call time.
 */

const ITEM_STATES = {none: ['stNone', 'radio_button_unchecked'], started: ['stStarted', 'pending'],
    done: ['stDone', 'check_circle'], over: ['stOver', 'error']};
const GOODS_ICONS = [[/furn|chair|table|sofa/i, 'chair'], [/pizza|oven/i, 'local_pizza'], [/pipe|tube/i, 'plumbing'], [/valve|cylinder/i, 'valve'],
    [/crate|plast/i, 'deployed_code'], [/cloth|textil|shoe|garment/i, 'apparel'], [/food|drink|wine|beer/i, 'restaurant'], [/chemic|paint|acid/i, 'science'],
    [/elect|cable|lamp|light/i, 'bolt'], [/machin|engine|motor|parts/i, 'precision_manufacturing'], [/paper|book|print/i, 'menu_book'],
    [/toy|game/i, 'toys'], [/medic|pharm/i, 'medication'], [/tyre|tire|wheel|auto|car\b/i, 'tire_repair'], [/glass|ceram|tile/i, 'grid_view'], [/wood|timber/i, 'forest']];

let docView = 'report';             // which document of the container is on screen
let sheetFilter = 'all';
let sheetKey = '';                  // what the cards were built for (report + language); values are updated in place
let openLine = null;                // item open in the popup

const esc = s => String(s ?? '').replace(/[&<>"']/g, c => `&#${c.charCodeAt(0)};`);
const num = (n, digits = 0) => Number(n ?? 0).toLocaleString('en-US', {minimumFractionDigits: digits, maximumFractionDigits: 3});
const sheetItems = () => current?.sheet?.items ?? [];
const itemOf = line => sheetItems().find(i => i.lineNo === line);
const reportRow = line => $(`#linesBody tr[data-line="${line}"]`);
const loadsOf = line => rowCounts(reportRow(line)).filter(i => i.value !== '');
const countedOf = line => loadsOf(line).reduce((sum, i) => sum + (Number(i.value) || 0), 0);
const goodsName = i => (i.goods ?? '').replace(/^\s*STC\s*[;:,]\s*/i, '') || i.consignee || i.marks || `#${i.lineNo}`;
const goodsIcon = i => GOODS_ICONS.find(([re]) => re.test(i.goods ?? ''))?.[1] ?? 'package_2';
const stateOf = (actual, declared) => actual > declared ? 'over' : actual === declared ? 'done' : actual > 0 ? 'started' : 'none';
const percent = (a, b) => b ? Math.min(100, Math.round(a / b * 100)) : 0;
const sheetReadonly = () => form.classList.contains('readonly');

// ---------------------------------------------------------------- the two documents
function setDocView(view) {
    docView = current?.sheet ? view : 'report';
    const sheet = docView === 'sheet';
    $('#sheetView').hidden = !sheet;
    form.hidden = sheet;
    $('#docTabs').hidden = !current?.sheet;
    document.querySelectorAll('#docTabs [data-view]').forEach(b => b.setAttribute('aria-selected', String(b.dataset.view === docView)));
    if (sheet) renderSheet();
    highlightActive();
}

/** Called by recalc(): after every count, typed on either document, and whenever another report is opened. */
function renderSheet() {
    $('#docTabs').hidden = !current?.sheet;
    if (!current?.sheet) {
        if (docView === 'sheet') setDocView('report');
        return;
    }
    const key = `${current.id}/${lang}`;
    if (key !== sheetKey) { sheetKey = key; sheetFilter = 'all'; buildSheet(); }
    updateSheet();
}

function buildSheet() {
    const s = current.sheet;
    $('#shTitle').textContent = s.containerNumber;
    const chips = [['directions_boat', [s.vesselName, s.voyage].filter(Boolean).join(' / '), 'vesselName'], ['description', s.manifest, 'manifest'],
        ['lock', s.declaredSeal, 'declaredSeal'], ['straighten', s.containerLength && `${s.containerLength}'`, 'containerLength'],
        ['anchor', s.loadingPort, 'loadingPort'], ['support_agent', s.shipAgent, 'shipAgent'], ['handshake', s.mainForwarder, 'mainForwarder'],
        ['folder', s.internalFile, 'internalFile'], ['tag', s.agentDeal, 'agentDeal'],
        ['print', s.printedAt && s.printedAt.slice(0, 16).replace('T', ' '), 'printedAt']];
    $('#shFacts').innerHTML = chips.filter(c => c[1]).map(([icon, v, k]) =>
        `<span class="fact"><span class="msr">${icon}</span><span><small>${esc(t(k))}</small><b dir="ltr">${esc(v)}</b></span></span>`).join('');

    $('#shCards').innerHTML = s.items.map(i => `
        <article class="item-card" data-line="${i.lineNo}">
            <button type="button" class="ic-main">
                <span class="ic-top">
                    <span class="ic-icon"><span class="msr">${goodsIcon(i)}</span></span>
                    <span class="ic-names"><b dir="auto">${esc(goodsName(i))}</b><small dir="auto">${esc(i.consignee ?? i.marks)}</small></span>
                    <span class="ic-no">${i.lineNo}</span>
                </span>
                <span class="ic-progress">
                    <span class="ic-count" dir="ltr"><b class="v">0</b><span>/ ${num(i.declared)}</span></span>
                    <span class="ic-state"><span class="msr"></span><span class="l"></span></span>
                </span>
                <span class="bar"><i></i></span>
                <span class="ic-meta">
                    <span><span class="msr">weight</span>${num(i.weightKg)} kg</span><span><span class="msr">deployed_code</span>${num(i.volumeM3, 2)} m³</span>
                    <span class="ic-photos" hidden><span class="msr">photo_camera</span><b></b></span>
                </span>
            </button>
            <div class="ic-quick">
                <button type="button" class="q-one" title="${esc(t('countOne'))}" aria-label="${esc(`${t('countOne')}: ${goodsName(i)}`)}"><span class="msr">add</span>1</button>
                <button type="button" class="q-all"><span class="msr">done_all</span><span>${esc(t('countRest'))}</span></button>
            </div>
        </article>`).join('') + `<p class="no-match" hidden>${esc(t('noMatch'))}</p>`;

    const sum = f => s.items.reduce((a, i) => a + Number(i[f] ?? 0), 0);
    $('#shKg').textContent = num(sum('weightKg'));
    $('#shM3').textContent = num(sum('volumeM3'), 2);
    $('#shBarcode').innerHTML = s.barcode ? `${barcodeSvg(s.barcode)}<code>${esc(s.barcode)}</code>` : '';
    $('#shBarcode').hidden = !s.barcode;
    saveState($('#shSaved').dataset.key || null);                 // same state, new language
    loadSheetDocuments(s.id);
}

async function loadSheetDocuments(sheetId) {
    $('#shDocs').innerHTML = '';
    const docs = await api(`/api/v1/sheets/${sheetId}/documents`).catch(() => []);
    if (current?.sheet?.id !== sheetId) return;
    $('#shDocs').innerHTML = docs.map((d, n) => `<a class="doc-link" target="_blank" rel="noopener" href="/api/v1/sheets/${sheetId}/documents/${d.id}" title="${esc(d.fileName)}">
        <span class="msr">${d.contentType === 'application/pdf' ? 'picture_as_pdf' : 'image'}</span>${esc(t('originals'))} · ${esc(t('page1', n + 1))}</a>`).join('');
}

function updateSheet() {
    const items = sheetItems(), tally = {none: 0, started: 0, done: 0, over: 0};
    let declared = 0, counted = 0, left = 0, visible = 0;
    items.forEach(i => {
        const actual = countedOf(i.lineNo), state = stateOf(actual, i.declared);
        tally[state]++;
        declared += i.declared;
        counted += actual;
        left += Math.max(0, i.declared - actual);
        const card = $(`#shCards [data-line="${i.lineNo}"]`);
        const v = $('.v', card);
        if (v.textContent !== num(actual)) { v.textContent = num(actual); flash(v); }
        card.dataset.state = state;
        $('.bar i', card).style.width = percent(actual, i.declared) + '%';
        $('.ic-state .msr', card).textContent = ITEM_STATES[state][1];
        $('.ic-state .l', card).textContent = t(ITEM_STATES[state][0]);
        const shots = photos.filter(p => p.lineNo === i.lineNo).length;
        $('.ic-photos', card).hidden = !shots;
        $('.ic-photos b', card).textContent = shots;
        $('.ic-quick', card).hidden = sheetReadonly() || actual >= i.declared;
        card.hidden = sheetFilter !== 'all' && sheetFilter !== state;
        if (!card.hidden) visible++;
    });
    $('#shCards .no-match').hidden = visible > 0;

    const pct = percent(declared - left, declared);
    $('#shRing').style.setProperty('--p', pct);
    $('#shPct').textContent = (left ? Math.min(pct, 99) : pct) + '%';
    $('#shRing').dataset.state = tally.over ? 'over' : left === 0 ? 'done' : counted ? 'started' : 'none';
    $('#shItems').textContent = items.length;
    $('#shDeclared').textContent = num(declared);
    $('#shCounted').textContent = num(counted);
    $('#shLeft').textContent = num(left);
    $('#shDone').hidden = !(tally.done === items.length && !sheetReadonly());

    $('#shFilters').innerHTML = [['all', items.length, 'all', 'apps'], ...Object.entries(ITEM_STATES).map(([k, [label, icon]]) => [k, tally[k], label, icon])]
        .filter(([k, n]) => k !== 'over' || n)
        .map(([k, n, label, icon]) => `<button type="button" data-filter="${k}" aria-pressed="${sheetFilter === k}"><span class="msr">${icon}</span>${esc(t(label))}<b>${n}</b></button>`).join('');
    if ($('#shSaved').dataset.key === 'savedHere' && !localId) saveState('savedNow');      // the device copy was sent
    if (openLine && $('#itemDialog').open) renderItemDialog();
}

// ---------------------------------------------------------------- counting
/** Writes one load into the next free column of the report line. */
function countLoad(line, qty) {
    if (sheetReadonly() || !(qty > 0)) return;
    const tr = reportRow(line);
    let cell = rowCounts(tr).find(i => i.value === '');
    if (!cell && cols < settings.maxColumns) {
        setColumns(cols + 1);
        cell = rowCounts(tr).find(i => i.value === '');
    }
    if (!cell) return snack(t('tooManyLoads'), true);
    const marks = $('[data-f=marks]', tr), item = itemOf(line);
    if (!marks.value) marks.value = item.marks ?? goodsName(item);      // the line was cleared in the report
    cell.value = qty;
    autoStartTime();
    growColumnsIfFull();
    const column = cell.dataset.c;
    recalc();
    queueSave();
    if (navigator.userActivation?.isActive) navigator.vibrate?.(15);
    snack(t('countedN', line, qty), false, {label: t('undo'), run: () => {
        const c = rowCounts(reportRow(line)).find(i => i.dataset.c === column);
        if (c && Number(c.value) === qty) { c.value = ''; recalc(); queueSave(); }
        $('#snackbar').classList.remove('show');
    }});
}

const countRest = line => countLoad(line, itemOf(line).declared - countedOf(line));

// ---------------------------------------------------------------- saving without a button
const SAVE_ICONS = {savingNow: 'sync', savedNow: 'cloud_done', savedHere: 'smartphone'};
let savePending = null, saveTimer, saveRunning = null;

/** The form is copied now, so the save stays correct even if another container is opened meanwhile. */
function queueSave() {
    savePending = {id: current.id, body: JSON.stringify(readForm())};
    saveState('savingNow');
    clearTimeout(saveTimer);
    saveTimer = setTimeout(flushSave, 500);
}

/** Sends what is waiting; resolves when nothing is left. One request at a time, so an older count never wins. */
function flushSave() {
    clearTimeout(saveTimer);
    return saveRunning ??= (async () => {
        while (savePending) {
            const job = savePending;
            savePending = null;
            try {
                const saved = await api(`${API}/${job.id}`, {method: 'PUT', body: job.body});
                if (current?.id === job.id) current = saved;
                outbox().filter(i => i.serverId === job.id).forEach(i => dropLocal(i.localId));
                if (!savePending) { saveState('savedNow'); loadList().catch(() => {}); }
            } catch (e) {
                if (!e.offline) { saveState(null); snack(e.message, true); }
                else if (current?.id === job.id) { saveLocal(true); saveState('savedHere'); }
            }
        }
    })().finally(() => { saveRunning = null; });
}

function saveState(key) {
    const el = $('#shSaved');
    el.hidden = !key;
    el.dataset.key = key ?? '';
    if (key) el.innerHTML = `<span class="msr">${SAVE_ICONS[key]}</span>${esc(t(key))}`;
}

// ---------------------------------------------------------------- popup of one item
function openItem(line) {
    openLine = line;
    const i = itemOf(line);
    const facts = [['consignee', i.consignee], ['forwarder', i.forwarder], ['marks', i.marks], ['weightKg', i.weightKg != null && num(i.weightKg)],
        ['volumeM3', i.volumeM3 != null && num(i.volumeM3, 2)], ['packageCode', i.packageCode], ['cages', i.cages], ['palletsOnly', i.pallets],
        ['location', i.location], ['locationNotes', i.locationNotes]];
    $('#itIcon').textContent = goodsIcon(i);
    $('#itTitle').textContent = goodsName(i);
    $('#itSub').textContent = `${t('item')} ${line} / ${sheetItems().length}`;
    $('#itFacts').innerHTML = facts.filter(([, v]) => v || v === 0)
        .map(([k, v]) => `<div class="${k === 'marks' ? 'wide' : ''}"><dt>${esc(t(k))}</dt><dd dir="auto">${esc(v)}</dd></div>`).join('');
    $('#itBarcode').innerHTML = i.itemRef ? `${barcodeSvg(i.itemRef)}<code>${esc(i.itemRef)}</code>` : '';
    $('#itQty').value = 1;
    $('#itDamage').value = remarkRow(line) ? $('[data-f=damageRemark]', remarkRow(line)).value : '';
    renderItemDialog();
    if (!$('#itemDialog').open) $('#itemDialog').showModal();
    $('#itemDialog').scrollTop = 0;
}

function renderItemDialog() {
    const i = itemOf(openLine);
    if (!i) return $('#itemDialog').close();
    const actual = countedOf(openLine), state = stateOf(actual, i.declared), left = i.declared - actual, locked = sheetReadonly();
    $('#itemDialog').dataset.state = state;
    $('#itCount').textContent = num(actual);
    $('#itDeclared').textContent = `/ ${num(i.declared)}`;
    $('#itBar').style.width = percent(actual, i.declared) + '%';
    $('#itState').innerHTML = `<span class="msr">${ITEM_STATES[state][1]}</span>${esc(t(ITEM_STATES[state][0]))}${left ? ` · ${left > 0 ? `${esc(t('remaining'))} ${num(left)}` : `+${num(-left)}`}` : ''}`;
    $('#itCounting').hidden = locked;
    $('#itRest').hidden = left <= 0;
    $('#itRestN').textContent = num(left);
    $('#itLoads').innerHTML = loadsOf(openLine).map(c => `<button type="button" class="load-chip" data-c="${c.dataset.c}" ${locked ? 'disabled' : ''} title="${esc(t('removeLoad'))}">${num(c.value)}${locked ? '' : '<span class="msr">close</span>'}</button>`).join('')
        || `<span class="hint">${esc(t('noLoads'))}</span>`;
    const type = $('[data-f=packageType]', reportRow(openLine)).value;
    $('#itTypes').innerHTML = settings.packageTypes.map(p => `<button type="button" data-type="${esc(p.code)}" aria-pressed="${p.code === type}" ${locked ? 'disabled' : ''}><span class="msr">${esc(p.icon ?? 'package_2')}</span>${esc(packageTypeName(p) || p.code)}</button>`).join('');
    $('#itDamage').disabled = $('#itPhoto').disabled = locked;
    $('#itPhotos').innerHTML = photos.filter(p => p.lineNo === openLine).map(p => `<button type="button" data-photo="${p.id}"><img src="${photoUrl(p)}" alt="${esc(photoLabel(p))}"></button>`).join('');
}

const remarkRow = line => [...document.querySelectorAll('#remarksBody tr')].find(tr => Number($('[data-f=lineNo]', tr).value) === line);

function setDamage(line, text) {
    const tr = remarkRow(line) ?? (text ? addRemarkRow({lineNo: line}) : null);
    if (!tr) return;
    $('[data-f=damageRemark]', tr).value = text;
    markSpareRemarks();
    queueSave();
}

function stepItem(by) {
    const lines = sheetItems().map(i => i.lineNo);
    openItem(lines[(lines.indexOf(openLine) + by + lines.length) % lines.length]);
}

// ---------------------------------------------------------------- history: both documents under their container
function renderHistory(reports) {
    const groups = new Map();
    reports.forEach(r => groups.set(r.containerNumber, [...groups.get(r.containerNumber) ?? [], r]));
    $('#reportList').innerHTML = [...groups].map(([container, list]) => {
        const first = list[0];
        const sub = [t(first.direction === 'IMPORT' ? 'import' : 'export'), first.vesselName, first.customer].filter(Boolean).join(' · ');
        return `<li class="box">
            <div class="box-head"><span class="avatar ${first.direction === 'EXPORT' ? 'export' : ''}"><span class="msr">${first.direction === 'EXPORT' ? 'north_east' : 'south_west'}</span></span>
                <span class="l1" dir="ltr">${esc(container)}</span><span class="l2">${esc(sub)}</span></div>
            ${list.map(historyDocuments).join('')}</li>`;
    }).join('') || `<li class="empty">${esc(t('noReports'))}</li>`;
}

function historyDocuments(r) {
    const closed = r.status === 'CLOSED', s = r.sheet;
    const state = s && (s.completedItems === s.items ? 'done' : s.actual ? 'started' : 'none');
    return (s ? `<button type="button" class="doc" data-id="${r.id}" data-view="sheet" data-state="${state}"><span class="msr">dashboard</span><span class="dn">${esc(t('sheetTally'))}</span>
            <span class="dp" dir="ltr">${s.completedItems}/${s.items}</span><span class="bar"><i style="width:${percent(s.actual, s.declared)}%"></i></span></button>` : '')
        + `<button type="button" class="doc" data-id="${r.id}" data-view="report"><span class="msr">assignment</span><span class="dn">${esc(t('tallyReport'))}<small>${esc(r.unloadingDate ?? '')}</small></span>
            <span class="chip ${closed ? 'closed' : 'draft'}">${esc(t(closed ? 'closed' : 'draft'))}</span></button>`;
}

function initSheet() {
    $('#docTabs').addEventListener('click', e => { const b = e.target.closest('[data-view]'); if (b) setDocView(b.dataset.view); });
    $('#reportList').addEventListener('click', e => { const b = e.target.closest('.doc'); if (b) open(Number(b.dataset.id), b.dataset.view); });
    $('#shCards').addEventListener('click', e => {
        const line = Number(e.target.closest('[data-line]')?.dataset.line);
        if (!line) return;
        if (e.target.closest('.q-one')) countLoad(line, 1);
        else if (e.target.closest('.q-all')) countRest(line);
        else if (e.target.closest('.ic-main')) openItem(line);
    });
    $('#shFilters').addEventListener('click', e => { const b = e.target.closest('[data-filter]'); if (b) { sheetFilter = b.dataset.filter; updateSheet(); } });
    $('#btnToReport').onclick = () => { setDocView('report'); $('#btnClose').scrollIntoView({block: 'center'}); };

    const dialog = $('#itemDialog');
    dialog.addEventListener('click', e => { if (e.target === dialog) dialog.close(); });
    $('#btnItemClose').onclick = () => dialog.close();
    $('#btnItemPrev').onclick = () => stepItem(-1);
    $('#btnItemNext').onclick = () => stepItem(1);
    $('#itMinus').onclick = () => { $('#itQty').value = Math.max(1, (Number($('#itQty').value) || 1) - 1); };
    $('#itPlus').onclick = () => { $('#itQty').value = (Number($('#itQty').value) || 0) + 1; };
    $('#itAddForm').addEventListener('submit', e => { e.preventDefault(); countLoad(openLine, Math.floor(Number($('#itQty').value))); $('#itQty').value = 1; });
    $('#itRest').onclick = () => countRest(openLine);
    $('#itLoads').addEventListener('click', e => {
        const c = e.target.closest('.load-chip')?.dataset.c;
        if (c === undefined) return;
        $(`[data-c="${c}"]`, reportRow(openLine)).value = '';
        recalc();
        queueSave();
    });
    $('#itTypes').addEventListener('click', e => {
        const b = e.target.closest('[data-type]');
        if (!b) return;
        $('[data-f=packageType]', reportRow(openLine)).value = b.dataset.type;
        renderItemDialog();
        queueSave();
    });
    $('#itDamage').addEventListener('change', e => setDamage(openLine, e.target.value.trim()));
    $('#itPhoto').onclick = async () => { await flushSave(); pickPhoto(true, openLine); };
    $('#itPhotos').addEventListener('click', e => {
        const p = photos.find(x => x.id === Number(e.target.closest('[data-photo]')?.dataset.photo));
        if (p) openViewer(p);
    });
    document.addEventListener('languagechange', () => { renderSheet(); if (dialog.open) openItem(openLine); });
}
