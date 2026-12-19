// Account dashboard (design 34/71), Inbox (27/35) and its event pages (64–69), My Reports (36–39),
// Settings (41) and Log Out (42).
import { html, render, ic, get, post, put, $, toastError, busy, ago, dateTime, notice, statusChip, chip, loadFailed, pullToRefresh, showFormError, clearFormErrors } from '../core.js';
import { t } from '../i18n.js';
import { state, go, subbar, pageHead, wireBack, bottomNav, reportCard, photo, emptyState, applyTheme, applyLang, updateText, handleTag } from './shared.js';

const KIND = {
  REACTION: ['heart', 'kindReaction'], COMMENT: ['reply', 'kindComment'], TAG: ['at', 'kindTagged'],
  VERIFIED: ['check', 'kindVerified'], REJECTED: ['warning', 'kindRejected'], EDITED: ['edit', 'kindEdited'],
  DELETED: ['minusCircle', 'kindDeleted'], PROGRESS: ['refresh', 'kindUpdate'], NEWS: ['link', 'kindNews'],
  TASK: ['clipboard', 'kindTask'], PROOF: ['camera', 'kindProof'],
};

// ---------------------------------------------------------------- dashboard

export async function accountView(root) {
  const u = state.user;
  const brgy = u.barangay ? ` · Brgy. ${u.barangay}` : '';
  const menu = (href, name, label, sub = '') => html`<a class="menu" href="${href}">${ic(name, 20)}
    <span class="grow">${label}${sub ? html`<small>${sub}</small>` : ''}</span><span class="chev">›</span></a>`;
  // Each role has its own totals and menu: residents their reports, officials their tasks, admins the three modules.
  const labels = u.isOfficial ? [t('taskTodo'), t('inProgress'), t('resolved')]
    : u.isAdmin ? [t('pending'), t('inProgress'), t('resolved')] : [t('reports'), t('verified'), t('resolved')];
  const role = u.isAdmin ? t('administrator') : u.isOfficial ? `${t('officialRole')} · ${u.official.position}` : t('resident') + brgy;
  render(root, html`<main class="page">
    ${subbar('history', html`<a href="#/search">${t('searchTitle')}</a>`)}
    ${pageHead(t('account'), t('accountLead'))}
    <section class="card identity">
      <div class="h17">${u.isAdmin || u.isOfficial ? u.name : html`${u.displayName}${handleTag(u.handle)}`}</div>
      <div class="role">${role}</div>
      <div class="meta">${u.address || state.config.areaName}<br>${u.email}</div>
      <div class="totals" id="totals">${labels.map((l, i) => html`<div class="${i === 2 ? 'green' : ''}"><b>–</b><span>${l}</span></div>`)}</div>
    </section>
    ${menu('#/inbox', 'mail', u.unread ? `${t('inbox')} (${u.unread})` : t('inbox'))}
    ${u.isOfficial ? menu('#/tasks', 'clipboard', t('tasksTitle'), t('tasksMenuSub')) : ''}
    ${u.isResident ? menu('#/account/reports', 'file', t('myReports')) : ''}
    ${u.isAdmin ? html`${menu('#/admin', 'shield', t('moduleReports'), t('adminsOnly'))}${menu('#/admin/users', 'users', t('moduleUsers'), t('usersLead'))}
      ${menu('#/admin/activity', 'clock', t('activityLog'), t('activityLead'))}` : ''}
    ${menu('#/account/settings', 'sliders', t('settings'))}
    ${menu('#/logout', 'logout', t('logOut'))}
    ${bottomNav('account')}
  </main>`);
  wireBack(root);
  try {
    let n;
    if (u.isOfficial) {
      const { counts } = await get('/api/official/tasks');
      n = [counts.todo + counts.notResolved, counts.working + counts.review, counts.resolved];
    } else if (u.isAdmin) {
      const s = await get('/api/admin/summary');
      n = [s.PENDING, s.IN_PROGRESS, s.RESOLVED];
    } else {
      const { reports } = await get('/api/reports/mine');
      const live = reports.filter((r) => r.status !== 'DELETED');
      n = [live.length, live.filter((r) => r.status === 'VERIFIED').length, live.filter((r) => r.level === 'RESOLVED' && r.status === 'VERIFIED').length];
    }
    root.querySelectorAll('#totals b').forEach((b, i) => { b.textContent = n[i]; });
  } catch (err) { toastError(err); }
}

