// Admin Mode (design 54–63): verification queue, review, reject, block submissions, reports by user,
// edit, soft delete and the saved receipt.
import { html, render, ic, get, post, put, $, toastError, busy, onSubmit, notice, openSheet, dateTime, statusChip, chip } from '../core.js';
import { t } from '../i18n.js';
import { state, go, subbar, pageHead, wireBack, bottomNav, photo, emptyState } from './shared.js';

const brgy = (r) => (r.barangay ? `Brgy. ${r.barangay}` : r.locationText);
const IMAGE_CHECKS = ['checkClear', 'checkMatches', 'checkInArea', 'checkPrivate'];

function shell(root, { back = '#/admin', title, subtitle = '', body, nav = true }) {
  render(root, html`<main class="page ${nav ? '' : 'no-nav'}">${subbar(back)}${pageHead(title, subtitle)}${body}${nav ? bottomNav('account') : ''}</main>`);
  wireBack(root);
}

const field = (name, label, value = '', attrs = '') => html`<div class="field" data-field="${name}">
  <label class="label" for="${name}">${label}</label><input class="input" id="${name}" name="${name}" value="${value}" ${attrs}></div>`;

const done = (userId) => go('#/admin/saved' + (userId ? '?user=' + userId : ''));

async function load(id) {
  try { return await get(`/api/admin/reports/${id}`); } catch (err) { toastError(err); go('#/admin'); return null; }
}

// ---------------------------------------------------------------- queue (54)

