// Target Report (design 20/40), Pending review (23/70), Not admitted notice (58), Deleted record (69),
// Drop Pin (21/28–31), Submitted (22) and the Comments sheet (33).
import {
  html, raw, render, ic, get, post, put, del, $, toast, toastError, showFormError, clearFormErrors, busy,
  confirmDialog, openSheet, notice, levelChip, chip, ago, dateTime, shortDate, days, readPhoto, currentPosition,
  ApiError, loadFailed,
} from '../core.js';
import { t } from '../i18n.js';
import { createMap } from '../map.js';
import { loadBarangays, placeAt, outlineOf, centerOf } from '../places.js';
import {
  state, go, topbar, wireBack, bottomNav, photo, reactionCount, taggedNames, placeFields, catLabel, backTo, updateText,
  beforeAfter, homeHash, handleTag,
} from './shared.js';
import { proofItem } from './official.js';

// ---------------------------------------------------------------- reactions & comments (shared with the feed)

/** Toggles the "React" heart and returns the updated report summary. */
export async function toggleReaction(id) {
  return (await post(`/api/reports/${id}/reactions`, { type: 'HELPFUL' })).report;
}

/** Comment sheet (design 33). onChange(count) runs after a comment is added or removed. */
export async function commentsSheet(id, onChange) {
  let r;
  try { r = (await get(`/api/reports/${id}`)).report; } catch (err) { toastError(err); return; }
  const list = () => (r.comments.length ? r.comments.map((c) => html`<div class="comment">
      <strong>${c.author}${handleTag(c.authorHandle)}</strong><p>${c.text}</p>
      <div class="tiny"><span>${ago(c.createdAt)}</span>${c.canDelete ? html`<button type="button" data-del="${c.id}">${t('delete')}</button>` : ''}</div>
    </div>`) : html`<p class="small muted">${t('noComments')}</p>`);
  const { sheet } = openSheet(html`
    <div class="sheet-head"><h2 id="c-title">${t('commentsN', { n: r.commentCount })}</h2>
      <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
    <p class="small muted" style="margin:8px 0 20px">${r.title} · #${r.code}</p>
    <div id="c-list">${list()}</div>
    <form class="composer" novalidate>
      <div class="grow" data-field="text"><label class="sr-only" for="c-text">${t('commentPh')}</label>
        <input class="input" id="c-text" name="text" placeholder="${t('commentPh')}" maxlength="${state.config.limits.comment}" autocomplete="off"></div>
      <button class="btn btn-primary" type="submit">${t('send')}</button>
    </form>`, { label: t('comments') });

  const refresh = async () => {
    r = (await get(`/api/reports/${id}`)).report;
    render($('#c-list', sheet), list());
    $('#c-title', sheet).textContent = t('commentsN', { n: r.commentCount });
    onChange?.(r.commentCount);
  };
  const form = $('form', sheet);
  form.addEventListener('input', () => clearFormErrors(form));
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    busy(form.querySelector('[type=submit]'), async () => {
      try {
        await post(`/api/reports/${id}/comments`, { text: form.elements.text.value });
        form.reset();
        await refresh();
      } catch (err) { showFormError(form, err); }
    });
  });
  $('#c-list', sheet).addEventListener('click', async (e) => {
    const b = e.target.closest('[data-del]');
    if (!b) return;
    try { await del(`/api/comments/${b.dataset.del}`); await refresh(); } catch (err) { toastError(err); }
  });
}

// ---------------------------------------------------------------- detail

const kindAt = (r, kind) => r.updates.find((u) => u.kind === kind)?.at;

function timeline(r) {
  const prog = r.progress !== 'OPEN';
  const steps = [
    [t('tlSubmitted'), true, dateTime(r.createdAt)],
    [t('tlReview'), r.verifiedAt > 0, r.verifiedAt ? `${t('verified')} · ${shortDate(r.verifiedAt)}` : t('tlForAssessment')],
    [t('inProgress'), prog, prog ? shortDate(kindAt(r, 'PROGRESS') || r.updatedAt) : t('tlAwaiting')],
    [r.progress === 'NOT_RESOLVED' ? t('notResolved') : t('resolved'), r.progress === 'RESOLVED',
      r.resolvedAt ? `${shortDate(r.resolvedAt)}${r.resolvedBy ? ' · ' + r.resolvedBy.name : ''}`
        : r.proofWaiting ? t('tlProofReview') : r.progress === 'NOT_RESOLVED' ? t('tlProofDeclined') : t('tlNotYet')],
  ];
  return html`<ul class="timeline">${steps.map(([label, done, meta]) => html`<li class="${done ? 'done' : ''}"><span>${label}</span><span>${meta}</span></li>`)}</ul>`;
}

