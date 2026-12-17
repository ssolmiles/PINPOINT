// Officials (barangay captains and city offices): the reports tagged or assigned to them, starting work, and
// sending a proof photo once a hazard is fixed. The admin checks the proof before the report is resolved.
import {
  html, render, ic, get, post, $, toast, toastError, busy, showFormError, clearFormErrors, notice, levelChip, chip,
  dateTime, ago, days, readPhoto, loadFailed, pullToRefresh, refreshButton, ApiError, revealSelectedTab,
} from '../core.js';
import { t } from '../i18n.js';
import { state, go, subbar, pageHead, wireBack, bottomNav, emptyState, photo, beforeAfter, taggedNames } from './shared.js';

export const TASK_TABS = [['todo', 'taskTodo'], ['working', 'taskWorking'], ['review', 'taskReview'],
  ['notResolved', 'notResolved'], ['resolved', 'resolved']];

/** Which task tab a report sits in (same rule as the server). */
export function taskTab(r) {
  if (r.progress === 'RESOLVED') return 'resolved';
  if (r.progress === 'NOT_RESOLVED') return 'notResolved';
  if (r.proofWaiting) return 'review';
  return r.progress === 'IN_PROGRESS' ? 'working' : 'todo';
}

const place = (r) => (r.barangay ? `Brgy. ${r.barangay}` : r.locationText);

function taskCard(r) {
  const open = r.level !== 'RESOLVED';
  return html`<a class="card task-card" href="#/task/${r.id}">
    <span class="thumb">${r.photoUrl ? html`<img src="${r.photoUrl}" alt="" loading="lazy">` : ic('image', 22)}</span>
    <span class="grow">
      <span class="h15 ellipsis" style="display:block">${r.title}</span>
      <span class="meta" style="display:block;font-size:12px;margin-top:4px">#${r.code} · ${place(r)}</span>
      <span class="meta-row" style="margin-top:8px">${levelChip(r, 'sm')}
        <span class="open-days ${r.level === 'LONG_UNRESOLVED' ? 'red' : ''}">${open ? t('daysOpen', { d: days(r.ageDays) }) : t('resolvedIn', { n: r.ageDays })}</span></span>
      ${r.notResolvedReason ? html`<span class="small task-why">${r.notResolvedReason}</span>` : ''}
    </span>${ic('chevron', 18)}</a>`;
}

// ---------------------------------------------------------------- task list

export async function tasksView(root, { query }) {
  let tab = TASK_TABS.some(([v]) => v === query.tab) ? query.tab : ''; // empty: the server opens the first tab with work
  const o = state.user.official || {};
  render(root, html`<main class="page wide">
    <div class="head-row" style="margin-top:12px">${pageHead(t('tasksTitle'), `${o.name || ''} · ${o.position || ''}`)}<span id="refresh-slot"></span></div>
    <p class="small muted" style="margin:0 0 12px">${t('tasksLead')}</p>
    <div class="tabs scroll" role="group" id="tabs" aria-label="${t('filter')}"></div>
    <p class="fine" style="margin:0 0 12px" id="tab-hint"></p>
    <div class="list" id="items"><div class="page-loading">…</div></div>
    ${bottomNav('tasks')}
  </main>`);
  const items = $('#items', root);
  async function load() {
    let data;
    try { data = await get('/api/official/tasks?tab=' + tab); } catch (err) { loadFailed(items, err, load); return; }
    tab = data.tab;
    $('#tab-hint', root).textContent = t('taskHint_' + tab);
    render($('#tabs', root), TASK_TABS.map(([v, key]) => html`<button class="tab" type="button" data-tab="${v}" aria-pressed="${v === tab}">
      ${t(key)} · ${data.counts[v]}</button>`));
    revealSelectedTab($('#tabs', root));
    root.querySelectorAll('[data-tab]').forEach((b) => b.addEventListener('click', () => go('#/tasks?tab=' + b.dataset.tab)));
    render(items, data.reports.length ? data.reports.map(taskCard) : emptyState(tab === 'resolved' ? 'trophy' : 'check', t('taskEmpty_' + tab)));
  }
  $('#refresh-slot', root).replaceWith(refreshButton(load));
  pullToRefresh(root, load);
  await load();
}

// ---------------------------------------------------------------- one task

const PROOF_CHIP = { SUBMITTED: ['pending', 'proofInReview'], APPROVED: ['green', 'proofApproved'], DECLINED: ['red', 'proofDeclined'] };

