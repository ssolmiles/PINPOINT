// Admin Mode (design 54–63) in three modules: Reports (Pending → Verified → In progress → Resolved or Not resolved,
// plus Not admitted and Deleted), User management and the Activity log. Also review, reject, assign officials,
// proof review, not resolved, block submissions, reports by user, edit, soft delete and the saved receipt.
import {
  html, render, ic, get, post, put, $, toast, toastError, busy, onSubmit, notice, dateTime, shortDate, statusChip, stageChip, chip,
  loadFailed, pullToRefresh, refreshButton, revealSelectedTab,
} from '../core.js';
import { readFilter, filterQuery, applyFilter, filterBar, wireFilterBar } from './filters.js';
import { t } from '../i18n.js';
import { state, go, replaceRoute, subbar, pageHead, wireBack, bottomNav, photo, emptyState, placeFields, reactionCount, taggedNames, handleTag } from './shared.js';
import { proofItem } from './official.js';

const brgy = (r) => (r.barangay ? `Brgy. ${r.barangay}` : r.locationText);
const IMAGE_CHECKS = ['checkClear', 'checkMatches', 'checkInArea', 'checkPrivate'];
const PROOF_CHECKS = ['proofCheckPlace', 'proofCheckFixed', 'proofCheckClear'];

function shell(root, { back = '#/admin', title, subtitle = '', body, nav = true }) {
  render(root, html`<main class="page ${nav ? '' : 'no-nav'}">${subbar(back)}${pageHead(title, subtitle)}${body}${nav ? bottomNav('admin') : ''}</main>`);
  wireBack(root);
}

const field = (name, label, value = '', attrs = '') => html`<div class="field" data-field="${name}">
  <label class="label" for="${name}">${label}</label><input class="input" id="${name}" name="${name}" value="${value}" ${attrs}></div>`;

/** The confirmation page after an admin action; its main button goes back to the list the admin was working in. */
const done = (userId, from) => go('#/admin/saved?' + new URLSearchParams({ ...(userId ? { user: userId } : {}), ...(from ? { from } : {}) }));

async function load(id) {
  try { return await get(`/api/admin/reports/${id}`); } catch (err) { toastError(err); go('#/admin'); return null; }
}

/** Admin Mode is three modules, each its own page (QA: a separate module for users and for the activity log). */
const MODULES = [['reports', '#/admin', 'file', 'moduleReports', 'moduleReports'], ['users', '#/admin/users', 'users', 'moduleUsers', 'moduleUsersShort'],
  ['activity', '#/admin/activity', 'clock', 'activityLog', 'activityShort']];
const moduleNav = (active) => html`<nav class="module-nav" aria-label="${t('adminMode')}">${MODULES.map(([key, href, icon, label, short]) => html`
  <a href="${href}" ${active === key ? html`aria-current="page"` : ''}>${ic(icon, 18)}<span class="full">${t(label)}</span><span class="short">${t(short)}</span></a>`)}</nav>`;

const searchForm = (ph, q) => html`<form class="admin-search" id="admin-search" role="search" novalidate>
  <label class="sr-only" for="aq">${ph}</label>
  <input class="input" id="aq" name="q" type="search" maxlength="60" value="${q}" placeholder="${ph}">
  <button class="btn btn-secondary btn-sm" type="submit">${ic('search', 18)}<span class="sr-only">${t('searchTitle')}</span></button></form>`;

/** Search keeps the current tab and replaces the history entry instead of stacking one per query. */
function wireSearch(root, base) {
  $('#admin-search', root)?.addEventListener('submit', (e) => {
    e.preventDefault();
    const q = e.target.q.value.trim();
    replaceRoute(base + (q ? (base.includes('?') ? '&' : '?') + 'q=' + encodeURIComponent(q) : ''));
  });
}

const stat = (key, active, n, label, extra = '', cls = '') => html`<button class="admin-stat ${cls}" type="button" data-go="${key}" aria-pressed="${active}">
  <span class="num">${n}</span><span class="lbl">${label}</span>${extra ? html`<span class="sub">${extra}</span>` : ''}</button>`;

// ---------------------------------------------------------------- Reports module (54)

/** The order a report moves through, then the two outcomes outside the flow. */
const STAGES = [['PENDING', 'pending'], ['VERIFIED', 'verified'], ['IN_PROGRESS', 'inProgress'], ['RESOLVED', 'resolved'],
  ['NOT_RESOLVED', 'notResolved'], ['REJECTED', 'notAdmitted'], ['DELETED', 'deleted']];
const FLOW = ['PENDING', 'VERIFIED', 'IN_PROGRESS', 'RESOLVED', 'NOT_RESOLVED'];