/** "Latest update" card (design 40): the newest progress note with the verification history underneath. */
function latestUpdate(r) {
  const u = [...r.updates].reverse().find((x) => ['PROGRESS', 'RESOLVED', 'EDITED', 'PROOF', 'NOT_RESOLVED'].includes(x.kind));
  if (!u) return '';
  return html`<section class="card update-card mt-lg">
    <div class="when">${t('latestUpdate')} · ${dateTime(u.at)}</div>
    <div class="who">${r.resolvedBy?.name || r.tagged[0]?.name || t('moderator')}</div>
    <p class="what">${updateText(u)}</p>
    <div class="hist">${r.verifiedAt ? html`✓ ${t('verified')} · ${shortDate(r.verifiedAt)}<br>` : ''}◷ ${t('tlSubmitted')} · ${dateTime(r.createdAt)}</div>
  </section>`;
}

function newsBlock(r) {
  return html`<section class="box news">
    <p class="caps">${t('newsLinks')}</p>
    ${r.newsLinks.map((n) => html`<div class="row between"><a href="${/^https?:\/\//i.test(n.url) ? n.url : '#'}" target="_blank" rel="noopener noreferrer nofollow">${n.title}</a>
      ${n.canRemove ? html`<button class="link small muted" type="button" data-remove-news="${n.id}">${t('remove')}</button>` : ''}</div>`)}
    <form id="news-form" novalidate>
      <div data-field="url"><input class="input sm" name="url" type="url" placeholder="${t('newsUrlPh')}" maxlength="500" aria-label="URL"></div>
      <div class="row"><div class="grow" data-field="title"><input class="input sm" name="title" placeholder="${t('newsTitlePh')}" maxlength="120" aria-label="${t('newsTitlePh')}"></div>
        <button class="btn btn-secondary btn-sm" style="width:auto" type="submit">${t('share')}</button></div>
    </form>
  </section>`;
}

/** The reporter can edit and delete their report; the admin can only delete it (QA, Josh: admins do not edit reports). */
function ownerLinks(r) {
  if (!r.canEdit && !r.canDelete) return '';
  const admin = state.user.isAdmin && !r.isOwner;
  return html`<div class="owner-actions">
    ${r.canEdit ? html`<a class="link small" href="#/report/${r.id}/edit">${ic('edit', 16)} ${t('edit')}</a>` : ''}
    ${admin ? html`<a class="link small danger" href="#/admin/delete/${r.id}">${ic('trash', 16)} ${t('delete')}</a>`
      : html`<button class="link small danger" type="button" id="delete">${ic('trash', 16)} ${t('delete')}</button>`}
  </div>`;
}

/** Proof photos this viewer may see: approved ones for everyone; the admin and the official also see the rest. */
function proofBlock(r) {
  const list = [...(r.proofs || [])].reverse();
  if (!list.length) return '';
  return html`<h2 class="block-title">${t('proofOfRepair')}</h2><div class="list">${list.map(proofItem)}</div>`;
}

function verifiedBody(r) {
  const long = r.level === 'LONG_UNRESOLVED';
  return html`
    ${r.afterPhotoUrl ? beforeAfter(r, 'xl') : photo(r, 'xl')}
    <h1 class="title">${r.title}</h1>
    <div class="loc">${ic('pin', 16)}<span>${r.locationText}</span></div>
    <div class="detail-chips">${levelChip(r)}
      <span class="days-chip ${long ? '' : 'neutral'}">${ic('clock', 16)}${days(r.ageDays)}</span></div>
    ${r.notResolvedReason ? html`<div class="mt">${notice(t('notResolvedWhy', { reason: r.notResolvedReason }))}</div>` : ''}
    <h2 class="block-title">${t('whatReported')}</h2>
    <p class="body-text">${r.description}</p>
    ${r.tagged.length ? html`<div class="box"><p class="caps">${t('taggedOfficials')}</p><div class="val">${taggedNames(r)}</div></div>` : ''}
    <h2 class="block-title">${t('reportTimeline')}</h2>
    ${timeline(r)}
    ${latestUpdate(r)}
    ${proofBlock(r)}
    <div class="actions-row" style="margin-top:16px">
      <button class="act" type="button" id="react" aria-pressed="${r.myReactions.length > 0}">${ic('heart', 18, 'class="heart"')}<span>${t('reactN', { n: reactionCount(r) })}</span></button>
      <button class="act" type="button" id="comments">${ic('message', 18, 'class="bubble"')}<span>${t('commentN', { n: r.commentCount })}</span></button>
    </div>
    <div class="views">${ic('eye', 14)}${t('viewsUpdated', { n: r.views, date: shortDate(r.updatedAt) })}</div>
    ${newsBlock(r)}`;
}

function pendingBody(r) {
  return html`
    <h1 class="title">${t('pendingReview')}</h1>
    <p class="subtitle">${t('reportRef', { code: r.code })}</p>
    <div style="margin-top:24px">${photo(r, 'xl')}</div>
    <h2 class="title" style="font-size:22px;margin-top:20px">${r.title}</h2>
    <div class="loc">${ic('pin', 16)}<span>${r.locationText}</span></div>
    <section class="card" style="margin-top:20px;display:flex;gap:12px">
      ${ic('pin', 24, 'style="color:var(--muted)"')}
      <div><div class="h15">${t('pendingAdminReview')}</div><p class="desc" style="margin-top:4px">${t('pendingBody')}</p>
        <p class="desc" style="margin-top:8px;color:var(--heading)">${t('inboxUpdate')}</p></div></section>
    <h2 class="block-title" style="margin-top:28px">${t('yourDescription')}</h2>
    <p class="body-text">${r.description}</p>`;
}