// ---------------------------------------------------------------- inbox

export async function inboxView(root) {
  render(root, html`<main class="page">
    ${subbar('history', html`<button type="button" id="read-all" hidden>${t('markAllRead')}</button>`)}
    ${pageHead(t('inbox'), t('inboxLead'))}
    <div class="list" id="items"><div class="page-loading">…</div></div>
    ${bottomNav('account')}
  </main>`);
  wireBack(root);
  const all = $('#read-all', root);
  all.addEventListener('click', async () => {
    try { await post('/api/account/inbox/read-all'); await load(); } catch (err) { toastError(err); }
  });
  pullToRefresh(root, () => load());
  await load();

  async function load() {
  try {
    const { items, unread } = await get('/api/account/inbox');
    state.user.unread = unread;
    all.hidden = !unread;
    render($('#items', root), items.length ? items.map((n) => html`<a class="card inbox-card ${n.read ? '' : 'unread'}" href="#/inbox/${n.id}">
        <span class="row">${ic('pin', 22, 'class="ico"')}<span class="h15">${t(KIND[n.type][1] + 'Title')}</span></span>
        <p class="body-text">${n.message}</p><span class="when">${ago(n.createdAt)}</span></a>`)
      : emptyState('mail', t('inboxEmpty')));
  } catch (err) { loadFailed($('#items', root), err, load); }
  }
}

export async function inboxItemView(root, { params }) {
  let n;
  let r;
  try {
    const { items } = await get('/api/account/inbox');
    n = items.find((x) => String(x.id) === params.id);
    if (!n) { go('#/inbox'); return; }
    if (!n.read) {
      await post(`/api/account/inbox/${n.id}/read`);
      state.user.unread = Math.max(0, (state.user.unread || 1) - 1);
    }
    r = (await get(`/api/reports/${n.reportId}`)).report;
  } catch (err) { toastError(err); go('#/inbox'); return; }

  const [name, key] = KIND[n.type];
  const gone = r.status === 'DELETED' || r.status === 'REJECTED';
  const latest = [...r.updates].reverse().find((x) => ['PROGRESS', 'RESOLVED', 'EDITED', 'PROOF', 'NOT_RESOLVED'].includes(x.kind));
  render(root, html`<main class="page">
    ${subbar('#/inbox')}
    ${pageHead(t(key + 'Title'), t('reportRef', { code: r.code }))}
    <section class="card event">
      <div class="kind row">${ic(name, 14)}${t(key)} · ${ago(n.createdAt)}</div>
      <div class="h17">${t(key + 'Title')}</div>
      <q>${n.message}</q>
    </section>
    ${gone ? html`
      ${r.status === 'REJECTED' ? html`<div class="mt">${notice(t('reportNotAdmitted'))}</div>` : ''}
      <section class="card ${r.status === 'REJECTED' ? '' : 'mt'}">
        <div class="h17">#${r.code} · ${r.title}</div>
        <div class="meta-row">${statusChip(r)}</div>
        <p class="desc">${r.status === 'DELETED' ? t('archivedBody') : r.rejectReason || t('notAdmittedBody')}</p>
      </section>` : html`
      <div class="mt">${photo(r, 'md')}</div>
      <h2 class="title" style="font-size:20px;line-height:28px;margin-top:20px">${r.title}</h2>
      <p class="body-text" style="margin-top:12px">${r.description}</p>
      ${latest ? html`<section class="card mt"><div class="meta" style="font-weight:600;color:var(--heading)">${r.resolvedBy?.name || r.tagged[0]?.name || t('moderator')} · ${dateTime(latest.at)}</div>
        <p class="desc">${updateText(latest)}</p></section>` : ''}
      ${state.user.isAdmin && r.proofWaiting ? html`<a class="btn btn-primary mt" href="#/admin/proof/${r.id}">${t('reviewProof')}</a>` : ''}
      ${r.assignedToMe ? html`<a class="btn btn-primary mt" href="#/task/${r.id}">${t('openTask')}</a>` : ''}
      <a class="btn btn-secondary mt" href="#/report/${r.id}?from=inbox">${t('viewReport')}</a>`}
    <a class="btn ${gone ? 'btn-secondary' : 'btn-primary'} mt" href="#/inbox">${t('backToInbox')}</a>
    ${bottomNav('account')}
  </main>`);
  wireBack(root);
}

