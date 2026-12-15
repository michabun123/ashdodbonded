'use strict';

/*
 * Reports saved on this device ("שמורים במכשיר").
 *  - "Save on device" keeps a copy only here (e.g. no signal in the container, or not ready to send).
 *    It reaches the server when the user presses Save, exports/shares it, or taps "send to server".
 *  - When Save fails because there is no network, the report is kept here automatically and sent
 *    as soon as the device is online again (auto = true).
 * Stored per user in localStorage (JSON of the report form, no photos), so it survives closing the app.
 * Loaded before app.js; uses its helpers ($, api, API, t, snack, me, current, readForm, fillForm, loadList) at call time.
 */

let localId = null;                 // device copy currently open in the form

const outboxKey = () => `sclad.outbox.${me?.username ?? '_'}`;
const outbox = () => JSON.parse(localStorage.getItem(outboxKey()) || '[]');

function writeOutbox(list) {
    try {
        localStorage.setItem(outboxKey(), JSON.stringify(list));
    } catch (e) {               // storage full (very unlikely: a report is a few KB)
        snack(e.message, true);
        return false;
    }
    renderOutbox();
    return true;
}

/** Keeps the form on this device. auto = saved because the network was down (sent automatically later). */
function saveLocal(auto = false) {
    if (current?.status === 'CLOSED') return false;
    const list = outbox();
    const id = localId ?? list.find(i => current && i.serverId === current.id)?.localId ?? `L${Date.now()}`;
    const item = {localId: id, serverId: current?.id ?? null, savedAt: new Date().toISOString(), auto,
        error: null, body: readForm(), sheet: current?.sheet ?? null};
    const at = list.findIndex(i => i.localId === id);
    at >= 0 ? list.splice(at, 1, item) : list.unshift(item);
    if (!writeOutbox(list)) return false;
    localId = id;
    renderStatusChip();
    snack(t(auto ? 'savedOffline' : 'savedOnDevice'));
    return true;
}

function dropLocal(id) {
    writeOutbox(outbox().filter(i => i.localId !== id));
    if (localId === id) { localId = null; renderStatusChip(); }
}

/** Opens a device copy in the form; a copy of a server report keeps its id, so Save updates that report. */
function openLocal(item) {
    closeDrawerOnMobile();
    const server = item.serverId ? {id: item.serverId, status: 'DRAFT', containerNumber: item.body.containerNumber, sheet: item.sheet} : null;
    fillForm(server, item.body);
    localId = item.localId;
    renderStatusChip();
    highlightActive();
}

/** Sends one device copy to the server. Returns the saved report, or throws. */
async function pushLocal(item) {
    const body = JSON.stringify(item.body);
    const saved = item.serverId
        ? await api(`${API}/${item.serverId}`, {method: 'PUT', body})
        : await api(API, {method: 'POST', body});
    writeOutbox(outbox().filter(i => i.localId !== item.localId));
    if (localId === item.localId) {           // it is open: show the server version (id, totals, status)
        localId = null;
        fillForm(saved);
    }
    return saved;
}

let syncing = false;
/** Sends device copies: only the automatic (offline) ones unless all = true. */
async function syncOutbox(all = false) {
    if (syncing || !me || !navigator.onLine) return;
    syncing = true;
    let sent = 0;
    try {
        for (const item of outbox().filter(i => all || i.auto)) {
            try {
                await pushLocal(item);
                sent++;
            } catch (e) {
                if (e.offline) break;                                   // still no network: try later
                writeOutbox(outbox().map(i => i.localId === item.localId ? {...i, error: e.message} : i));
            }
        }
    } finally {
        syncing = false;
    }
    if (sent) {
        snack(t('syncedN', sent));
        loadList().catch(() => {});
    }
}

function renderOutbox() {
    const list = outbox();
    $('#deviceBox').hidden = list.length === 0;
    $('#deviceCount').textContent = list.length;
    const ul = $('#deviceList');
    ul.innerHTML = '';
    list.forEach(item => {
        const b = item.body;
        const li = document.createElement('li');
        li.className = 'local' + (item.localId === localId ? ' active' : '');
        li.innerHTML = `
            <span class="avatar local"><span class="msr">smartphone</span></span>
            <span class="l1"></span>
            <span class="chip"></span>
            <span class="l2"></span>
            <span class="local-acts">
                <button type="button" class="icon-btn small-icon up"><span class="msr">cloud_upload</span></button>
                <button type="button" class="icon-btn small-icon danger del"><span class="msr">delete</span></button>
            </span>`;
        $('.l1', li).textContent = b.containerNumber || t('noContainer');
        const chip = $('.chip', li);
        chip.className = 'chip ' + (item.error ? 'error' : item.auto ? 'pending' : 'local');
        chip.textContent = item.error ? t('errorChip') : t(item.auto ? 'pendingChip' : 'localChip');
        if (item.error) chip.title = item.error;
        const when = new Date(item.savedAt).toLocaleString(lang === 'he' ? 'he-IL' : lang, {dateStyle: 'short', timeStyle: 'short'});
        $('.l2', li).textContent = [item.serverId ? `#${item.serverId}` : null, b.vesselName, when].filter(Boolean).join(' · ');
        const up = $('.up', li), del = $('.del', li);
        up.title = t('sendToServer');
        del.title = t('deleteLocal');
        up.onclick = async e => {
            e.stopPropagation();
            try { await pushLocal(item); snack(t('saved')); loadList().catch(() => {}); }
            catch (err) {
                writeOutbox(outbox().map(i => i.localId === item.localId ? {...i, error: err.offline ? null : err.message} : i));
                snack(err.message, true);
            }
        };
        del.onclick = e => {
            e.stopPropagation();
            if (confirm(t('confirmDeleteLocal'))) dropLocal(item.localId);
        };
        li.onclick = () => openLocal(item);
        ul.appendChild(li);
    });
}

function initOutbox() {
    $('#btnSaveLocal').onclick = () => {
        if (saveLocal(false)) closeDrawerOnMobile();
    };
    $('#btnSyncAll').onclick = () => syncOutbox(true);
    window.addEventListener('online', () => syncOutbox());
    document.addEventListener('languagechange', renderOutbox);
}