/** One proof photo with its note and the admin's answer. Shared with the admin's review page. */
export function proofItem(p) {
  const [kind, key] = PROOF_CHIP[p.status];
  return html`<section class="card proof-item">
    ${p.photoUrl ? html`<a href="${p.photoUrl}" target="_blank" rel="noopener"><img src="${p.photoUrl}" alt="${t('proofPhoto')}" loading="lazy"></a>` : ''}
    <div class="grow">
      <div class="row between"><strong class="small">${p.official}</strong>${chip(kind, t(key), 'sm')}</div>
      ${p.note ? html`<p class="desc" style="margin-top:6px">“${p.note}”</p>` : ''}
      ${p.reviewNote ? html`<p class="small task-why">${t('adminSaid', { reason: p.reviewNote })}</p>` : ''}
      <div class="tiny muted" style="margin-top:6px">${t('sentAt', { when: dateTime(p.submittedAt) })}${p.sample ? ' · ' + t('sampleData') : ''}</div>
    </div></section>`;
}

function statusCard(r) {
  const tab = taskTab(r);
  if (tab === 'resolved') {
    return html`<section class="card task-state ok">${ic('check', 22)}<div><div class="h15">${t('taskResolvedTitle')}</div>
      <p class="desc">${t('taskResolvedBody', { date: dateTime(r.resolvedAt) })}</p></div></section>`;
  }
  if (tab === 'review') {
    return html`<section class="card task-state wait">${ic('clock', 22)}<div><div class="h15">${t('taskReviewTitle')}</div>
      <p class="desc">${t('taskReviewBody')}</p></div></section>`;
  }
  if (tab === 'notResolved') {
    return html`${notice(t('taskNotResolvedTitle'))}
      <section class="card"><div class="h15">${r.notResolvedReason || t('notResolved')}</div><p class="desc">${t('taskNotResolvedBody')}</p></section>`;
  }
  return html`<section class="card task-state">${ic(tab === 'working' ? 'refresh' : 'alert', 22)}<div>
    <div class="h15">${t(tab === 'working' ? 'taskWorkingTitle' : 'taskTodoTitle')}</div>
    <p class="desc">${t(tab === 'working' ? 'taskWorkingBody' : 'taskTodoBody')}</p></div></section>`;
}