// ---------------------------------------------------------------- my reports

const TABS = [['VERIFIED', 'verified', ''], ['PENDING', 'pending', 'alert'], ['REJECTED', 'notAdmitted', ''], ['DELETED', 'deleted', '']];

function summary(r, extra) {
  return html`<section class="card">
    <div class="h17">#${r.code} · ${r.title}</div>
    <div class="meta" style="margin-top:8px;font-size:12px">${r.locationText}</div>
    ${extra}
  </section>`;
}

const tabBody = {
  VERIFIED: (list) => list.map((r) => {
    const u = r.latestUpdate && ['PROGRESS', 'RESOLVED', 'EDITED', 'PROOF', 'NOT_RESOLVED'].includes(r.latestUpdate.kind) ? r.latestUpdate : null;
    return html`${reportCard(r, { from: 'mine' })}
      ${u ? html`<section class="card update-card"><div class="meta-row" style="margin-top:0">${statusChip(r)}</div>
        <div class="who">${r.resolvedBy?.name || r.tagged[0]?.name || t('moderator')} · ${dateTime(u.at)}</div><p class="what">${updateText(u)}</p></section>` : ''}`;
  }),
  PENDING: (list) => list.map((r) => html`${summary(r, html`<div class="meta-row">${chip('pending', t('pending'))}</div><p class="desc">${t('inQueue')}</p>`)}
    <a class="btn btn-primary mt" href="#/report/${r.id}?from=mine">${t('viewReport')}</a>`),
  REJECTED: (list) => list.map((r) => html`${summary(r, html`<p class="desc">${r.rejectReason || ''}</p>`)}
    <div class="mt">${notice(t('reportNotAdmitted'))}</div>
    <a class="btn btn-secondary" href="#/report/${r.id}?from=mine">${t('viewNotice')}</a>`),
  DELETED: (list) => list.map((r) => html`${summary(r, html`<p class="desc" style="color:var(--muted)">⊖  ${t('deleted')}</p>`)}
    <a class="btn btn-secondary mt" href="#/report/${r.id}?from=mine">${t('viewRecord')}</a>`),
};

export async function myReportsView(root, { query }) {
  const tab = TABS.some(([k]) => k === query.tab) ? query.tab : 'VERIFIED';
  render(root, html`<main class="page">
    ${subbar('#/account')}
    ${pageHead(t('myReports'), t('myReportsLead'))}
    <div class="chips" role="group" aria-label="${t('filter')}">${TABS.map(([k, key, cls]) => html`
      <button class="pill ${cls}" type="button" data-tab="${k}" aria-pressed="${k === tab}">${t(key)}</button>`)}</div>
    <div id="out"><div class="page-loading">…</div></div>
    ${bottomNav('account')}
  </main>`);
  wireBack(root);
  root.querySelectorAll('[data-tab]').forEach((b) => b.addEventListener('click', () => go('#/account/reports?tab=' + b.dataset.tab)));
  try {
    const list = (await get('/api/reports/mine')).reports.filter((r) => r.status === tab);
    render($('#out', root), html`<p class="count">${t('count_' + tab, { n: list.length })}</p>
      ${list.length ? html`<div class="stack">${tabBody[tab](list)}</div>`
        : tab === 'VERIFIED' ? emptyState('pin', t('myReportsEmpty'), '', html`<a class="btn btn-primary mt" href="#/drop">${t('dropFirst')}</a>`) : ''}`);
  } catch (err) { toastError(err); }
}

// ---------------------------------------------------------------- settings