function stageActions(r) {
  const open = html`<a href="#/report/${r.id}?from=admin">${t('open')}</a>`;
  switch (r.stage) {
    case 'PENDING': return html`<a class="primary" href="#/admin/review/${r.id}">${t('review')}</a>`;
    case 'VERIFIED': return html`<a class="primary" href="#/admin/assign/${r.id}">${t('assignStart')}</a>${open}`;
    case 'IN_PROGRESS': return r.proofWaiting
      ? html`<a class="primary" href="#/admin/proof/${r.id}">${t('reviewProof')}</a>${open}`
      : html`${open}<a href="#/admin/not-resolved/${r.id}">${t('markNotResolved')}</a>`; // assignment is fixed while in progress
    case 'RESOLVED': return html`${open}<a href="#/admin/not-resolved/${r.id}">${t('reopenNotResolved')}</a>`;
    case 'NOT_RESOLVED': return html`${open}<a href="#/admin/assign/${r.id}">${t('assignMore')}</a>`;
    default: return open;
  }
}

function reportItem(r) {
  const when = r.stage === 'PENDING' ? r.createdAt : r.updatedAt;
  return html`<section class="card soft admin-item ${r.proofWaiting ? 'attn' : ''}">
    <a class="cover" href="${r.stage === 'PENDING' ? `#/admin/review/${r.id}` : `#/report/${r.id}?from=admin`}"><span class="h17">${r.title}</span></a>
    <div class="meta" style="margin-top:8px;font-size:12px">#${r.code} · ${r.reporterName}</div>
    <div class="meta-row">${stageChip(r)}${['VERIFIED', 'NOT_RESOLVED'].includes(r.stage) ? statusChip(r, 'sm') : ''}
      ${r.proofWaiting ? chip('amber', t('proofSent'), 'sm') : ''}${r.photoUrl ? '' : chip('grey', t('noPhoto'), 'sm')}</div>
    ${r.tagged.length && r.status === 'VERIFIED' ? html`<div class="tagged" style="margin-top:8px">${t('taggedList', { names: taggedNames(r) })}</div>` : ''}
    ${r.notResolvedReason ? html`<div class="small task-why">${t('notResolvedWhy', { reason: r.notResolvedReason })}</div>` : ''}
    ${r.stage === 'RESOLVED' && r.resolvedBy ? html`<div class="resolved-by" style="margin-top:8px">${ic('check', 14)}${t('resolvedByOn', { name: r.resolvedBy.name, when: shortDate(r.resolvedAt) })}</div>` : ''}
    <div class="meta" style="margin-top:12px;font-size:12px">${brgy(r)} · ${dateTime(when)}</div>
    <div class="row-actions">
      ${stageActions(r)}
      ${r.status === 'DELETED' ? '' : html`<a class="danger" href="#/admin/delete/${r.id}">${t('delete')}</a>`}
      <a href="#/admin/user/${r.ownerId}">${t('reporterHistory')}</a>
    </div></section>`;
}

/** CSV of every report for records (QA "export report records"). Cells that look like formulas are neutralised. */
async function exportCsv(button) {
  await busy(button, async () => {
    try {
      const rows = (await get('/api/admin/reports?status=ALL')).reports.sort((a, b) => a.id - b.id);
      const iso = (ms) => (ms ? new Date(ms).toISOString() : '');
      const cell = (v) => {
        let x = String(v ?? '');
        if (/^[=+\-@\t\r]/.test(x)) x = "'" + x;
        return /[",\n\r]/.test(x) ? '"' + x.replace(/"/g, '""') + '"' : x;
      };
      const head = ['Code', 'Stage', 'Pin colour', 'Hazard type', 'Title', 'Street', 'Barangay', 'Reporter', 'Tagged officials', 'Resolved by',
        'Submitted', 'Verified', 'Resolved', 'Reactions', 'Comments', 'Views', 'Photo', 'Latitude', 'Longitude'];
      const lines = rows.map((r) => [r.code, r.stage, r.status === 'VERIFIED' ? r.levelLabel : '', r.categoryLabel, r.title, r.street, r.barangay,
        r.reporterName, r.tagged.map((o) => o.name).join('; '), r.resolvedBy?.name, iso(r.createdAt), iso(r.verifiedAt), iso(r.resolvedAt),
        reactionCount(r), r.commentCount, r.views, r.photoUrl ? 'yes' : 'no', r.lat, r.lng].map(cell).join(','));
      const blob = new Blob(['﻿' + [head.join(','), ...lines].join('\r\n')], { type: 'text/csv;charset=utf-8' });
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = `pinpoint-reports-${new Date().toISOString().slice(0, 10)}.csv`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => URL.revokeObjectURL(a.href), 1000);
      toast(t('exported', { n: rows.length }));
    } catch (err) { toastError(err); }
  });
}

/** Stage tabs plus "All" (QA, Josh). */
const TABS = [['ALL', 'allReports'], ...STAGES];

export async function adminView(root, { query }) {
  const tab = TABS.some(([v]) => v === query.tab) ? query.tab : 'PENDING';
  const q = (query.q || '').trim();
  const filter = readFilter(query);
  const withStatus = tab === 'ALL'; // the stage tabs already filter by status; "All" can filter by pin colour
  const here = (f, extra = {}) => { const s = filterQuery(f, { tab: tab === 'PENDING' ? '' : tab, q, ...extra }); return '#/admin' + (s ? '?' + s : ''); };
  shell(root, {
    back: '#/account', title: t('adminMode'), subtitle: t('adminLead'),
    body: html`${moduleNav('reports')}
      <div class="admin-tools"><span id="refresh-slot"></span>
        <button class="refresh-btn" type="button" id="export">${ic('download', 18)}<span>${t('exportCsv')}</span></button></div>
      <section class="admin-summary" id="summary" aria-label="${t('dashboard')}"></section>
      <p class="fine flow-line">${FLOW.map((s, i) => html`${i ? (i === 4 ? ' / ' : ' → ') : ''}<span class="${s === tab ? 'on' : ''}">${t(STAGES.find(([v]) => v === s)[1])}</span>`)}</p>
      <div class="tabs scroll" role="group" id="tabs" aria-label="${t('filter')}"></div>
      ${searchForm(t('searchReportsPh'), q)}
      <div id="filters"></div>
      <p class="small muted" style="margin:0 0 12px">${t('adminHint_' + tab.toLowerCase())}</p>
      <div class="list" id="items"><div class="page-loading">…</div></div>`,
  });
  $('#admin-search', root).addEventListener('submit', (e) => {
    e.preventDefault();
    replaceRoute(here(filter, { q: e.target.q.value.trim() }));
  });
  $('#export', root).addEventListener('click', (e) => exportCsv(e.currentTarget));

  async function load() {
    const items = $('#items', root);
    let sum;
    let data;
    try {
      [sum, data] = await Promise.all([get('/api/admin/summary'),
        get('/api/admin/reports?status=' + tab + (q ? '&q=' + encodeURIComponent(q) : ''))]);
    } catch (err) { loadFailed(items, err, load); return; }
    render($('#summary', root), html`
      ${stat('PENDING', tab === 'PENDING', sum.PENDING, t('pending'), sum.submittedToday ? t('todayN', { n: sum.submittedToday }) : '', sum.PENDING ? 'attn' : '')}
      ${stat('IN_PROGRESS', false, sum.proofWaiting, t('proofToReview'), '', sum.proofWaiting ? 'attn' : '')}
      ${stat('VERIFIED', tab === 'VERIFIED', sum.VERIFIED, t('awaitingAction'))}
      ${stat('IN_PROGRESS', tab === 'IN_PROGRESS', sum.IN_PROGRESS, t('inProgress'), '', 'amber')}
      ${stat('RESOLVED', tab === 'RESOLVED', sum.RESOLVED, t('resolved'), '', 'green')}
      ${stat('NOT_RESOLVED', tab === 'NOT_RESOLVED', sum.NOT_RESOLVED, t('notResolved'), sum.longUnresolved ? t('longN', { n: sum.longUnresolved }) : '', 'orange')}`);
    render($('#tabs', root), TABS.map(([v, key]) => html`
      <button class="tab" type="button" data-go="${v}" aria-pressed="${tab === v}">${t(key)} · ${sum[v]}</button>`));
    revealSelectedTab($('#tabs', root));
    // Changing the stage keeps the search, sort and dates (the colour filter only applies to "All").
    root.querySelectorAll('[data-go]').forEach((b) => b.addEventListener('click', () => {
      const s = filterQuery(b.dataset.go === 'ALL' ? filter : { ...filter, status: 'all' }, { tab: b.dataset.go === 'PENDING' ? '' : b.dataset.go, q });
      go('#/admin' + (s ? '?' + s : ''));
    }));
    const shown = applyFilter(data.reports, filter, { status: withStatus, keepOrder: true });
    render($('#filters', root), filterBar(filter, { status: withStatus, count: shown.length }));
    wireFilterBar(root, filter, (f) => go(here(f)), { status: withStatus });
    const empty = q || shown.length < data.reports.length ? 'noMatches' : 'stageEmpty_' + tab.toLowerCase();
    render(items, shown.length ? shown.map(reportItem) : emptyState('check', t(empty)));
  }
  $('#refresh-slot', root).replaceWith(refreshButton(load));
  pullToRefresh(root, load);
  await load();
}

// ---------------------------------------------------------------- User management module

const USER_KINDS = [['all', 'allAccounts'], ['residents', 'residents'], ['officials', 'officialsTab'], ['blocked', 'blocked']];

function userItem(u) {
  const role = u.isAdmin ? chip('green', t('administrator'), 'sm') : u.role === 'OFFICIAL' ? chip('amber', t('officialRole'), 'sm') : chip('grey', t('resident'), 'sm');
  return html`<section class="card soft admin-item">
    <div class="row between"><span class="h17">${u.name}${handleTag(u.handle)}</span><span class="meta-row" style="margin:0">${role}
      ${u.suspended ? chip('red', t('blocked'), 'sm') : ''}</span></div>
    <div class="meta" style="margin-top:8px;font-size:12px">${u.role === 'OFFICIAL' ? `${u.position} · ${u.email}`
      : html`${u.barangay ? `Brgy. ${u.barangay} · ` : ''}${t('memberSince', { date: shortDate(u.createdAt) })}`}</div>
    <div class="meta" style="margin-top:6px;font-size:12px">${u.role === 'OFFICIAL' ? t('officialCounts', { open: u.openTasks, done: u.resolvedTasks })
      : t('userCounts', { n: u.reports, v: u.verified, p: u.pending, r: u.rejected })}</div>
    <div class="row-actions">
      ${u.role === 'OFFICIAL' ? html`<a href="#/official/${u.officialId}?period=month">${t('viewRecord')}</a>` : html`<a href="#/admin/user/${u.id}">${t('viewReports')}</a>`}
      <a href="#/admin/activity?user=${u.id}">${t('activityShort')}</a>
      ${u.isAdmin ? '' : html`<a class="${u.suspended ? '' : 'danger'}" href="#/admin/block/${u.id}">${u.suspended ? t('unblockUser') : t('blockUser')}</a>`}
    </div></section>`;
}

export async function usersView(root, { query }) {
  const kind = USER_KINDS.some(([v]) => v === query.kind) ? query.kind : 'all';
  const q = (query.q || '').trim();
  shell(root, {
    back: '#/account', title: t('moduleUsers'), subtitle: t('usersLead'),
    body: html`${moduleNav('users')}
      <div class="admin-tools"><span id="refresh-slot"></span></div>
      <section class="admin-summary three" id="summary" aria-label="${t('dashboard')}"></section>
      <div class="tabs scroll" role="group" aria-label="${t('filter')}">${USER_KINDS.map(([v, key]) => html`
        <button class="tab" type="button" data-kind="${v}" aria-pressed="${v === kind}">${t(key)}</button>`)}</div>
      ${searchForm(t('searchUsersPh'), q)}
      <p class="small muted" style="margin:0 0 12px">${t('usersHint_' + kind)}</p>
      <div class="list" id="items"><div class="page-loading">…</div></div>`,
  });
  root.querySelectorAll('[data-kind]').forEach((b) => b.addEventListener('click', () => go('#/admin/users' + (b.dataset.kind === 'all' ? '' : '?kind=' + b.dataset.kind))));
  wireSearch(root, '#/admin/users' + (kind === 'all' ? '' : '?kind=' + kind));
  async function load() {
    const items = $('#items', root);
    let sum;
    let data;
    try {
      [sum, data] = await Promise.all([get('/api/admin/summary'),
        get('/api/admin/users?kind=' + kind + (q ? '&q=' + encodeURIComponent(q) : ''))]);
    } catch (err) { loadFailed(items, err, load); return; }
    render($('#summary', root), html`${stat('residents', kind === 'residents', sum.users, t('residents'))}
      ${stat('officials', kind === 'officials', sum.officials, t('officialsTab'))}
      ${stat('blocked', kind === 'blocked', sum.blocked, t('blocked'), '', sum.blocked ? 'red' : '')}`);
    root.querySelectorAll('#summary [data-go]').forEach((b) => b.addEventListener('click', () => go('#/admin/users?kind=' + b.dataset.go)));
    render(items, data.users.length ? data.users.map(userItem) : emptyState('user', t(q ? 'noMatches' : 'noUsers')));
  }
  $('#refresh-slot', root).replaceWith(refreshButton(load));
  pullToRefresh(root, load);
  await load();
}

// ---------------------------------------------------------------- Activity log module

const ACTION_ICON = { VERIFIED: 'check', REJECTED: 'warning', EDITED: 'edit', DELETED: 'trash', RESOLVED: 'check',
  IN_PROGRESS: 'refresh', REOPENED: 'refresh', NOT_RESOLVED: 'warning', PROOF_DECLINED: 'warning', BLOCKED: 'ban', UNBLOCKED: 'user',
  OFFICIAL_ADDED: 'plus', LB_HIDDEN: 'eyeOff', LB_SHOWN: 'eye',
  REGISTERED: 'user', PROFILE_UPDATED: 'user', SIGNED_IN: 'user', SIGNED_OUT: 'user', PASSWORD_RESET: 'shield',
  REPORT_SUBMITTED: 'pin', REPORT_EDITED: 'edit', REPORT_DELETED: 'trash',
  COMMENTED: 'message', COMMENT_DELETED: 'trash', COMMENT_REMOVED: 'trash', WORK_STARTED: 'refresh', PROOF_SENT: 'camera' };
/** Audit trail (QA, Josh): every role's actions, grouped by kind. */
const ACTION_GROUPS = {
  reports: ['REPORT_SUBMITTED', 'REPORT_EDITED', 'REPORT_DELETED', 'VERIFIED', 'REJECTED', 'EDITED', 'DELETED', 'IN_PROGRESS', 'REOPENED'],
  resolution: ['WORK_STARTED', 'PROOF_SENT', 'RESOLVED', 'NOT_RESOLVED', 'PROOF_DECLINED'],
  comments: ['COMMENTED', 'COMMENT_DELETED', 'COMMENT_REMOVED'],
  users: ['REGISTERED', 'PROFILE_UPDATED', 'PASSWORD_RESET', 'BLOCKED', 'UNBLOCKED', 'OFFICIAL_ADDED'],
  access: ['SIGNED_IN', 'SIGNED_OUT'],
  leaderboard: ['LB_HIDDEN', 'LB_SHOWN'],
};
const AUDIT_ROLES = [['ALL', 'actorAll'], ['ADMIN', 'actorAdmin'], ['OFFICIAL', 'actorOfficials'], ['RESIDENT', 'actorResidents']];
const roleChip = (role) => (role === 'ADMIN' ? chip('green', t('administrator'), 'sm')
  : role === 'OFFICIAL' ? chip('amber', t('officialRole'), 'sm') : chip('grey', t('resident'), 'sm'));

function activityItem(a) {
  const target = a.reportId ? html`<a href="#/report/${a.reportId}?from=admin">#${a.reportCode}${a.reportTitle ? ' · ' + a.reportTitle : ''}</a>`
    : a.userId ? html`<a href="#/admin/user/${a.userId}">${a.userName || ''}</a>` : '';
  return html`<div class="activity">${ic(ACTION_ICON[a.action] || 'info', 18)}
    <div class="grow"><div><strong>${a.actor}</strong> ${roleChip(a.role)} ${t('act_' + a.action)} ${target}</div>
      ${a.detail ? html`<div class="small muted">“${a.detail}”</div>` : ''}
      <div class="tiny muted">${dateTime(a.at)}</div></div></div>`;
}

