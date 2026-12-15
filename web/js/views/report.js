// Target Report (design 20/40), Pending review (23/70), Not admitted notice (58), Deleted record (69),
// Drop Pin (21/28–31), Submitted (22) and the Comments sheet (33).
import {
  ApiError, html, raw, render, ic, get, post, put, del, $, toast, toastError, showFormError, clearFormErrors, busy,
  confirmDialog, openSheet, notice, levelChip, chip, ago, dateTime, shortDate, days, readPhoto, currentPosition,
} from '../core.js';
import { t } from '../i18n.js';
import { createMap } from '../map.js';
import { state, go, topbar, subbar, wireBack, bottomNav, photo, reactionCount, taggedNames } from './shared.js';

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
      <strong>${c.author}</strong><p>${c.text}</p>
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
    [t('resolved'), r.progress === 'RESOLVED', r.resolvedAt ? `${shortDate(r.resolvedAt)}${r.resolvedBy ? ' · ' + r.resolvedBy.name : ''}` : t('tlNotYet')],
  ];
  return html`<ul class="timeline">${steps.map(([label, done, meta]) => html`<li class="${done ? 'done' : ''}"><span>${label}</span><span>${meta}</span></li>`)}</ul>`;
}

/** "Latest update" card (design 40): the newest progress note with the verification history underneath. */
function latestUpdate(r) {
  const u = [...r.updates].reverse().find((x) => ['PROGRESS', 'RESOLVED', 'EDITED'].includes(x.kind));
  if (!u) return '';
  return html`<section class="card update-card mt-lg">
    <div class="when">${t('latestUpdate')} · ${dateTime(u.at)}</div>
    <div class="who">${r.resolvedBy?.name || r.tagged[0]?.name || t('moderator')}</div>
    <p class="what">${u.text}</p>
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

function ownerLinks(r) {
  if (!r.canEdit) return '';
  const admin = state.user.isAdmin && !r.isOwner;
  return html`<div class="owner-actions">
    <a class="link small" href="${admin ? `#/admin/edit/${r.id}` : `#/report/${r.id}/edit`}">${ic('edit', 16)} ${t('edit')}</a>
    ${admin ? html`<a class="link small danger" href="#/admin/delete/${r.id}">${ic('trash', 16)} ${t('delete')}</a>`
      : html`<button class="link small danger" type="button" id="delete">${ic('trash', 16)} ${t('delete')}</button>`}
  </div>`;
}

function verifiedBody(r) {
  const long = r.level === 'LONG_UNRESOLVED';
  return html`
    ${photo(r, 'xl')}
    <h1 class="title">${r.title}</h1>
    <div class="loc">${ic('pin', 16)}<span>${r.locationText}</span></div>
    <div class="detail-chips">${levelChip(r)}
      <span class="days-chip ${long ? '' : 'neutral'}">${ic('clock', 16)}${days(r.ageDays)}</span></div>
    <h2 class="block-title">${t('whatReported')}</h2>
    <p class="body-text">${r.description}</p>
    ${r.tagged.length ? html`<div class="box"><p class="caps">${t('taggedOfficials')}</p><div class="val">${taggedNames(r)}</div></div>` : ''}
    <h2 class="block-title">${t('reportTimeline')}</h2>
    ${timeline(r)}
    ${latestUpdate(r)}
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
      <div class="h17">${u?.text || t('deletedNote')}</div>
    </section>
    <section class="card mt">
      <div class="h17">#${r.code} · ${r.title}</div>
      <div class="meta-row">${chip('grey', t('deleted'))}</div>
      <p class="desc">${t('archivedBody')}</p>
    </section>`;
}

export async function reportView(root, { params, query }) {
  let r;
  try {
    r = (await get(`/api/reports/${params.id}`)).report;
  } catch {
    render(root, html`<main class="page">${topbar()}<div class="empty"><h1 class="h17">${t('notFound')}</h1></div>${bottomNav('')}</main>`);
    wireBack(root);
    return;
  }
  const fromMine = query.from === 'mine';
  const backHref = fromMine ? '#/account/reports' : query.from === 'inbox' ? '#/inbox' : 'history';
  const body = { VERIFIED: verifiedBody, PENDING: pendingBody, REJECTED: rejectedBody, DELETED: deletedBody }[r.status](r);
  const header = r.status === 'VERIFIED' || r.status === 'PENDING' ? topbar(backHref) : subbar(backHref);

  render(root, html`<main class="page detail">
    ${header}${body}
    <div class="btn-stack mt-lg">
      ${state.user.isAdmin && r.status === 'PENDING' ? html`<a class="btn btn-primary" href="#/admin/review/${r.id}">${t('reviewReport')}</a>` : ''}
      ${fromMine ? html`<a class="btn btn-secondary" href="#/account/reports">${t('backToMyReports')}</a>`
        : html`<a class="btn btn-secondary" href="#/map">${t('backToMap')}</a>`}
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

/** Map sheet behind the location field's pin button: tap to place, or use the device location. */
function placementSheet(start, onConfirm) {
  let point = start.picked ? start : null;
  const { sheet, close } = openSheet(html`
    <div class="sheet-head"><h2>${t('setLocation')}</h2>
      <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
    <p class="small muted" style="margin:8px 0 16px">${t('tapToPlace')}</p>
    <div class="pick-map" id="pick"></div>
    <button class="btn btn-quiet btn-sm mt" type="button" id="here">${ic('locate', 18)}${t('useCurrent')}</button>
    <button class="btn btn-primary mt" type="button" id="confirm" ${point ? '' : raw('disabled')}>${t('confirmLocation')}</button>`,
  { label: t('setLocation'), onClose: () => map.destroy() });
  const map = createMap($('#pick', sheet), {
    center: start, zoom: 17, label: t('tapToPlace'),
    onMapClick: (p) => { point = p; map.setPicker(p); $('#confirm', sheet).disabled = false; },
  });
  if (point) map.setPicker(point);
  $('#here', sheet).addEventListener('click', (e) => busy(e.currentTarget, async () => {
    try {
      point = await currentPosition();
      map.focus(point.lat, point.lng, 18);
      map.setPicker(point);
      $('#confirm', sheet).disabled = false;
    } catch { toast(t('locationFailed'), 'error'); }
  }));
  $('#confirm', sheet).addEventListener('click', () => { onConfirm(point); close(); });
}

/** "Tag an official" sheet: pick any number of offices from the list. */
async function officialsSheet(selected, onDone) {
  let officials;
  try { officials = (await get('/api/officials')).officials; } catch (err) { toastError(err); return; }
  const chosen = new Set(selected);
  const { sheet, close } = openSheet(html`
    <div class="sheet-head"><h2>${t('tagOfficial')}</h2>
      <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
    <p class="small muted" style="margin:8px 0 8px">${t('tagOfficialLead')}</p>
    <div id="o-list">${officials.map((o) => html`<button class="option" type="button" data-id="${o.id}" aria-pressed="${chosen.has(o.id)}">
      <span class="grow">${o.name}<small>${o.position}</small></span>
      <span class="box-ico">${ic(chosen.has(o.id) ? 'check' : 'plus', 20)}</span></button>`)}</div>
    <button class="btn btn-primary mt-lg" type="button" id="done">${t('done')}</button>`, { label: t('tagOfficial') });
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
  let existing = null;
  if (editing) {
    try { existing = (await get(`/api/reports/${params.id}`)).report; } catch (err) { toastError(err); go('#/map'); return; }
    if (!existing.canEdit) { go(`#/report/${params.id}`); return; }
  }
  let point = existing ? { lat: existing.lat, lng: existing.lng } : null;
  let category = existing?.category || null;
  let tagged = existing?.tagged || [];
  let photoData = null;
  let photoState = existing?.photoUrl ? { kind: 'existing' } : { kind: 'empty' };

  render(root, html`<main class="page drop">
    ${topbar()}
    <form novalidate id="report-form">
      <h1 class="title">${editing ? t('editTitle') : t('dropTitle')}</h1>
      <p class="subtitle" style="margin:2px 0 14px">${t('dropLead')}</p>
      <span data-msg hidden></span>
      <div class="field" data-field="locationText">
        <label class="label" for="locationText">${t('location')}</label>
        <div class="input-wrap" data-field="location">
          <input class="input" id="locationText" name="locationText" maxlength="${cfg.limits.location}" placeholder="${t('locationPh')}" value="${existing?.locationText || ''}">
          <button class="in-btn accent" type="button" id="place" aria-label="${t('setLocation')}">${ic('pin', 20)}</button>
        </div>
        <div class="hint" id="place-hint">${point ? t('pinPlaced') : t('pinNotPlaced')}</div>
      </div>
      <div class="field" data-field="description">
        <label class="label" for="description">${t('description')}</label>
        <textarea class="textarea" id="description" name="description" maxlength="${cfg.limits.description}" placeholder="${t('descriptionPh')}">${existing?.description || ''}</textarea>
      </div>
      <div class="field" data-field="category">
        <span class="label" id="cat-label">${t('hazardType')}</span>
        <div class="hazards" role="radiogroup" aria-labelledby="cat-label">${cfg.categories.map((c) => html`
          <button class="chip" type="button" role="radio" data-cat="${c.value}" aria-pressed="${c.value === category}" aria-checked="${c.value === category}">${c.label}</button>`)}</div>
      </div>
      <div class="field" data-field="officials">
        <button class="row-btn" type="button" id="tag"><span class="grow ellipsis" id="tag-label"></span><span class="muted">${t('optional')}</span>${ic('chevron', 18)}</button>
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
  const drawTags = () => { $('#tag-label', root).textContent = tagged.length ? tagged.map((o) => o.name).join(' · ') : t('tagOfficial'); };
  drawTags();

  // ---- location
  const openPlacement = () => placementSheet(
    point ? { ...point, picked: true } : { lat: cfg.map.lat, lng: cfg.map.lng },
    (p) => { point = p; $('#place-hint', root).textContent = t('pinPlaced'); clearFormErrors(form); });
  $('#place', root).addEventListener('click', openPlacement);

  // ---- hazard type chips (single choice)
  root.querySelectorAll('[data-cat]').forEach((b) => b.addEventListener('click', () => {
    category = b.dataset.cat;
    root.querySelectorAll('[data-cat]').forEach((x) => {
      x.setAttribute('aria-pressed', String(x === b));
      x.setAttribute('aria-checked', String(x === b));
    });
    clearFormErrors(form);
  }));

  $('#tag', root).addEventListener('click', () => officialsSheet(tagged.map((o) => o.id), (list) => { tagged = list; drawTags(); }));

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
    if (!point) {
      showFormError(form, new ApiError(400, { code: 'LOCATION_REQUIRED', message: t('pinNotPlaced'), field: 'location' }));
      return;
    }
    const body = {
      locationText: form.elements.locationText.value,
      description: form.elements.description.value,
      category,
      title: existing?.title,
      officials: tagged.map((o) => o.id),
      lat: point.lat,
      lng: point.lng,
      photo: photoData,
    };
    busy(form.querySelector('[type=submit]'), async () => {
      try {
        if (editing) {
          await put(`/api/reports/${params.id}`, body);
          toast(t('saved'));
          go(`#/report/${params.id}`);
        } else {
          go(`#/submitted/${(await post('/api/reports', body)).report.id}`);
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
      <a class="btn btn-secondary" href="#/report/${r.id}">${t('viewReport')}</a>
    </div>
    ${bottomNav('drop')}
  </main>`);
  wireBack(root);
}