export function settingsView(root) {
  const u = state.user;
  let lang = u.language;
  let theme = u.theme;
  let shown = u.displayName || '';
  const draw = () => {
    render(root, html`<main class="page no-nav">
      ${subbar('#/account')}
      ${pageHead(t('settings'), t('settingsLead'))}
      ${u.isResident ? html`<p class="caps">${t('profile')}</p>
      <form novalidate class="card" id="profile" style="margin-bottom:24px"><div class="field" data-field="displayName" style="margin:0">
        <label class="label" for="displayName">${t('displayName')}</label>
        <input class="input" id="displayName" name="displayName" type="text" maxlength="40" autocomplete="name" autocapitalize="words" value="${shown}">
        <div class="hint">${t('displayNameSettingsHint', { handle: u.handle || '' })}</div></div></form>` : ''}
      <p class="caps">${t('language')}</p>
      <section class="card radio-list" style="padding:4px 17px">
        ${[['en', 'English'], ['fil', 'Filipino']].map(([v, label]) => html`<button class="option" type="button" data-lang-opt="${v}" role="radio" aria-checked="${v === lang}">
          <span class="grow">${label}</span><span class="radio ${v === lang ? 'on' : ''}"></span></button>`)}
      </section>
      <p class="caps mt-lg">${t('appearance')}</p>
      <div class="chips">
        <button class="pill" type="button" data-theme-opt="light" aria-pressed="${theme === 'light'}">${ic('sun', 12)}${t('themeLight')}</button>
        <button class="pill" type="button" data-theme-opt="dark" aria-pressed="${theme === 'dark'}">${ic('moon', 12)}${t('themeDark')}</button>
        <button class="pill bare" type="button" data-theme-opt="system" aria-pressed="${theme === 'system'}">${t('themeSystem')}</button>
      </div>
      <section class="card mt"><div class="h15">${t('modeOn_' + theme)}</div><p class="desc">${t('modeBody_' + theme)}</p></section>
      <button class="btn btn-primary mt" type="button" id="save">${t('savePreferences')}</button>
      <p class="foot pre">${t('settingsFoot', { area: state.config.areaName })}</p>
    </main>`);
    wireBack(root);
    const nameInput = $('#displayName', root);
    nameInput?.addEventListener('input', () => { shown = nameInput.value; clearFormErrors(nameInput.form); });
    $('#profile', root)?.addEventListener('submit', (e) => { e.preventDefault(); $('#save', root).click(); });
    root.querySelectorAll('[data-lang-opt]').forEach((b) => b.addEventListener('click', () => { lang = b.dataset.langOpt; draw(); }));
    root.querySelectorAll('[data-theme-opt]').forEach((b) => b.addEventListener('click', () => { theme = b.dataset.themeOpt; draw(); }));
    $('#save', root).addEventListener('click', (e) => busy(e.currentTarget, async () => {
      try {
        const res = await put('/api/account/settings', { language: lang, theme, ...(u.isResident ? { displayName: shown } : {}) });
        state.user = { ...res.user, unread: u.unread };
        localStorage.setItem('pp-lang', lang);
        localStorage.setItem('pp-theme', theme);
        applyLang();
        applyTheme();
        go('#/account');
      } catch (err) {
        if (err?.field === 'displayName') showFormError($('#profile', root), err);
        else toastError(err);
      }
    }));
  };
  draw();
}

// ---------------------------------------------------------------- log out

export async function logoutView(root) {
  const lang = state.user?.language;
  try { await post('/api/auth/logout'); } catch { /* the session may already be gone */ }
  state.user = null;
  if (lang) localStorage.setItem('pp-lang', lang);
  render(root, html`<main class="page no-nav">
    ${subbar('#/start')}
    ${pageHead(t('logOut'), t('logoutLead'))}
    <section class="card">
      <span class="logout-ico">${ic('leaving', 32)}</span>
      <div class="h17" style="font-size:20px;line-height:28px;margin-top:12px">${t('loggingOut')}</div>
      <p class="desc">${t('logoutBody')}</p>
    </section>
    <a class="btn btn-primary mt" href="#/login">${t('logInAgain')}</a>
  </main>`);
  wireBack(root);
  const timer = setTimeout(() => go('#/start?out=1'), 4000);
  return () => clearTimeout(timer);
}