export async function activityView(root, { query }) {
  const group = ACTION_GROUPS[query.g] ? query.g : 'all';
  const role = AUDIT_ROLES.some(([r]) => r === query.role) ? query.role : 'ALL';
  const userId = /^\d+$/.test(query.user || '') ? query.user : '';
  const reportId = /^\d+$/.test(query.report || '') ? query.report : '';
  const href = (o) => {
    const p = { role: role === 'ALL' ? '' : role, g: group === 'all' ? '' : group, user: userId, report: reportId, ...o };
    const s = Object.entries(p).filter(([, v]) => v && v !== 'ALL' && v !== 'all').map(([k, v]) => k + '=' + encodeURIComponent(v)).join('&');
    return '#/admin/activity' + (s ? '?' + s : '');
  };
  shell(root, {
    back: '#/account', title: t('activityLog'), subtitle: t('activityLead'),
    body: html`${moduleNav('activity')}
      <div class="admin-tools"><span id="refresh-slot"></span></div>
      <div class="tabs scroll" role="group" aria-label="${t('actorFilter')}" id="role-tabs"></div>
      <div class="chips" role="group" aria-label="${t('filter')}" style="margin:0 0 12px">
        ${['all', ...Object.keys(ACTION_GROUPS)].map((g) => html`<button class="pill" type="button" data-g="${g}" aria-pressed="${g === group}">${t('actGroup_' + g)}</button>`)}</div>
      <div id="scope"></div>
      <div class="list" id="items"><div class="page-loading">…</div></div>`,
  });
  root.querySelectorAll('[data-g]').forEach((b) => b.addEventListener('click', () => replaceRoute(href({ g: b.dataset.g }))));
  async function load() {
    const items = $('#items', root);
    let data;
    const qs = [role !== 'ALL' && 'role=' + role, userId && 'user=' + userId, reportId && 'report=' + reportId].filter(Boolean).join('&');
    try { data = await get('/api/admin/activity' + (qs ? '?' + qs : '')); } catch (err) { loadFailed(items, err, load); return; }
    const counts = { ALL: data.total, ...data.counts };
    render($('#role-tabs', root), AUDIT_ROLES.map(([r, key]) => html`
      <button class="tab" type="button" data-role="${r}" aria-pressed="${r === role}">${t(key)} · ${counts[r] ?? 0}</button>`));
    revealSelectedTab($('#role-tabs', root));
    root.querySelectorAll('[data-role]').forEach((b) => b.addEventListener('click', () => replaceRoute(href({ role: b.dataset.role }))));
    // Narrowed to one account or one report: say so, with a way back to everything.
    const who = userId ? (data.items.find((a) => String(a.actorId) === userId)?.actor || data.items.find((a) => String(a.userId) === userId)?.userName || '#' + userId) : '';
    const what = reportId ? (data.items.find((a) => String(a.reportId) === reportId)?.reportCode || reportId) : '';
    render($('#scope', root), userId || reportId ? html`<p class="filter-count" style="margin:0 0 10px">
      ${userId ? t('activityFor', { name: who }) : t('activityForReport', { code: what })}
      <a href="${href({ user: '', report: '' })}">${t('clearAll')}</a></p>` : '');
    const shown = group === 'all' ? data.items : data.items.filter((a) => ACTION_GROUPS[group].includes(a.action));
    render(items, shown.length ? html`<section class="card">${shown.map(activityItem)}</section>` : emptyState('clock', t('activityEmpty')));
  }
  $('#refresh-slot', root).replaceWith(refreshButton(load));
  pullToRefresh(root, load);
  await load();
}