function rejectedBody(r) {
  const at = kindAt(r, 'REJECTED') || r.updatedAt;
  return html`
    <h1 class="title">${r.title}</h1><p class="subtitle">${t('reportRef', { code: r.code })}</p>
    <div style="margin-top:24px">${notice(t('reportNotAdmitted'))}</div>
    ${photo(r, 'md')}
    <section class="card mt">
      <div class="h17">${r.rejectReason || t('reportNotAdmitted')}</div>
      <p class="desc">${t('notAdmittedBody')}</p>
      <p class="meta" style="margin-top:12px">${t('admin')} · ${dateTime(at)}</p>
      <p class="desc" style="color:var(--heading)">${t('nextStep')}</p>
    </section>`;
}

function deletedBody(r) {
  const u = [...r.updates].reverse().find((x) => x.kind === 'DELETED');
  return html`
    <h1 class="title">${r.title}</h1><p class="subtitle">${t('reportRef', { code: r.code })}</p>
    <section class="card event mt-lg">
      <div class="kind">⊖  ${t('deleted')} · ${ago(r.deletedAt || r.updatedAt)}</div>
      <div class="h17">${u ? updateText(u) : t('deletedNote')}</div>
    </section>
    <section class="card mt">
      <div class="h17">#${r.code} · ${r.title}</div>
      <div class="meta-row">${chip('grey', t('deleted'))}</div>
      <p class="desc">${t('archivedBody')}</p>
    </section>`;
}

/** Admin Mode's next step for this report, by where it is in the flow. */
function adminActions(r) {
  if (!state.user.isAdmin) return '';
  const btn = (href, key, cls = 'btn-primary') => html`<a class="btn ${cls}" href="${href}">${t(key)}</a>`;
  switch (r.stage) {
    case 'PENDING': return btn(`#/admin/review/${r.id}`, 'reviewReport');
    case 'VERIFIED': return btn(`#/admin/assign/${r.id}`, 'assignStart');
    case 'IN_PROGRESS': return r.proofWaiting ? btn(`#/admin/proof/${r.id}`, 'reviewProof')
      : btn(`#/admin/not-resolved/${r.id}`, 'markNotResolved', 'btn-secondary'); // the assignment is fixed while in progress
    case 'RESOLVED': return btn(`#/admin/not-resolved/${r.id}`, 'reopenNotResolved', 'btn-secondary');
    case 'NOT_RESOLVED': return btn(`#/admin/assign/${r.id}`, 'assignMore', 'btn-secondary');
    default: return '';
  }
}

export async function reportView(root, { params, query }) {
  let r;
  try {
    r = (await get(`/api/reports/${params.id}`)).report;
  } catch (err) {
    render(root, html`<main class="page">${topbar()}<div id="failed">${err instanceof ApiError && err.status === 404
      ? html`<div class="empty"><h1 class="h17">${t('notFound')}</h1></div>` : ''}</div>${bottomNav('')}</main>`);
    wireBack(root);
    // Offline or a server problem is not "not found": say so and offer to load it again.
    if (!(err instanceof ApiError && err.status === 404)) loadFailed($('#failed', root), err, () => reportView(root, { params, query }));
    return;
  }
  // One way back (QA): the bottom button names the screen the report was opened from.
  const back = backTo(query.from);
  const body = { VERIFIED: verifiedBody, PENDING: pendingBody, REJECTED: rejectedBody, DELETED: deletedBody }[r.status](r);

  render(root, html`<main class="page detail">
    ${topbar(null)}<div class="detail-body">${body}</div>
    <div class="btn-stack mt-lg">
      ${adminActions(r)}
      ${r.assignedToMe ? html`<a class="btn btn-primary" href="#/task/${r.id}">${t('openTask')}</a>` : ''}
      <button class="btn btn-secondary" type="button" data-back="${back.href}">${back.label}</button>
    </div>
    ${ownerLinks(r)}
    ${bottomNav('')}
  </main>`);
  wireBack(root);

  const reload = () => reportView(root, { params, query });
  $('#react', root)?.addEventListener('click', async (e) => {
    const b = e.currentTarget;
    try {
      const fresh = await toggleReaction(r.id);
      b.setAttribute('aria-pressed', String(fresh.myReactions.length > 0));
      b.querySelector('span').textContent = t('reactN', { n: reactionCount(fresh) });
    } catch (err) { toastError(err); }
  });
  $('#comments', root)?.addEventListener('click', () => commentsSheet(r.id, (n) => {
    $('#comments span', root).textContent = t('commentN', { n });
  }));
  $('#delete', root)?.addEventListener('click', async () => {
    const ok = await confirmDialog({ title: t('confirmDelete'), body: t('confirmDeleteBody'), confirm: t('delete') });
    if (!ok) return;
    try {
      await del(`/api/reports/${r.id}`);
      toast(t('deletedToast'));
      go('#/account/reports');
    } catch (err) { toastError(err); }
  });

  const news = $('#news-form', root);
  news?.addEventListener('input', () => clearFormErrors(news));
  news?.addEventListener('submit', (e) => {
    e.preventDefault();
    busy(news.querySelector('[type=submit]'), async () => {
      try {
        await post(`/api/reports/${r.id}/news`, { url: news.elements.url.value, title: news.elements.title.value });
        reload();
      } catch (err) { showFormError(news, err); }
    });
  });
  root.querySelectorAll('[data-remove-news]').forEach((b) => b.addEventListener('click', async () => {
    try { await del(`/api/reports/${r.id}/news/${b.dataset.removeNews}`); reload(); } catch (err) { toastError(err); }
  }));
}