export async function taskView(root, { params }) {
  let r;
  try {
    r = (await get(`/api/official/reports/${params.id}`)).report;
  } catch (err) {
    if (err instanceof ApiError && (err.status === 404 || err.status === 403)) { toastError(err); go('#/tasks'); return; }
    render(root, html`<main class="page">${subbar('#/tasks')}<div id="failed"></div>${bottomNav('tasks')}</main>`);
    wireBack(root);
    loadFailed($('#failed', root), err, () => taskView(root, { params }));
    return;
  }
  const tab = taskTab(r);
  const canProof = tab === 'todo' || tab === 'working' || tab === 'notResolved';
  const proofs = [...(r.proofs || [])].reverse();
  render(root, html`<main class="page">
    ${subbar('#/tasks' + (tab === 'todo' ? '' : '?tab=' + tab))}
    ${pageHead(r.title, `#${r.code} · ${place(r)}`)}
    ${r.afterPhotoUrl ? beforeAfter(r, 'xl') : photo(r, 'xl')}
    <div class="detail-chips" style="margin-top:12px">${levelChip(r)}
      <span class="days-chip ${r.level === 'LONG_UNRESOLVED' ? '' : 'neutral'}">${ic('clock', 16)}${days(r.ageDays)}</span></div>
    <div class="loc">${ic('pin', 16)}<span>${r.locationText}</span></div>
    <p class="body-text" style="margin-top:12px">${r.description}</p>
    <p class="meta" style="font-size:12px;margin-top:8px">${t('reportedBy', { name: r.reporter, when: ago(r.createdAt) })}</p>
    ${r.tagged.length ? html`<div class="box"><p class="caps">${t('taggedOfficials')}</p><div class="val">${taggedNames(r)}</div></div>` : ''}
    <div class="mt">${statusCard(r)}</div>
    <div class="btn-stack mt">
      ${tab === 'todo' ? html`<button class="btn btn-secondary" type="button" id="start">${ic('refresh', 18)} ${t('startWork')}</button>` : ''}
      ${canProof ? html`<a class="btn btn-primary" href="#/task/${r.id}/proof">${ic('camera', 18)} ${t(tab === 'notResolved' ? 'uploadNewProof' : 'uploadProof')}</a>` : ''}
      <a class="btn btn-secondary" href="#/report/${r.id}?from=tasks">${t('openReportPage')}</a>
    </div>
    ${proofs.length ? html`<h2 class="section-title">${t('proofHistory')}</h2><div class="list">${proofs.map(proofItem)}</div>` : ''}
    ${bottomNav('tasks')}
  </main>`);
  wireBack(root);
  $('#start', root)?.addEventListener('click', (e) => busy(e.currentTarget, async () => {
    try {
      await post(`/api/official/reports/${r.id}/start`, {});
      toast(t('workStartedToast'));
      taskView(root, { params });
    } catch (err) { toastError(err); }
  }));
}

// ---------------------------------------------------------------- upload proof

export async function proofFormView(root, { params }) {
  let r;
  try { r = (await get(`/api/official/reports/${params.id}`)).report; } catch (err) { toastError(err); go('#/tasks'); return; }
  if (r.proofWaiting || r.progress === 'RESOLVED') { go(`#/task/${r.id}`); return; }
  let photoData = null;
  render(root, html`<main class="page">
    ${subbar(`#/task/${r.id}`)}
    ${pageHead(t('uploadProof'), `#${r.code} · ${r.title}`)}
    <form novalidate id="proof-form">
      <span data-msg hidden></span>
      <section class="card soft" style="margin-bottom:16px;display:flex;gap:12px">${ic('info', 20)}<p class="desc" style="margin:0">${t('proofRules')}</p></section>
      <div class="field" data-field="photo">
        <div class="label-row"><span class="label">${t('proofPhoto')}</span><span class="hint">${t('photoRule')}</span></div>
        <div id="photo-box"></div>
        <input type="file" id="photo-input" accept="image/jpeg,image/png" hidden>
      </div>
      <div class="field" data-field="note">
        <label class="label" for="note">${t('proofNote')}</label>
        <textarea class="textarea" id="note" name="note" maxlength="300" placeholder="${t('proofNotePh')}"></textarea>
      </div>
      <button class="btn btn-primary" type="submit">${t('sendProof')}</button>
      <a class="btn btn-secondary mt" href="#/task/${r.id}">${t('cancel')}</a>
    </form>
    ${bottomNav('tasks')}
  </main>`);
  wireBack(root);
  const form = $('#proof-form', root);
  const box = $('#photo-box', root);
  const input = $('#photo-input', root);
  function draw(mode, message = '') {
    if (mode === 'done') {
      render(box, html`<div class="upload"><img src="${photoData}" alt="">
        <div class="grow"><strong>${t('proofReady')}</strong><small>${t('proofReadyHint')}</small></div>
        <span class="ok">${ic('check', 18)}</span>
        <button class="remove" type="button" id="photo-remove" aria-label="${t('removePhoto')}">${ic('x', 18)}</button></div>`);
      $('#photo-remove', root).addEventListener('click', () => { photoData = null; input.value = ''; draw('empty'); });
      return;
    }
    const invalid = mode === 'invalid';
    render(box, html`<button class="dropzone ${invalid ? 'invalid' : ''}" type="button" id="dropzone">
      ${ic(invalid ? 'warning' : 'camera', 22)}<span><strong>${invalid ? t('invalidPhoto') : t('takeProofPhoto')}</strong>
      <small>${invalid ? message : t('photoHint')}</small></span></button>`);
    const dz = $('#dropzone', root);
    dz.addEventListener('click', () => input.click());
    dz.addEventListener('dragover', (e) => { e.preventDefault(); dz.classList.add('drag'); });
    dz.addEventListener('dragleave', () => dz.classList.remove('drag'));
    dz.addEventListener('drop', (e) => { e.preventDefault(); dz.classList.remove('drag'); take(e.dataTransfer.files[0]); });
  }
  async function take(file) {
    if (!file) return;
    try {
      photoData = await readPhoto(file, state.config.limits.photoBytes);
      clearFormErrors(form);
      draw('done');
    } catch (err) {
      photoData = null;
      draw('invalid', err.message);
    }
  }
  input.addEventListener('change', () => take(input.files[0]));
  draw('empty');
  form.addEventListener('input', () => clearFormErrors(form));
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    busy(form.querySelector('[type=submit]'), async () => {
      try {
        await post(`/api/official/reports/${r.id}/proof`, { note: form.elements.note.value, photo: photoData });
        toast(t('proofSentToast'));
        go(`#/task/${r.id}`);
      } catch (err) { showFormError(form, err); }
    });
  });
}