// ---------------------------------------------------------------- assign officials (Verified → In progress)

export async function assignView(root, { params }) {
  const data = await load(params.id);
  if (!data) return;
  const r = data.report;
  if (r.status !== 'VERIFIED' || r.stage === 'RESOLVED') { go(`#/report/${r.id}?from=admin`); return; }
  let officials;
  try { officials = (await get('/api/officials')).officials; } catch (err) { toastError(err); go('#/admin'); return; }
  const tagged = new Set(r.tagged.map((o) => o.id));
  const captain = officials.find((o) => o.barangay && o.barangay === r.barangay);
  const chosen = new Set(tagged.size ? [] : captain ? [captain.id] : []);
  const offices = officials.filter((o) => !o.barangay);
  const captains = officials.filter((o) => o.barangay && o.id !== captain?.id);
  const option = (o, note = '') => html`<label class="option check" data-name="${o.name.toLowerCase()} ${(o.barangay || '').toLowerCase()}">
    <input type="checkbox" value="${o.id}" ${chosen.has(o.id) || tagged.has(o.id) ? 'checked' : ''} ${tagged.has(o.id) ? 'disabled' : ''}>
    <span class="grow">${o.name}<small>${note || o.position}</small></span></label>`;
  shell(root, {
    back: 'history', title: t('assignTitle'), subtitle: `#${r.code} · ${r.title}`, nav: false,
    body: html`<form novalidate>
      <span data-msg hidden></span>
      <section class="card" style="margin-bottom:16px"><div class="h15">${t('assignLead')}</div>
        <p class="desc">${r.locationText}</p>
        ${r.tagged.length ? html`<p class="desc" style="color:var(--heading)">${t('alreadyTagged', { names: taggedNames(r) })}</p>` : ''}</section>
      <div class="field" data-field="officials">
        <label class="label" for="o-filter">${t('chooseOfficials')}</label>
        <input class="input" id="o-filter" type="search" placeholder="${t('filterOfficialsPh')}" autocomplete="off">
        <div class="list officials-pick" id="o-list">
          ${captain ? html`<p class="caps">${t('suggestedForBrgy', { brgy: r.barangay })}</p>${option(captain, t('captainOfBrgy', { brgy: r.barangay }))}` : ''}
          <p class="caps">${t('cityOffices')}</p>${offices.map((o) => option(o))}
          <p class="caps">${t('barangayCaptains')}</p>${captains.map((o) => option(o))}
        </div>
      </div>
      ${field('note', t('assignNote'), '', html`maxlength="200" placeholder="${t('assignNotePh')}"`)}
      <button class="btn btn-primary" type="submit">${t('assignConfirm')}</button>
      <button class="btn btn-secondary mt" type="button" data-back="history">${t('cancel')}</button>
    </form>`,
  });
  $('#o-filter', root).addEventListener('input', (e) => {
    const q = e.target.value.trim().toLowerCase();
    root.querySelectorAll('#o-list [data-name]').forEach((el) => { el.hidden = q && !el.dataset.name.includes(q); });
  });
  onSubmit($('form', root), async (f) => {
    const ids = [...root.querySelectorAll('#o-list input:checked')].map((x) => Number(x.value));
    await post(`/api/admin/reports/${r.id}/assign`, { officials: ids, note: f.note.value });
    done(r.ownerId, r.stage);
  });
}