// ---------------------------------------------------------------- Drop Pin / edit

/**
 * Street and barangay for a map point, looked up by the server (OpenStreetMap). Resolves to null when it
 * cannot be told (offline, lookup off), so the resident simply types it. Nearby points share one lookup.
 */
const places = new Map();
export function lookupPlace(p) {
  if (!state.config.geocode) return Promise.resolve(null);
  const key = p.lat.toFixed(4) + ',' + p.lng.toFixed(4);
  if (!places.has(key)) {
    places.set(key, get(`/api/geocode/reverse?lat=${p.lat.toFixed(6)}&lng=${p.lng.toFixed(6)}`).catch(() => {
      places.delete(key);   // try again next time
      return null;
    }));
  }
  return places.get(key);
}

/** Map sheet behind the location's pin button: tap to place, or use the device location. Shows the address found. */
function placementSheet(start, onConfirm) {
  let point = start.picked ? start : null;
  const { sheet, close } = openSheet(html`
    <div class="sheet-head"><h2>${t('setLocation')}</h2>
      <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
    <p class="small muted" style="margin:8px 0 16px">${t('tapToPlace')}</p>
    <div class="pick-wrap"><div class="pick-map" id="pick"></div>
      <div class="zoom" role="group" aria-label="Zoom">
        <button type="button" id="zoom-in" aria-label="${t('zoomIn')}">${ic('plus', 20)}</button>
        <button type="button" id="zoom-out" aria-label="${t('zoomOut')}">${ic('minus', 20)}</button>
      </div></div>
    <p class="pick-address" id="pick-address" aria-live="polite">${ic('pin', 16)}<span>${point ? '' : t('tapToPlace')}</span></p>
    <button class="btn btn-quiet btn-sm" type="button" id="here">${ic('locate', 18)}${t('useCurrent')}</button>
    <button class="btn btn-primary mt" type="button" id="confirm" ${point ? '' : raw('disabled')}>${t('confirmLocation')}</button>`,
  { label: t('setLocation'), onClose: () => map.destroy() });
  // The address under the map follows the pin; only the newest lookup may write it.
  let seq = 0;
  const address = $('#pick-address span', sheet);
  async function describe(p) {
    const mine = ++seq;
    const list = await loadBarangays();
    if (mine !== seq) return;
    const local = placeAt(list, p.lat, p.lng);
    map.setOutline(local.barangay ? outlineOf(list, local.barangay) : []);
    address.classList.toggle('place-warn', local.known && !local.inArea);
    if (local.known && !local.inArea) { address.textContent = t('pinOutsideCity'); return; }
    address.textContent = local.barangay ? 'Brgy. ' + local.barangay + ' · ' + t('lookingUp') : t('lookingUp');
    const place = await lookupPlace(p);
    if (mine !== seq) return;
    address.textContent = place?.label || (local.barangay ? 'Brgy. ' + local.barangay : !place ? t('placeUnknown') : !place.inArea ? t('placeOutside') : t('placeUnknown'));
  }
  const pick = (p) => { point = p; map.setPicker(p); $('#confirm', sheet).disabled = false; describe(p); };
  const map = createMap($('#pick', sheet), { center: start, zoom: 17, label: t('tapToPlace'), onMapClick: pick });
  if (point) { map.setPicker(point); describe(point); }
  $('#zoom-in', sheet).addEventListener('click', () => map.zoomIn());
  $('#zoom-out', sheet).addEventListener('click', () => map.zoomOut());
  $('#here', sheet).addEventListener('click', (e) => busy(e.currentTarget, async () => {
    try {
      const here = await currentPosition();
      map.focus(here.lat, here.lng, 18);
      pick(here);
    } catch (err) { toast(err.message || t('locationFailed'), 'error'); }
  }));
  $('#confirm', sheet).addEventListener('click', () => { onConfirm(point); close(); });
}

/**
 * Before a new pin is sent: open reports of the same hazard within a few metres (QA: duplicate reports).
 * Resolves true to submit anyway, false to stop. Someone else's report still in review shows no details.
 */
