'use strict';

/*
 * "Load Sheet Tally": one click for the sample container, or any other sheet - the paper itself (photos / PDF), the
 * container details and the items (typed, or pasted from Excel). How sheets will really arrive is still open; whatever
 * it is will POST the same JSON to /api/v1/sheets.
 */

const SHEETS = '/api/v1/sheets';
const MAX_SHEET_ITEMS = 15;                 // the tally report form has 15 lines
const LOAD_HEADER = [['containerNumber', 'containerNo', 20], ['containerLength', 'containerLength', 10], ['manifest', 'manifest', 50], ['declaredSeal', 'declaredSeal', 50],
    ['vesselName', 'vesselName', 80], ['voyage', 'voyage', 17], ['loadingPort', 'loadingPort', 50], ['shipAgent', 'shipAgent', 100], ['mainForwarder', 'mainForwarder', 100],
    ['internalFile', 'internalFile', 50], ['agentDeal', 'agentDeal', 50], ['barcode', 'barcodeText', 60]];
const LOAD_COLUMNS = [['itemRef', 'itemRef', 50], ['marks', 'marks', 255], ['declared', 'declared'], ['weightKg', 'weightKg'], ['volumeM3', 'volumeM3'],
    ['goods', 'goods', 255], ['consignee', 'consignee', 150], ['forwarder', 'forwarder', 100]];
const LOAD_NUMBERS = new Set(['declared', 'weightKg', 'volumeM3']);

let loadFiles = [];

/** ISO 6346: the last digit of a container number checks the rest. null = not a full number yet. */
function containerCheck(text) {
    const c = text.toUpperCase().replace(/[^A-Z0-9]/g, '');
    if (!/^[A-Z]{4}\d{7}$/.test(c)) return null;
    const value = ch => /\d/.test(ch) ? Number(ch) : (n => n + Math.floor((n - 1) / 10))(ch.charCodeAt(0) - 55);   // 11, 22, 33 are skipped
    const sum = [...c.slice(0, 10)].reduce((s, ch, i) => s + value(ch) * 2 ** i, 0);
    return sum % 11 % 10 === Number(c[10]);
}

const parseNumber = v => { const s = String(v ?? '').replace(/[,\s]/g, ''); return s === '' ? null : Number(s); };

function openLoader() {
    closeDrawerOnMobile();
    loadFiles = [];
    $('#loadForm').reset();
    $('#ldItems').innerHTML = '';
    for (let i = 0; i < 3; i++) addLoadRow();
    renderLoadFiles();
    renderLoadTotals();
    renderContainerCheck();
    $('#loadDialog').showModal();
}

function buildLoader() {
    $('#ldHeader').innerHTML = LOAD_HEADER.map(([name, key, max]) =>
        `<div class="field outlined${name === 'containerNumber' ? ' required' : ''}"><input name="${name}" maxlength="${max}" placeholder=" " dir="auto" autocomplete="off"><label data-i18n="${key}"></label></div>`).join('');
    $('#ldHead').innerHTML = '<th></th>' + LOAD_COLUMNS.map(([, key]) => `<th data-i18n="${key}"></th>`).join('') + '<th></th>';
}

function addLoadRow() {
    if ($('#ldItems').children.length >= MAX_SHEET_ITEMS) { snack(t('maxItems', MAX_SHEET_ITEMS), true); return null; }
    $('#ldItems').insertAdjacentHTML('beforeend', '<tr><td class="n"></td>' + LOAD_COLUMNS.map(([name, key, max]) =>
        `<td class="c-${name}"><input data-k="${name}" ${max ? `maxlength="${max}"` : 'inputmode="decimal"'} dir="auto" autocomplete="off" aria-label="${esc(t(key))}"></td>`).join('')
        + `<td><button type="button" class="icon-btn small-icon ld-del" aria-label="${esc(t('deleteRow'))}"><span class="msr">close</span></button></td></tr>`);
    numberLoadRows();
    return $('#ldItems').lastElementChild;
}

const numberLoadRows = () => [...$('#ldItems').children].forEach((tr, i) => { tr.firstElementChild.textContent = i + 1; });

/** Rows copied from Excel: filled from the cell that was clicked, to the right and down. */
function pasteRows(e) {
    const cell = e.target.closest('input[data-k]');
    const text = e.clipboardData?.getData('text') ?? '';
    if (!cell || !/[\t\n]/.test(text.trim())) return;
    e.preventDefault();
    const first = LOAD_COLUMNS.findIndex(([name]) => name === cell.dataset.k);
    let tr = cell.closest('tr');
    for (const row of text.replace(/\r/g, '').replace(/\n+$/, '').split('\n')) {
        tr ??= addLoadRow();
        if (!tr) break;
        const inputs = tr.querySelectorAll('input');
        row.split('\t').forEach((v, i) => { if (inputs[first + i]) inputs[first + i].value = v.trim(); });
        tr = tr.nextElementSibling;
    }
    renderLoadTotals();
}

function readLoadItems() {
    return [...$('#ldItems').children].map(tr => {
        const item = {};
        tr.querySelectorAll('input').forEach(i => { item[i.dataset.k] = LOAD_NUMBERS.has(i.dataset.k) ? parseNumber(i.value) : i.value.trim() || null; });
        return item;
    }).filter(item => Object.values(item).some(v => v !== null));
}

function renderLoadTotals() {
    const items = readLoadItems(), sum = k => items.reduce((s, i) => s + (i[k] || 0), 0);
    $('#ldTotals').textContent = `${items.length} ${t('items')} · ${num(sum('declared'))} ${t('declared')} · ${num(sum('weightKg'))} kg · ${num(sum('volumeM3'), 2)} m³`;
}