// ---------------------------------------------------------------- proof review (In progress → Resolved or Not resolved)

export async function proofReviewView(root, { params }) {
  const data = await load(params.id);
  if (!data) return;
  const r = data.report;
  const p = (r.proofs || []).find((x) => x.status === 'SUBMITTED');
  if (!p) { go(`#/report/${r.id}?from=admin`); return; }
  const earlier = r.proofs.filter((x) => x !== p).reverse();
  shell(root, {
    back: 'history', title: t('proofReviewTitle'), subtitle: `#${r.code} · ${r.title}`,
    body: html`<div class="photo pair xl">
        <figure>${r.photoUrl ? html`<img src="${r.photoUrl}" alt="${t('before')}">` : ''}<figcaption>${t('reported')}</figcaption></figure>
        <figure><img src="${p.photoUrl}" alt="${t('proofPhoto')}"><figcaption>${t('proofPhoto')}</figcaption></figure></div>
      <p class="small muted" style="margin:12px 0">${r.locationText}</p>
      <section class="card"><div class="row between"><div class="h15">${p.official}</div>${chip('pending', t('proofInReview'), 'sm')}</div>
        ${p.note ? html`<p class="desc" style="margin-top:8px">“${p.note}”</p>` : ''}
        <p class="tiny muted" style="margin-top:8px">${t('sentAt', { when: dateTime(p.submittedAt) })}</p></section>
      <section class="card"><div class="h15">${t('proofChecks')}</div>
        <ul class="check-list" id="proof-checks">${PROOF_CHECKS.map((k) => html`<li><label><input type="checkbox">${t(k)}</label></li>`)}</ul></section>
      <button class="btn btn-primary mt" type="button" id="approve" disabled>${t('approveResolve')}</button>
      <form novalidate class="mt-lg" id="decline">
        <span data-msg hidden></span>
        <h2 class="section-title" style="margin-top:0">${t('declineTitle')}</h2>
        <p class="small muted" style="margin:-4px 0 12px">${t('declineLead')}</p>
        ${field('reason', t('reason'), '', html`maxlength="200" placeholder="${t('declineReasonPh')}"`)}
        <button class="btn btn-danger" type="submit">${t('declineNotResolved')}</button>
      </form>
      ${earlier.length ? html`<h2 class="section-title">${t('proofHistory')}</h2><div class="list">${earlier.map(proofItem)}</div>` : ''}`,
  });
  const boxes = [...root.querySelectorAll('#proof-checks input')];
  const approve = $('#approve', root);
  boxes.forEach((b) => b.addEventListener('change', () => { approve.disabled = !boxes.every((x) => x.checked); }));
  approve.addEventListener('click', () => busy(approve, async () => {
    try {
      await post(`/api/admin/reports/${r.id}/proof`, { decision: 'approve' });
      toast(t('resolvedToast'));
      done(r.ownerId, r.stage);
    } catch (err) { toastError(err); }
  }));
  onSubmit($('#decline', root), async (f) => {
    await post(`/api/admin/reports/${r.id}/proof`, { decision: 'decline', reason: f.reason.value });
    done(r.ownerId, r.stage);
  });
}