const dupChip = (s) => (s.status === 'VERIFIED' ? chip('green', t('verified'), 'sm') : chip('pending', t('pending'), 'sm'));
function duplicateSheet(similar) {
  return new Promise((resolve) => {
    let answer = false;
    const { sheet, close } = openSheet(html`
      <div class="sheet-head"><h2>${t('dupTitle')}</h2>
        <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
      <p class="small muted" style="margin:8px 0 12px">${t('dupLead', { n: similar.length })}</p>
      <div class="list">${similar.map((s) => (s.id
        ? html`<a class="option dup" href="#/report/${s.id}?from=${s.mine ? 'mine' : 'map'}" data-close>
            <span class="grow"><strong>#${s.code} · ${s.title}</strong><small>${s.locationText}</small>
            <small>${t('metersAway', { n: s.meters })}${s.mine ? ' · ' + t('yourReport') : ''}</small></span>${dupChip(s)}</a>`
        : html`<div class="option dup"><span class="grow"><strong>${t('dupPrivate')}</strong>
            <small>${t('metersAway', { n: s.meters })}</small></span>${dupChip(s)}</div>`))}</div>
      <p class="fine" style="margin-top:12px">${t('dupHint')}</p>
      <div class="btn-stack mt">
        <button class="btn btn-primary" type="button" id="dup-send">${t('dupSubmitAnyway')}</button>
        <button class="btn btn-secondary" type="button" data-close>${t('cancel')}</button>
      </div>`, { label: t('dupTitle'), onClose: () => resolve(answer) });
    $('#dup-send', sheet).addEventListener('click', () => { answer = true; close(); });
  });
}

/** Drop Pin drafts (QA suggestion): what was typed is kept on this device until it is sent or discarded. */
const draftKey = () => 'pp-draft-' + state.user.id;
function readDraft() {
  try { return JSON.parse(localStorage.getItem(draftKey()) || 'null'); } catch { return null; }
}
const clearDraft = () => localStorage.removeItem(draftKey());

/**
 * "Tag an official" sheet: the captain of the pinned barangay first, then the city offices and the other captains,
 * with a filter for the long list.
 */
async function officialsSheet(selected, barangay, onDone) {
  let officials;
  try { officials = (await get('/api/officials')).officials; } catch (err) { toastError(err); return; }
  const chosen = new Set(selected);
  const captain = officials.find((o) => o.barangay && o.barangay === barangay);
  const option = (o, note = '') => html`<button class="option" type="button" data-id="${o.id}" data-name="${o.name.toLowerCase()}" aria-pressed="${chosen.has(o.id)}">
      <span class="grow">${o.name}<small>${note || o.position}</small></span>
      <span class="box-ico">${ic(chosen.has(o.id) ? 'check' : 'plus', 20)}</span></button>`;
  const { sheet, close } = openSheet(html`
    <div class="sheet-head"><h2>${t('tagOfficial')}</h2>
      <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
    <p class="small muted" style="margin:8px 0 8px">${t('tagOfficialLead')}</p>
    <label class="sr-only" for="o-filter">${t('filterOfficialsPh')}</label>
    <input class="input" id="o-filter" type="search" placeholder="${t('filterOfficialsPh')}" autocomplete="off" style="margin-bottom:8px">
    <div id="o-list">
      ${captain ? html`<p class="caps">${t('suggestedForBrgy', { brgy: barangay })}</p>${option(captain, t('captainOfBrgy', { brgy: barangay }))}` : ''}
      <p class="caps">${t('cityOffices')}</p>${officials.filter((o) => !o.barangay).map((o) => option(o))}
      <p class="caps">${t('barangayCaptains')}</p>${officials.filter((o) => o.barangay && o !== captain).map((o) => option(o))}
    </div>
    <button class="btn btn-primary mt-lg" type="button" id="done">${t('done')}</button>`, { label: t('tagOfficial') });
  $('#o-filter', sheet).addEventListener('input', (e) => {
    const q = e.target.value.trim().toLowerCase();
    sheet.querySelectorAll('#o-list [data-name]').forEach((b) => { b.hidden = q && !b.dataset.name.includes(q); });
  });
  $('#o-list', sheet).addEventListener('click', (e) => {
    const b = e.target.closest('[data-id]');
    if (!b) return;
    const id = Number(b.dataset.id);
    if (chosen.has(id)) chosen.delete(id); else chosen.add(id);
    b.setAttribute('aria-pressed', String(chosen.has(id)));
    render(b.querySelector('.box-ico'), ic(chosen.has(id) ? 'check' : 'plus', 20));
  });
  $('#done', sheet).addEventListener('click', () => {
    onDone(officials.filter((o) => chosen.has(o.id)));
    close();
  });
}