function renderContainerCheck() {
    const ok = containerCheck($('#loadForm').elements.containerNumber.value), el = $('#ldCheck');
    el.hidden = ok === null;
    el.className = `ld-check ${ok ? 'ok' : 'bad'}`;
    el.innerHTML = `<span class="msr">${ok ? 'verified' : 'warning'}</span>${esc(t(ok ? 'checkOk' : 'checkBad'))}`;
}

function addLoadFiles(files) {
    for (const f of files) {
        if (f.type === 'application/pdf' && f.size > 8 * 1024 * 1024) snack(t('fileTooBig', f.name), true);
        else loadFiles.push(f);
    }
    renderLoadFiles();
}

function renderLoadFiles() {
    $('#ldFiles').innerHTML = loadFiles.map((f, i) => `<span class="file-chip"><span class="msr">${f.type === 'application/pdf' ? 'picture_as_pdf' : 'image'}</span><span dir="auto">${esc(f.name)}</span>
        <button type="button" data-file="${i}" aria-label="${esc(t('delete'))}"><span class="msr">close</span></button></span>`).join('');
}

/** Photos are shrunk on the device first (still sharp enough to read the small print); a PDF goes as it is. */
async function uploadSheetFile(sheetId, file) {
    const fd = new FormData();
    if (file.type === 'application/pdf') fd.append('file', file, file.name);
    else fd.append('file', await shrinkImage(file, 2400, 0.85), file.name.replace(/\.\w+$/, '') + '.jpg');
    const res = await fetch(`${SHEETS}/${sheetId}/documents`, {method: 'POST', body: fd, credentials: 'same-origin',
        headers: {'X-XSRF-TOKEN': decodeURIComponent(csrfToken() ?? ''), 'Accept-Language': lang}});
    if (!res.ok) throw new Error((await res.json().catch(() => null))?.detail || `HTTP ${res.status}`);
}

async function showLoaded(report, failed = 0) {
    $('#loadDialog').close();
    sheetKey = '';
    fillForm(report);
    setDocView('sheet');
    saveState(null);
    failed ? snack(t('docsFailed', failed), true) : snack(t('sheetLoaded'));
    await loadList().catch(() => {});
}

async function loadDemoSheet() {
    $('#btnDemo').disabled = true;
    try {
        await flushSave();
        await showLoaded(await api(`${SHEETS}/demo`, {method: 'POST'}));
    } catch (e) { snack(e.message, true); } finally { $('#btnDemo').disabled = false; }
}

async function submitSheet(e) {
    e.preventDefault();
    const f = e.target, items = readLoadItems(), container = f.elements.containerNumber;
    container.closest('.field').classList.toggle('invalid', !container.value.trim());
    if (!container.value.trim()) { container.focus(); return snack(t('containerRequired'), true); }
    const bad = [...$('#ldItems').querySelectorAll('tr')].map(tr => [...tr.querySelectorAll('input')]).filter(r => r.some(i => i.value.trim()))
        .flat().filter(i => {
            const n = LOAD_NUMBERS.has(i.dataset.k) ? parseNumber(i.value) : 0;
            const wrong = i.dataset.k === 'declared' ? !(Number.isInteger(n) && n > 0) : Number.isNaN(n) || n < 0;
            i.classList.toggle('bad', wrong);
            return wrong;
        });
    if (!items.length || bad.length) { (bad[0] ?? $('#ldItems input[data-k=declared]')).focus(); return snack(t('needItem'), true); }
    const body = {items};
    LOAD_HEADER.forEach(([name]) => { body[name] = f.elements[name].value.trim() || null; });
    $('#btnCreateSheet').disabled = true;
    try {
        await flushSave();
        const report = await api(SHEETS, {method: 'POST', body: JSON.stringify(body)});
        let failed = 0;
        for (const file of loadFiles) {
            try { await uploadSheetFile(report.sheet.id, file); } catch (err) { failed++; }
        }
        await showLoaded(report, failed);
    } catch (err) {
        snack(err.message, true);
    } finally { $('#btnCreateSheet').disabled = false; }
}

function initSheetLoader() {
    buildLoader();
    const drop = $('#ldDrop'), input = $('#ldInput'), dialog = $('#loadDialog');
    $('#btnLoadSheet').onclick = openLoader;
    $('#btnDemo').onclick = loadDemoSheet;
    $('#btnLoadClose').onclick = () => dialog.close();
    $('#btnAddItem').onclick = () => addLoadRow()?.querySelector('input').focus();
    $('#loadForm').addEventListener('submit', submitSheet);
    $('#loadForm').elements.containerNumber.addEventListener('input', renderContainerCheck);
    $('#ldItems').addEventListener('input', renderLoadTotals);
    $('#ldItems').addEventListener('paste', pasteRows);
    $('#ldItems').addEventListener('click', e => {
        const b = e.target.closest('.ld-del');
        if (b) { b.closest('tr').remove(); numberLoadRows(); renderLoadTotals(); }
    });
    drop.onclick = () => input.click();
    input.addEventListener('change', () => { addLoadFiles([...input.files]); input.value = ''; });
    ['dragover', 'dragleave', 'drop'].forEach(type => drop.addEventListener(type, e => {
        e.preventDefault();
        drop.classList.toggle('over', type === 'dragover');
        if (type === 'drop') addLoadFiles([...e.dataTransfer.files].filter(f => f.type === 'application/pdf' || f.type.startsWith('image/')));
    }));
    $('#ldFiles').addEventListener('click', e => {
        const b = e.target.closest('[data-file]');
        if (b) { loadFiles.splice(Number(b.dataset.file), 1); renderLoadFiles(); }
    });
    document.addEventListener('languagechange', () => { renderLoadTotals(); renderContainerCheck(); });
}