// ---------------------------------------------------------------- not resolved

export async function notResolvedView(root, { params }) {
  const data = await load(params.id);
  if (!data) return;
  const r = data.report;
  if (r.status !== 'VERIFIED') { go(`#/report/${r.id}?from=admin`); return; }
  if (r.proofWaiting) { go(`#/admin/proof/${r.id}`); return; }
  shell(root, {
    back: 'history', title: t('notResolvedTitle'), subtitle: `#${r.code} · ${r.title}`, nav: false,
    body: html`<form novalidate>
      <span data-msg hidden></span>
      ${notice(t(r.stage === 'RESOLVED' ? 'reopenWarn' : 'notResolvedWarn'))}
      <section class="card" style="margin-bottom:16px"><div class="h17">${t('notResolvedLead')}</div>
        <p class="desc">${r.tagged.length ? t('notResolvedTells', { names: taggedNames(r) }) : t('notResolvedNoOne')}</p></section>
      ${field('reason', t('reason'), '', html`maxlength="200" placeholder="${t('notResolvedReasonPh')}"`)}
      <button class="btn btn-danger" type="submit">${t('markNotResolved')}</button>
      <button class="btn btn-secondary mt" type="button" data-back="history">${t('cancel')}</button>
    </form>`,
  });
  onSubmit($('form', root), async (f) => {
    await post(`/api/admin/reports/${r.id}/not-resolved`, { reason: f.reason.value });
    done(r.ownerId, r.stage);
  });
}