export async function adminView(root, { query }) {
  const tab = query.tab === 'reviewed' ? 'reviewed' : 'pending';
  shell(root, {
    back: '#/account', title: t('adminMode'), subtitle: t('adminLead'),
    body: html`<div class="tabs" role="group" id="tabs"></div>
      <p class="small muted" style="margin:0 0 12px">${t('adminHint')}</p>
      <div class="list" id="items"><div class="page-loading">…</div></div>
      <button class="btn btn-secondary mt" type="button" id="by-user" hidden>${t('viewByUser')}</button>`,
  });
  let data;
  try { data = await get('/api/admin/queue'); } catch (err) { toastError(err); return; }
  render($('#tabs', root), html`
    <button class="tab" type="button" data-tab="pending" aria-pressed="${tab === 'pending'}">${t('pending')} · ${data.pending.length}</button>
    <button class="tab" type="button" data-tab="reviewed" aria-pressed="${tab === 'reviewed'}">${t('reviewed')}</button>`);
  root.querySelectorAll('[data-tab]').forEach((b) => b.addEventListener('click', () => go('#/admin' + (b.dataset.tab === 'reviewed' ? '?tab=reviewed' : ''))));
  const items = data[tab];
  render($('#items', root), items.length ? items.map((r) => html`<a class="card soft" style="display:block;color:inherit"
      href="${r.status === 'PENDING' ? `#/admin/review/${r.id}` : `#/report/${r.id}`}">
      <div class="h17">${r.title}</div><div class="meta" style="margin-top:8px;font-size:12px">#${r.code} · ${r.reporterName}</div>
      <div class="meta-row">${statusChip(r)}</div>
      <div class="meta" style="margin-top:12px;font-size:12px">${brgy(r)} · ${dateTime(r.createdAt)}</div></a>`)
    : emptyState('check', t(tab === 'pending' ? 'queueEmpty' : 'reviewedEmpty')));

  // "View reports by user": pick one of the people in this list.
  const people = [...new Map(items.map((r) => [r.ownerId, r.reporterName])).entries()];
  const btn = $('#by-user', root);
  btn.hidden = !people.length;
  btn.addEventListener('click', () => {
    openSheet(html`<div class="sheet-head"><h2>${t('viewByUser')}</h2>
      <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
      <div class="mt">${people.map(([id, name]) => html`<a class="option" href="#/admin/user/${id}" data-close>
        ${ic('user', 20)}<span class="grow">${name}</span>${ic('chevron', 18)}</a>`)}</div>`, { label: t('viewByUser') });
  });
}

// ---------------------------------------------------------------- review (55)

export async function reviewView(root, { params }) {
  const data = await load(params.id);
  if (!data) return;
  const { report: r, eligibility: el } = data;
  if (r.status !== 'PENDING') { go(`#/report/${r.id}`); return; }
  shell(root, {
    title: t('reviewTitle'), subtitle: `#${r.code} · ${t('pending')}`,
    body: html`${photo(r, 'lg')}
      <h2 class="title" style="font-size:20px;line-height:28px;margin-top:12px">${r.title}</h2>
      <p class="small muted" style="margin:12px 0">${r.locationText}</p>
      <p class="body-text" style="margin-bottom:12px">${r.description}</p>
      <section class="card"><div class="h15">${t('imageVerification')}</div>
        <ul class="check-list" id="image-checks">${IMAGE_CHECKS.map((k) => html`<li><label><input type="checkbox">${t(k)}</label></li>`)}</ul></section>
      <section class="card"><div class="h15">${t('userEligibility')}</div>
        <ul class="check-list">${el.checks.map((c) => html`<li class="${c.ok ? '' : 'bad'}">${ic(c.ok ? 'check' : 'x', 16)}${c.label}</li>`)}</ul>
        <div class="row between" style="margin-top:12px"><span class="meta" style="font-size:12px">${el.submitterName} · ${t('reportsN', { n: el.submitterReports })}</span>
          ${el.submitterId ? html`<a class="inline-link small" href="#/admin/block/${el.submitterId}?report=${r.id}">${el.submitterSuspended ? t('unblockUser') : t('blockUser')}</a>` : ''}</div>
      </section>
      ${el.eligible ? '' : html`<div class="mt">${notice(t('notEligible'))}</div>`}
      <div class="btn-stack mt">
        <button class="btn btn-primary" type="button" id="verify" disabled>${t('verifyReport')}</button>
        ${r.photoUrl ? html`<button class="btn btn-quiet btn-sm" type="button" id="verify-nophoto" disabled>${t('verifyNoPhoto')}</button>` : ''}
        <a class="btn btn-danger" href="#/admin/reject/${r.id}">${t('rejectReport')}</a>
      </div>`,
  });
  // Verify unlocks once every image check is ticked and the account is eligible.
  const boxes = [...root.querySelectorAll('#image-checks input')];
  const verify = [$('#verify', root), $('#verify-nophoto', root)].filter(Boolean);
  const sync = () => verify.forEach((b) => { b.disabled = !el.eligible || !boxes.every((x) => x.checked); });
  boxes.forEach((b) => b.addEventListener('change', sync));
  // Removing the photo is the fix when the photo itself fails the privacy check, so it only needs the first three.
  const noPhoto = $('#verify-nophoto', root);
  if (noPhoto) boxes.forEach((b) => b.addEventListener('change', () => { noPhoto.disabled = !el.eligible || !boxes.slice(0, 3).every((x) => x.checked); }));
  verify.forEach((b) => b.addEventListener('click', () => busy(b, async () => {
    try {
      await post(`/api/admin/reports/${r.id}/decision`, { decision: 'approve', removePhoto: b.id === 'verify-nophoto' });
      done(r.ownerId);
    } catch (err) { toastError(err); }
  })));
}

// ---------------------------------------------------------------- reject (56)

export async function rejectView(root, { params }) {
  const data = await load(params.id);
  if (!data) return;
  const r = data.report;
  shell(root, {
    back: `#/admin/review/${r.id}`, title: t('rejectTitle'), subtitle: `#${r.code} · ${r.title}`, nav: false,
    body: html`<form novalidate>
      <span data-msg hidden></span>
      ${notice(t('reportNotAdmitted'))}
      <section class="card" style="margin-bottom:16px"><div class="h17">${t('whyNotAdmitted')}</div><p class="desc">${t('whyNotAdmittedBody')}</p></section>
      ${field('reason', t('reason'), '', html`maxlength="200" placeholder="${t('reasonPh')}"`)}
      ${field('note', t('noteToReporter'), '', html`maxlength="200" placeholder="${t('notePh')}"`)}
      <button class="btn btn-danger" type="submit">${t('rejectNotify')}</button>
      <a class="btn btn-secondary mt" href="#/admin/review/${r.id}">${t('cancel')}</a>
    </form>`,
  });
  onSubmit($('form', root), async (f) => {
    await post(`/api/admin/reports/${r.id}/decision`, { decision: 'reject', reason: f.reason.value, note: f.note.value });
    done(r.ownerId);
  });
}

// ---------------------------------------------------------------- block submissions (57)

export async function blockView(root, { params, query }) {
  let data;
  try { data = await get(`/api/admin/users/${params.id}/reports`); } catch (err) { toastError(err); go('#/admin'); return; }
  const u = data.user;
  const back = query.report ? `#/admin/review/${query.report}` : `#/admin/user/${u.id}`;
  shell(root, {
    back, title: u.suspended ? t('unblockTitle') : t('blockTitle'), subtitle: t('blockLead'), nav: false,
    body: html`${u.suspended ? '' : notice(t('blockWarn'))}
      <section class="card" style="margin-bottom:16px">
        <div class="h17">${u.name}</div>
        <p class="desc">${u.suspended ? t('unblockBody') : t('blockBody')}</p>
        <p class="small" style="margin:12px 0 0;font-weight:600;color:var(--heading)">${t('blockReason', { n: data.reports.filter((r) => r.status === 'REJECTED').length })}</p>
        <p class="desc">${t('blockReview')}</p>
      </section>
      <button class="btn ${u.suspended ? 'btn-primary' : 'btn-danger'}" type="button" id="apply">${u.suspended ? t('unblockUser') : t('blockUser')}</button>
      <a class="btn btn-secondary mt" href="${back}">${t('cancel')}</a>`,
  });
  $('#apply', root).addEventListener('click', (e) => busy(e.currentTarget, async () => {
    try {
      await post(`/api/admin/users/${u.id}/suspend`, { suspended: !u.suspended });
      done(u.id);
    } catch (err) { toastError(err); }
  }));
}

// ---------------------------------------------------------------- reports by user (59)

export async function userReportsView(root, { params }) {
  let data;
  try { data = await get(`/api/admin/users/${params.id}/reports`); } catch (err) { toastError(err); go('#/admin'); return; }
  const { user: u, reports } = data;
  shell(root, {
    title: t('byUserTitle'), subtitle: t('byUserLead'),
    body: html`<section class="card">
        <div class="h17">${u.name}</div>
        <div class="meta" style="margin-top:8px;font-size:12px">${t('reportsN', { n: reports.length })}${u.barangay ? ` · Brgy. ${u.barangay}` : ''}</div>
        <div class="meta-row">${u.suspended ? chip('red', t('blocked')) : chip('green', t('active'))}
          ${u.isAdmin ? '' : html`<a class="inline-link small" href="#/admin/block/${u.id}">${u.suspended ? t('unblockUser') : t('blockUser')}</a>`}</div>
      </section>
      <h2 class="section-title">${t('reportHistory')}</h2>
      <div class="list">${reports.length ? reports.map((r) => html`<section class="card">
        <div class="h15">#${r.code} · ${r.title}</div>
        <div class="meta-row" style="margin-top:8px">${statusChip(r)}</div>
        <div class="row-actions">
          <a href="${r.status === 'PENDING' ? `#/admin/review/${r.id}` : `#/report/${r.id}`}">${t('review')}</a>
          ${r.status === 'DELETED' ? '' : html`<a href="#/admin/edit/${r.id}">${t('edit')}</a><a class="danger" href="#/admin/delete/${r.id}">${t('delete')}</a>`}
        </div></section>`) : emptyState('file', t('noReportsYet'))}</div>`,
  });
}

// ---------------------------------------------------------------- edit (60/61)

export async function editView(root, { params }) {
  const data = await load(params.id);
  if (!data) return;
  const r = data.report;
  const verified = r.status === 'VERIFIED';
  let progress = r.progress;
  const officials = verified ? (await get('/api/officials')).officials : [];
  const credited = r.resolvedBy?.id ?? r.tagged[0]?.id;
  shell(root, {
    back: 'history', title: t('editReportTitle'), subtitle: `#${r.code} · ${r.title}`, nav: false,
    body: html`<form novalidate>
      <span data-msg hidden></span>
      ${field('title', t('reportTitle'), r.title, html`maxlength="${state.config.limits.title}"`)}
      ${field('locationText', t('location'), r.locationText, html`maxlength="${state.config.limits.location}"`)}
      ${field('description', t('description'), r.description, html`maxlength="${state.config.limits.description}"`)}
      ${verified ? html`<span class="label">${t('reportStatusLabel')}</span>
        <div class="tabs" role="radiogroup" id="progress">${[['OPEN', 'pending'], ['IN_PROGRESS', 'inProgress'], ['RESOLVED', 'resolved']].map(([v, key]) => html`
          <button class="tab" type="button" role="radio" data-p="${v}" aria-pressed="${v === progress}" aria-checked="${v === progress}">${t(key)}</button>`)}</div>
        <div class="field" data-field="officialId" id="official-field" ${progress === 'RESOLVED' ? '' : 'hidden'}>
          <label class="label" for="officialId">${t('resolvedBy')}</label>
          <select class="input" id="officialId" name="officialId">${officials.map((o) => html`<option value="${o.id}" ${o.id === credited ? 'selected' : ''}>${o.name}</option>`)}</select>
        </div>` : ''}
      ${field('reason', t('editReason'), '', html`maxlength="200" placeholder="${t('editReasonPh')}"`)}
      <p class="fine" style="margin:-4px 0 16px">${t('editNote')}</p>
      <button class="btn btn-primary" type="submit">${t('saveChanges')}</button>
      <button class="btn btn-secondary mt" type="button" data-back="history">${t('cancel')}</button>
    </form>`,
  });
  root.querySelectorAll('[data-p]').forEach((b) => b.addEventListener('click', () => {
    progress = b.dataset.p;
    root.querySelectorAll('[data-p]').forEach((x) => { x.setAttribute('aria-pressed', String(x === b)); x.setAttribute('aria-checked', String(x === b)); });
    $('#official-field', root).hidden = progress !== 'RESOLVED';
  }));
  onSubmit($('form', root), async (f) => {
    await put(`/api/admin/reports/${r.id}`, {
      title: f.title.value, locationText: f.locationText.value, description: f.description.value, reason: f.reason.value,
      progress: verified ? progress : undefined,
      officialId: progress === 'RESOLVED' && f.officialId ? Number(f.officialId.value) : undefined,
    });
    done(r.ownerId);
  });
}

// ---------------------------------------------------------------- soft delete (62)

export async function deleteView(root, { params }) {
  const data = await load(params.id);
  if (!data) return;
  const r = data.report;
  shell(root, {
    back: 'history', title: t('deleteReportTitle'), subtitle: t('softDeleteLead'), nav: false,
    body: html`<form novalidate>
      <span data-msg hidden></span>
      ${notice(t('deleteWarn'))}
      <section class="card" style="margin-bottom:16px">
        <div class="h17">#${r.code} · ${r.title}</div>
        <p class="desc">${t('softDeleteBody')}</p>
        <p class="desc" style="color:var(--heading)">${t('softDeleteNotice')}</p>
      </section>
      ${field('reason', t('deleteReason'), '', html`maxlength="200" placeholder="${t('deleteReasonPh')}"`)}
      <button class="btn btn-danger" type="submit">${t('confirmSoftDelete')}</button>
      <button class="btn btn-secondary mt" type="button" data-back="history">${t('cancel')}</button>
    </form>`,
  });
  onSubmit($('form', root), async (f) => {
    await post(`/api/admin/reports/${r.id}/delete`, { reason: f.reason.value });
    done(r.ownerId);
  });
}

// ---------------------------------------------------------------- saved receipt (63)

export function savedView(root, { query }) {
  shell(root, {
    title: t('savedTitle'), subtitle: t('adminLead'), nav: false,
    body: html`<section class="card">
        <div class="big-check">✓</div>
        <div class="h17" style="font-size:22px;line-height:31px;margin-top:12px">${t('savedHeadline')}</div>
        <p class="desc">${t('savedBody')}</p>
      </section>
      <a class="btn btn-primary mt" href="#/admin">${t('backToQueue')}</a>
      ${query.user ? html`<a class="btn btn-secondary mt" href="#/admin/user/${query.user}">${t('viewUserReports')}</a>` : ''}`,
  });
}