export async function reportFormView(root, { params }) {
  const cfg = state.config;
  const editing = Boolean(params.id);
  // Admins and officials see the map in view mode: only residents drop pins.
  if (!editing && !state.user.isResident) { toast(t('viewOnlyDrop')); go(homeHash()); return; }
  let existing = null;
  if (editing) {
    try { existing = (await get(`/api/reports/${params.id}`)).report; } catch (err) { toastError(err); go('#/map'); return; }
    if (!existing.canEdit) { go(`#/report/${params.id}`); return; }
  }
  // A new pin picks up where an unsent one stopped (the photo is not kept: it is too large to store).
  const draft = editing ? null : readDraft();
  let point = existing ? { lat: existing.lat, lng: existing.lng } : draft?.point || null;
  let category = existing?.category || draft?.category || null;
  let tagged = existing?.tagged || draft?.tagged || [];
  let photoData = null;
  let photoState = existing?.photoUrl ? { kind: 'existing' } : { kind: 'empty' };

  render(root, html`<main class="page drop">
    ${topbar()}
    <form novalidate id="report-form">
      <h1 class="title">${editing ? t('editTitle') : t('dropTitle')}</h1>
      <p class="subtitle" style="margin:2px 0 14px">${t('dropLead')}</p>
      ${draft ? html`<p class="draft-note" id="draft-note">${ic('file', 16)}<span class="grow">${t('draftRestored', { when: ago(draft.at) })}</span>
        <button class="link small" type="button" id="discard-draft">${t('discardDraft')}</button></p>` : ''}
      <span data-msg hidden></span>
      <div class="field" data-field="location">
        <span class="label">${t('location')}</span>
        <button class="row-btn" type="button" id="place">${ic('pin', 18, 'style="color:var(--accent)"')}
          <span class="grow" id="place-hint">${point ? t('pinPlaced') : t('pinNotPlacedAuto')}</span>${ic('chevron', 18)}</button>
        <div class="hint" id="fill-note" aria-live="polite"></div>
      </div>
      ${placeFields({ label: t('streetAndBarangay'), street: existing?.street || draft?.street || '', barangay: existing?.barangay || draft?.barangay || state.user.barangay || '', streetPh: t('locationPh') })}
      <div class="field" data-field="description">
        <label class="label" for="description">${t('description')}</label>
        <textarea class="textarea" id="description" name="description" maxlength="${cfg.limits.description}" placeholder="${t('descriptionPh')}">${existing?.description || draft?.description || ''}</textarea>
      </div>
      <div class="field" data-field="category">
        <span class="label" id="cat-label">${t('hazardType')}</span>
        <div class="hazards" role="radiogroup" aria-labelledby="cat-label">${cfg.categories.map((c) => html`
          <button class="chip" type="button" role="radio" data-cat="${c.value}" aria-pressed="${c.value === category}" aria-checked="${c.value === category}">${catLabel(c.value)}</button>`)}</div>
        <div data-field="customHazard" id="custom-wrap" style="margin-top:10px" ${category === 'OTHER' ? '' : 'hidden'}>
          <label class="sr-only" for="customHazard">${t('customHazard')}</label>
          <input class="input" id="customHazard" name="customHazard" maxlength="${cfg.limits.title}" placeholder="${t('customHazardPh')}"
            value="${category === 'OTHER' ? (existing ? existing.title : draft?.customHazard || '') : ''}">
        </div>
      </div>
      <div class="field" data-field="officials">
        ${existing?.officialsLocked ? html`<div class="row-btn static"><span class="grow ellipsis" id="tag-label"></span>${ic('lock', 16)}</div>
          <div class="hint">${t('officialsLocked')}</div>`
        : html`<button class="row-btn" type="button" id="tag"><span class="grow ellipsis" id="tag-label"></span><span class="muted">${t('optional')}</span>${ic('chevron', 18)}</button>
        <div class="hint" id="captain-note" aria-live="polite"></div>`}
      </div>
      <div class="field" data-field="photo">
        <div class="label-row"><span class="label">${editing ? t('replacePhoto') : t('photo')}</span><span class="hint">${t('photoRule')}</span></div>
        <div id="photo-box"></div>
        <input type="file" id="photo-input" accept="image/jpeg,image/png" hidden>
      </div>
      <p class="privacy">${t('privacyWarn')}</p>
      <button class="btn btn-primary btn-md" type="submit">${editing ? t('saveChanges') : t('submit')}</button>
    </form>
    ${bottomNav(editing ? '' : 'drop')}
  </main>`);
  wireBack(root);

  const form = $('#report-form', root);
  function saveDraft() {
    if (editing) return;
    const f = form.elements;
    const d = { at: Date.now(), point, category, tagged, street: f.street.value, barangay: f.barangay.value,
      description: f.description.value, customHazard: f.customHazard.value };
    const empty = !point && !category && !tagged.length && !d.street.trim() && !d.description.trim() && !d.customHazard.trim();
    try { if (empty) clearDraft(); else localStorage.setItem(draftKey(), JSON.stringify(d)); } catch { /* storage full or off */ }
  }
  form.addEventListener('input', saveDraft);
  form.addEventListener('change', saveDraft);
  form.addEventListener('click', () => setTimeout(saveDraft));   // hazard chips
  $('#discard-draft', root)?.addEventListener('click', () => { clearDraft(); reportFormView(root, { params }); });
  if (draft && point) $('#place-hint', root).textContent = t('pinPlaced');
  const drawTags = () => { $('#tag-label', root).textContent = tagged.length ? tagged.map((o) => o.name).join(' · ') : t('tagOfficial'); };
  drawTags();

  // ---- tag the barangay captain of the pinned place (QA): added for the barangay picked or filled in from the pin,
  // swapped when the barangay changes, and never forced back once the resident removes it.
  let captains = [];
  const captainsReady = get('/api/officials').then((d) => { captains = d.officials.filter((o) => o.barangay); }).catch(() => {});
  let autoCaptain = null;
  const declined = new Set();
  function suggestCaptain() {
    if (existing?.officialsLocked) return; // verified reports keep their officials
    const b = form.elements.barangay.value;
    const cap = captains.find((o) => o.barangay === b);
    if (autoCaptain && autoCaptain.id !== cap?.id) {
      tagged = tagged.filter((o) => o.id !== autoCaptain.id);
      autoCaptain = null;
    }
    if (cap && !declined.has(cap.id) && !tagged.some((o) => o.id === cap.id)) {
      tagged = [...tagged, { id: cap.id, name: cap.name, barangay: cap.barangay }];
      autoCaptain = cap;
    }
    $('#captain-note', root).textContent = autoCaptain ? t('captainTagged', { name: autoCaptain.name, brgy: b }) : '';
    drawTags();
    saveDraft();
  }
  form.elements.barangay.addEventListener('change', suggestCaptain);
  form.elements.barangay.addEventListener('change', async () => {
    const note = $('#fill-note', root);
    const chosen = form.elements.barangay.value;
    if (!point || !chosen) return;
    const local = placeAt(await loadBarangays(), point.lat, point.lng);
    const wrong = local.known && local.inArea && !local.acceptable.includes(chosen);
    note.classList.toggle('place-warn', wrong);
    note.textContent = wrong ? t('pinNotInBrgy', { brgy: chosen, there: local.barangay || '—' }) : '';
  });

  // ---- location
  // Placing the pin fills in the street and barangay; the resident can still correct either.
  async function fillFrom(p) {
    const note = $('#fill-note', root);
    note.classList.remove('place-warn');
    note.textContent = t('lookingUp');
    const local = placeAt(await loadBarangays(), p.lat, p.lng);
    if (p !== point) return;
    if (local.known && !local.inArea) {
      note.classList.add('place-warn');
      note.textContent = t('pinOutsideCity');
      return;
    }
    const looked = await lookupPlace(p);
    if (p !== point) return;   // the pin moved again meanwhile
    const place = local.barangay
      ? { street: looked?.street || null, barangay: local.barangay, inArea: true }
      : looked;
    if (!place) { note.textContent = t('fillManual'); return; }
    if (place.street) form.elements.street.value = place.street;
    if (place.barangay) form.elements.barangay.value = place.barangay;
    for (const name of ['street', 'barangay']) {
      const el = form.elements[name];
      el.classList.remove('autofilled');
      void el.offsetWidth;   // restart the highlight
      if ((name === 'street' && place.street) || (name === 'barangay' && place.barangay)) el.classList.add('autofilled');
    }
    note.textContent = !place.inArea ? t('placeOutside')
      : place.street && place.barangay ? t('fillDone') : t('fillPartial');
    clearFormErrors(form);
    if (place.barangay) { await captainsReady; suggestCaptain(); }
  }
  const openPlacement = async () => placementSheet(
    point ? { ...point, picked: true }
      : centerOf(await loadBarangays(), form.elements.barangay.value) || { lat: cfg.map.lat, lng: cfg.map.lng },
    (p) => { point = p; $('#place-hint', root).textContent = t('pinPlaced'); clearFormErrors(form); saveDraft(); fillFrom(p); });
  $('#place', root).addEventListener('click', openPlacement);

  // ---- hazard type chips (single choice)
  root.querySelectorAll('[data-cat]').forEach((b) => b.addEventListener('click', () => {
    category = b.dataset.cat;
    root.querySelectorAll('[data-cat]').forEach((x) => {
      x.setAttribute('aria-pressed', String(x === b));
      x.setAttribute('aria-checked', String(x === b));
    });
    // "Other": type the hazard yourself (QA: hazard type open to any kind of hazard).
    $('#custom-wrap', root).hidden = category !== 'OTHER';
    if (category === 'OTHER') $('#customHazard', root).focus();
    clearFormErrors(form);
  }));

  $('#tag', root)?.addEventListener('click', () => officialsSheet(tagged.map((o) => o.id), form.elements.barangay.value, (list) => {
    if (autoCaptain && !list.some((o) => o.id === autoCaptain.id)) {
      declined.add(autoCaptain.id);
      autoCaptain = null;
      $('#captain-note', root).textContent = '';
    }
    tagged = list;
    drawTags();
    saveDraft();
  }));

  // ---- photo: empty -> uploading -> uploaded, or invalid
  const box = $('#photo-box', root);
  const input = $('#photo-input', root);
  const mb = (n) => (n < 1048576 ? Math.max(1, Math.round(n / 1024)) + ' KB' : (n / 1048576).toFixed(1) + ' MB');
  function drawPhoto() {
    const s = photoState;
    if (s.kind === 'uploading') {
      render(box, html`<div class="upload" style="padding:10px 16px">${ic('upload', 20, 'style="color:var(--accent)"')}
        <div class="grow"><strong class="ellipsis">${t('uploadingFile', { name: s.name })}</strong><small>${t('uploadingPct', { n: s.pct })}</small>
        <div class="track"><span style="width:${s.pct}%"></span></div></div></div>`);
    } else if (s.kind === 'done') {
      render(box, html`<div class="upload"><img src="${photoData}" alt="">
        <div class="grow"><strong class="ellipsis">${s.name}</strong><small>${t('uploadedSize', { size: mb(s.size) })}</small></div>
        <span class="ok">${ic('check', 18)}</span>
        <button class="remove" type="button" id="photo-remove" aria-label="${t('removePhoto')}">${ic('x', 18)}</button></div>`);
      $('#photo-remove', root).addEventListener('click', () => { photoData = null; input.value = ''; photoState = { kind: 'empty' }; drawPhoto(); });
    } else {
      const invalid = s.kind === 'invalid';
      render(box, html`<button class="dropzone ${invalid ? 'invalid' : ''}" type="button" id="dropzone">
        ${ic(invalid ? 'warning' : 'camera', 22)}<span><strong>${invalid ? t('invalidPhoto') : t('takePhoto')}</strong>
        <small>${invalid ? s.message : s.kind === 'existing' ? t('keepPhoto') : t('photoHint')}</small></span></button>`);
      const dz = $('#dropzone', root);
      dz.addEventListener('click', () => input.click());
      dz.addEventListener('dragover', (e) => { e.preventDefault(); dz.classList.add('drag'); });
      dz.addEventListener('dragleave', () => dz.classList.remove('drag'));
      dz.addEventListener('drop', (e) => { e.preventDefault(); dz.classList.remove('drag'); takeFile(e.dataTransfer.files[0]); });
    }
  }
  async function takeFile(file) {
    if (!file) return;
    photoState = { kind: 'uploading', name: file.name, pct: 0 };
    drawPhoto();
    try {
      const data = await readPhoto(file, cfg.limits.photoBytes);
      for (const pct of [34, 68, 100]) {   // brief progress so the state is visible, as in the design
        photoState.pct = pct;
        drawPhoto();
        await new Promise((ok) => setTimeout(ok, 120));
      }
      photoData = data;
      photoState = { kind: 'done', name: file.name, size: file.size };
      clearFormErrors(form);
    } catch (err) {
      photoData = null;
      photoState = { kind: 'invalid', message: err.message };
    }
    drawPhoto();
  }
  input.addEventListener('change', () => takeFile(input.files[0]));
  drawPhoto();

  form.addEventListener('input', () => clearFormErrors(form));
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    // The server checks the fields in form order, so the first problem from the top is the one shown.
    const keepTitle = existing && category === existing.category && category !== 'OTHER';
    const body = {
      street: form.elements.street.value,
      barangay: form.elements.barangay.value,
      description: form.elements.description.value,
      category,
      customHazard: category === 'OTHER' ? form.elements.customHazard.value : undefined,
      title: keepTitle ? existing.title : category && category !== 'OTHER' ? catLabel(category) : undefined,
      officials: tagged.map((o) => o.id),
      lat: point?.lat,
      lng: point?.lng,
      photo: photoData,
    };
    busy(form.querySelector('[type=submit]'), async () => {
      try {
        if (editing) {
          await put(`/api/reports/${params.id}`, body);
          toast(t('saved'));
          go(`#/report/${params.id}`);
        } else {
          // The server checks the form first; only a valid report can come back as "already reported here?".
          let created;
          try {
            created = await post('/api/reports', body);
          } catch (err) {
            if (err.code !== 'POSSIBLE_DUPLICATE') throw err;
            if (!(await duplicateSheet(err.error.details || []))) return;
            created = await post('/api/reports', { ...body, confirmDuplicate: true });
          }
          clearDraft();
          go(`#/submitted/${created.report.id}`);
        }
      } catch (err) { showFormError(form, err); }
    });
  });
}

// ---------------------------------------------------------------- submitted confirmation

export async function submittedView(root, { params }) {
  let r;
  try { r = (await get(`/api/reports/${params.id}`)).report; } catch { go('#/map'); return; }
  render(root, html`<main class="page center">
    ${topbar('#/map')}
    <div class="success"><span>${ic('check', 30)}</span></div>
    <p class="eyebrow" style="font-size:10px">${t('thanksLooking')}</p>
    <h1 class="title pre" style="margin-top:10px;line-height:40px">${t('pinDropped')}</h1>
    <p class="small muted pre" style="margin:12px 0 18px">${t('inReview')}</p>
    ${chip('pending', t('pending'))}
    <div class="receipt" style="text-align:left"><strong>${r.title}</strong><span>#${r.code} · ${r.locationText}</span></div>
    <div class="btn-stack">
      <a class="btn btn-primary" href="#/map">${t('backToMap')}</a>
      <a class="btn btn-secondary" href="#/report/${r.id}?from=mine">${t('viewReport')}</a>
    </div>
    ${bottomNav('drop')}
  </main>`);
  wireBack(root);
}