// ---------------------------------------------------------------- review (55)

export async function reviewView(root, { params }) {
  const data = await load(params.id);
  if (!data) return;
  const { report: r, eligibility: el, similar = [] } = data;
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
        <ul class="check-list">${el.checks.map((c) => html`<li class="${c.ok ? '' : 'bad'}">${ic(c.ok ? 'check' : 'x', 16)}${t('elig_' + c.key, { n: c.n })}</li>`)}</ul>
        <div class="row between" style="margin-top:12px"><span class="meta" style="font-size:12px">${el.submitterName}${el.submitterHandle ? ` (${el.submitterHandle})` : ''} · ${t('reportsN', { n: el.submitterReports })}</span>
          ${el.submitterId ? html`<a class="inline-link small" href="#/admin/block/${el.submitterId}?report=${r.id}">${el.submitterSuspended ? t('unblockUser') : t('blockUser')}</a>` : ''}</div>
      </section>
      ${similar.length ? html`<section class="card dup-card"><div class="h15">${ic('warning', 18)} ${t('possibleDuplicates')}</div>
        <p class="desc">${t('possibleDuplicatesBody', { n: similar.length })}</p>
        <div class="list" style="margin-top:8px">${similar.map((s) => html`<a class="option" href="#/report/${s.id}?from=admin">
          <span class="grow">#${s.code} · ${s.title}<small>${t('metersAway', { n: s.meters })} · ${dateTime(s.createdAt)}</small></span>
          ${chip(s.status === 'VERIFIED' ? 'green' : 'pending', t(s.status === 'VERIFIED' ? 'verified' : 'pending'), 'sm')}</a>`)}</div>
        <a class="inline-link small" href="#/admin/reject/${r.id}?dup=${similar[0].code}">${t('rejectAsDuplicate', { code: similar[0].code })}</a>
      </section>` : ''}
      ${el.eligible ? '' : html`<div class="mt">${notice(t('notEligible'))}</div>`}
      ${el.hasPhoto ? '' : html`<div class="mt">${notice(t('photoRequired'))}</div>`}
      <div class="btn-stack mt">
        <button class="btn btn-primary" type="button" id="verify" disabled>${t('verifyReport')}</button>
        <a class="btn btn-danger" href="#/admin/reject/${r.id}">${t('rejectReport')}</a>
      </div>
      <p class="fine center" style="margin-top:12px">${t('verifyRule')}</p>`,
  });
  // Verify unlocks only with a photo, an eligible account and every image check ticked (QA: no Verified without evidence).
  const boxes = [...root.querySelectorAll('#image-checks input')];
  const verify = $('#verify', root);
  boxes.forEach((b) => { b.disabled = !el.hasPhoto; });
  const sync = () => { verify.disabled = !el.eligible || !el.hasPhoto || !boxes.every((x) => x.checked); };
  boxes.forEach((b) => b.addEventListener('change', sync));
  verify.addEventListener('click', () => busy(verify, async () => {
    try {
      await post(`/api/admin/reports/${r.id}/decision`, { decision: 'approve' });
      done(r.ownerId, r.stage);
    } catch (err) { toastError(err); }
  }));
}

// ---------------------------------------------------------------- reject (56)

export async function rejectView(root, { params, query }) {
  const data = await load(params.id);
  if (!data) return;
  const r = data.report;
  shell(root, {
    back: `#/admin/review/${r.id}`, title: t('rejectTitle'), subtitle: `#${r.code} · ${r.title}`, nav: false,
    body: html`<form novalidate>
      <span data-msg hidden></span>
      ${notice(t('reportNotAdmitted'))}
      <section class="card" style="margin-bottom:16px"><div class="h17">${t('whyNotAdmitted')}</div><p class="desc">${t('whyNotAdmittedBody')}</p></section>
      ${field('reason', t('reason'), /^PP-\d+$/.test(query.dup || '') ? t('dupReason', { code: query.dup }) : '', html`maxlength="200" placeholder="${t('reasonPh')}"`)}
      ${field('note', t('noteToReporter'), '', html`maxlength="200" placeholder="${t('notePh')}"`)}
      <button class="btn btn-danger" type="submit">${t('rejectNotify')}</button>
      <a class="btn btn-secondary mt" href="#/admin/review/${r.id}">${t('cancel')}</a>
    </form>`,
  });
  onSubmit($('form', root), async (f) => {
    await post(`/api/admin/reports/${r.id}/decision`, { decision: 'reject', reason: f.reason.value, note: f.note.value });
    done(r.ownerId, r.stage);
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
        <div class="h17">${u.name}${handleTag(u.handle)}</div>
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
      done(u.id, 'users');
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
        <div class="h17">${u.name}${handleTag(u.handle)}</div>
        <div class="meta" style="margin-top:8px;font-size:12px">${t('reportsN', { n: reports.length })}${u.barangay ? ` · Brgy. ${u.barangay}` : ''}</div>
        <div class="meta-row">${u.suspended ? chip('red', t('blocked')) : chip('green', t('active'))}
          ${u.isAdmin ? '' : html`<a class="inline-link small" href="#/admin/block/${u.id}">${u.suspended ? t('unblockUser') : t('blockUser')}</a>`}</div>
      </section>
      <h2 class="section-title">${t('reportHistory')}</h2>
      <div class="list">${reports.length ? reports.map((r) => html`<section class="card">
        <div class="h15">#${r.code} · ${r.title}</div>
        <div class="meta-row" style="margin-top:8px">${statusChip(r)}</div>
        <div class="row-actions">
          <a href="${r.status === 'PENDING' ? `#/admin/review/${r.id}` : `#/report/${r.id}?from=admin`}">${t('review')}</a>
          ${r.status === 'DELETED' ? '' : html`<a class="danger" href="#/admin/delete/${r.id}">${t('delete')}</a>`}
        </div></section>`) : emptyState('file', t('noReportsYet'))}</div>`,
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
    done(r.ownerId, r.stage);
  });
}

// ---------------------------------------------------------------- saved receipt (63)

function backLink(from) {
  if (from === 'users') return html`<a class="btn btn-primary mt" href="#/admin/users">${t('backToList', { name: t('moduleUsers') })}</a>`;
  const stage = STAGES.find(([v]) => v === from);
  if (!stage || stage[0] === 'PENDING') return html`<a class="btn btn-primary mt" href="#/admin">${t('backToQueue')}</a>`;
  return html`<a class="btn btn-primary mt" href="#/admin?tab=${stage[0]}">${t('backToList', { name: t(stage[1]) })}</a>`;
}

export function savedView(root, { query }) {
  shell(root, {
    title: t('savedTitle'), subtitle: t('adminLead'), nav: false,
    body: html`<section class="card">
        <div class="big-check">✓</div>
        <div class="h17" style="font-size:22px;line-height:31px;margin-top:12px">${t('savedHeadline')}</div>
        <p class="desc">${t('savedBody')}</p>
      </section>
      ${backLink(query.from)}
      ${query.user ? html`<a class="btn btn-secondary mt" href="#/admin/user/${query.user}">${t('viewUserReports')}</a>` : ''}`,
  });
}
