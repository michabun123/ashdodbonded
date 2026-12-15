'use strict';

/*
 * Damage photos ("תמונות נזק"). A photo is taken with the phone camera (or picked from the gallery), shrunk on the
 * device to at most 1600 px JPEG (~300 KB, no EXIF/GPS data) and uploaded to the saved report, optionally for a line
 * of the remarks table. PDF and Word exports add a photo page.
 * Loaded before app.js; uses its helpers ($, API, api, t, snack, current, persist, csrfToken) only at call time.
 */

let photos = [];
let photoLine = null;          // remarks line the next photo belongs to (null = general)
let viewing = null;            // photo open in the viewer

const photoUrl = p => `${API}/${current.id}/photos/${p.id}/image`;
const photoLabel = p => p.lineNo ? `${t('lineShort')} ${p.lineNo}` : t('generalPhoto');

async function loadPhotos() {
    photos = [];
    if (current) {
        try { photos = await api(`${API}/${current.id}/photos`); } catch (e) { /* offline: none shown */ }
    }
    renderPhotos();
}

function renderPhotos() {
    const strip = $('#photoStrip');
    const readonly = form.classList.contains('readonly');
    strip.innerHTML = '';
    if (!photos.length) {
        strip.innerHTML = `<div class="photo-empty"><span class="msr">add_a_photo</span><span></span></div>`;
        strip.lastElementChild.lastElementChild.textContent = t('noPhotos');
    }
    photos.forEach(p => {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'photo-tile';
        b.innerHTML = `<img loading="lazy" alt=""><span class="photo-tag"></span>`;
        b.firstElementChild.src = photoUrl(p);
        b.firstElementChild.alt = [photoLabel(p), p.caption].filter(Boolean).join(' · ');
        b.lastElementChild.textContent = photoLabel(p);
        b.onclick = () => openViewer(p);
        strip.appendChild(b);
    });
    $('#photoCount').textContent = photos.length;
    document.querySelectorAll('.photo-add').forEach(btn => btn.disabled = readonly);
    // camera badge on each remarks row: how many photos that line already has
    document.querySelectorAll('#remarksBody tr').forEach(tr => {
        const line = Number($('[data-f=lineNo]', tr).value);
        const n = photos.filter(p => p.lineNo === line).length;
        const badge = $('.cam-badge', tr);
        if (badge) { badge.textContent = n || ''; badge.hidden = !n; }
    });
    renderSheet();
}

function pickPhoto(capture, lineNo = null) {
    if (form.classList.contains('readonly')) return;
    photoLine = lineNo;
    (capture ? $('#photoCamera') : $('#photoGallery')).click();
}

/** Shrink on the device: max 1600 px, JPEG 82 %. Drawing to a canvas also drops EXIF (GPS) data. */
async function shrinkImage(file, max = 1600, quality = 0.82) {
    let source;
    try {
        source = await createImageBitmap(file, {imageOrientation: 'from-image'});
    } catch (e) {
        source = await new Promise((resolve, reject) => {
            const img = new Image();
            img.onload = () => resolve(img);
            img.onerror = () => reject(new Error(t('photoUnreadable')));
            img.src = URL.createObjectURL(file);
        });
    }
    const w = source.naturalWidth || source.width, h = source.naturalHeight || source.height;
    const scale = Math.min(1, max / Math.max(w, h));
    const canvas = document.createElement('canvas');
    canvas.width = Math.max(1, Math.round(w * scale));
    canvas.height = Math.max(1, Math.round(h * scale));
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#fff';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.drawImage(source, 0, 0, canvas.width, canvas.height);
    source.close?.();
    return new Promise((resolve, reject) =>
        canvas.toBlob(b => b ? resolve(b) : reject(new Error(t('photoUnreadable'))), 'image/jpeg', quality));
}

async function uploadPhoto(blob, lineNo) {
    const fd = new FormData();
    fd.append('file', blob, 'photo.jpg');
    if (lineNo) fd.append('lineNo', lineNo);
    const res = await fetch(`${API}/${current.id}/photos`, {method: 'POST', body: fd, credentials: 'same-origin',
        headers: {'X-XSRF-TOKEN': decodeURIComponent(csrfToken() ?? ''), 'Accept-Language': lang}});
    if (!res.ok) {
        const json = await res.json().catch(() => null);
        throw new Error(json?.detail || `HTTP ${res.status}`);
    }
    return res.json();
}

async function onPhotoFiles(input) {
    const files = [...input.files];
    input.value = '';
    if (!files.length) return;
    if (!(await persist())) return;                  // the report must exist (and the remark be saved) first
    let added = 0;
    for (const file of files) {
        snack(t('uploading'));
        try {
            await uploadPhoto(await shrinkImage(file), photoLine);
            added++;
        } catch (e) {
            snack(e.message, true);
            break;
        }
    }
    await loadPhotos();
    if (added) snack(t('photoAdded'));
}

function openViewer(p) {
    viewing = p;
    $('#viewerTitle').textContent = [photoLabel(p), p.caption].filter(Boolean).join(' · ');
    $('#viewerImg').src = photoUrl(p);
    $('#btnPhotoDelete').hidden = form.classList.contains('readonly');
    $('#photoViewer').showModal();
}

async function deleteViewedPhoto() {
    if (!viewing || !confirm(t('confirmDeletePhoto'))) return;
    try {
        await api(`${API}/${current.id}/photos/${viewing.id}`, {method: 'DELETE'});
        $('#photoViewer').close();
        await loadPhotos();
        snack(t('photoDeleted'));
    } catch (e) { snack(e.message, true); }
}

function initPhotos() {
    document.querySelectorAll('.photo-add').forEach(b => b.onclick = () => pickPhoto(!!b.dataset.capture));
    $('#photoCamera').addEventListener('change', e => onPhotoFiles(e.target));
    $('#photoGallery').addEventListener('change', e => onPhotoFiles(e.target));
    $('#btnViewerClose').onclick = () => $('#photoViewer').close();
    $('#btnPhotoDelete').onclick = deleteViewedPhoto;
    $('#photoViewer').addEventListener('click', e => { if (e.target.id === 'photoViewer') $('#photoViewer').close(); });
    document.addEventListener('languagechange', renderPhotos);
}
