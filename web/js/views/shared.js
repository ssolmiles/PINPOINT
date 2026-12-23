// Pieces reused by several screens: headers, bottom navigation, report cards, map previews, theme and language.
import { html, raw, ic, statusChip, days, shortDate } from '../core.js';
import { LOGO, marker } from '../icons.js';
import { t, setLang, getLang } from '../i18n.js';

export const state = { user: null, config: null };

export function go(hash) {
  if (location.hash === hash) window.dispatchEvent(new HashChangeEvent('hashchange'));
  else location.hash = hash;
}

/** Replace the current search state instead of stacking every query in browser history. */
export function replaceRoute(hash) {
  history.replaceState(null, '', location.pathname + location.search + hash);
  window.dispatchEvent(new HashChangeEvent('hashchange'));
}

/** Onboarding/start header: round logo + PINPOINT wordmark. */
export const brandbar = (right = '') => html`<div class="row between">
  <div class="brandbar"><img class="logo" src="${LOGO}" alt="" width="37" height="37"><span class="name">PINPOINT</span></div>${right}</div>`;

/** Auth/Drop Pin header: chevron Back on the left (when given), logo + PINPOINT on the right. */
export const topbar = (back = 'history') => html`<header class="topbar">
  ${back ? html`<button class="back" type="button" data-back="${back}">${ic('back', 22)}${t('back')}</button>` : html`<span></span>`}
  <span class="app-name"><img src="${LOGO}" alt="" width="24" height="24">PINPOINT</span></header>`;

/** Account-area header: "‹ Back" with an optional link on the right. */
export const subbar = (back = 'history', right = '') => html`<header class="subbar">
  <button type="button" data-back="${back}">‹  ${t('back')}</button>${right}</header>`;

export const pageHead = (title, subtitle) => html`<div class="head"><h1 class="title">${title}</h1>${subtitle ? html`<p class="subtitle">${subtitle}</p>` : ''}</div>`;

/** Wires every [data-back] button in a page. "history" goes back, anything else is a hash. */
export function wireBack(root) {
  root.querySelectorAll('[data-back]').forEach((b) => b.addEventListener('click', () => {
    const target = b.dataset.back;
    if (target === 'history' && history.length > 1) history.back();
    else go(target === 'history' ? homeHash() : target);
  }));
}

/** Home screen per role: officials start on their tasks, everyone else on the map. */
export const homeHash = () => (state.user?.isOfficial ? '#/tasks' : '#/map');

/**
 * Bottom navigation. Residents get Drop Pin in the middle; admins see the map in view mode and get Admin there;
 * officials get their Tasks first.
 */
export function bottomNav(active) {
  const u = state.user || {};
  const unread = u.unread || 0;
  const item = (key, hash, name, label) => html`<a class="nav-item" href="${hash}" ${active === key ? raw('aria-current="page"') : ''}>
      ${ic(name, 22)}<span>${label}</span>${key === 'account' && unread ? html`<span class="badge-dot">${unread > 99 ? '99+' : unread}</span>` : ''}</a>`;
  const middle = u.isAdmin ? item('admin', '#/admin', 'shield', t('navAdmin'))
    : u.isOfficial ? item('leaderboard', '#/leaderboard', 'trophy', t('navLeaderboard'))
      : html`<a class="nav-item nav-drop" href="#/drop" ${active === 'drop' ? raw('aria-current="page"') : ''}><span class="fab">${ic('plus', 26)}</span><span>${t('navDrop')}</span></a>`;
  return html`<nav class="bottom-nav" aria-label="Main">
    ${u.isOfficial ? item('tasks', '#/tasks', 'clipboard', t('navTasks')) : item('map', '#/map', 'map', t('navMap'))}
    ${u.isOfficial ? item('map', '#/map', 'map', t('navMap')) : item('feed', '#/feed', 'file', t('navFeed'))}
    ${middle}
    ${u.isOfficial ? item('feed', '#/feed', 'file', t('navFeed')) : item('leaderboard', '#/leaderboard', 'trophy', t('navLeaderboard'))}
    ${item('account', '#/account', 'user', t('navAccount'))}
  </nav>`;
}

/** Before (the resident's photo) and after (the official's approved proof) side by side. */
export function beforeAfter(r, size = '') {
  return html`<div class="photo pair ${size}">
    <figure>${r.photoUrl ? html`<img src="${r.photoUrl}" alt="${t('before')}: ${r.title}" loading="lazy">` : ''}<figcaption>${t('before')}</figcaption></figure>
    <figure><img src="${r.afterPhotoUrl}" alt="${t('after')}: ${r.title}" loading="lazy"><figcaption>${t('after')}</figcaption></figure></div>`;
}

/** Report photo, or the design's soft placeholder when there is none. */
export function photo(r, size = '') {
  if (r.photoUrl) return html`<div class="photo ${size}"><img src="${r.photoUrl}" alt="${r.title}" loading="lazy"></div>`;
  return html`<div class="photo none ${size}"><div>${ic('image', 26)}${r.photoRemoved ? t('photoRemoved') : t('noPhoto')}</div></div>`;
}

/** Hazard type in the current language (the server keeps one stored label). */
export const catLabel = (value) => t('cat_' + value);

/**
 * Street (typed) + Barangay (picked from the list): the address and location fields
 * (QA: "add a dropdown option, but keep the typing option").
 */
export function placeFields({ label, street = '', barangay = '', streetPh = '', autocomplete = 'off' }) {
  return html`<fieldset class="field place-fields">
    <legend class="label">${label}</legend>
    <div class="place-pair">
      <div data-field="street" class="grow">
        <label class="sr-only" for="street">${t('street')}</label>
        <input class="input" id="street" name="street" placeholder="${streetPh}" maxlength="100" autocomplete="${autocomplete}" value="${street}">
      </div>
      <div data-field="barangay" class="brgy">
        <label class="sr-only" for="barangay">${t('barangay')}</label>
        <select class="input select" id="barangay" name="barangay">
          <option value="">${t('chooseBarangay')}</option>
          ${state.config.barangays.map((b) => html`<option value="${b}" ${b === barangay ? 'selected' : ''}>Brgy. ${b}</option>`)}
        </select>
      </div>
    </div>
  </fieldset>`;
}

/** Where a report was opened from, for its single "Back to …" button (QA: one back control). */
const FROM = { feed: '#/feed', map: '#/map', mine: '#/account/reports', inbox: '#/inbox', search: 'history', official: 'history', admin: 'history',
  tasks: 'history' };
export function backTo(from) {
  const key = FROM[from] ? from : 'map';
  return { href: FROM[key], label: t('backTo_' + key) };
}

/**
 * A timeline entry in the current language. The server records these in English; the standard
 * sentences are translated here and anything a person typed (reasons, notes) is kept as written.
 */
const UPDATE_PATTERNS = [
  [/^Report submitted and waiting for review\.$/, () => t('upd_submitted')],
  [/^Verified and published.*$/, () => t('upd_verified')],
  [/^Resolved\. Credited to (.+?) \([^)]*\)\.(?: Note: (.*))?$/s, (m) => t('upd_resolved', { name: m[1] }) + (m[2] ? ' ' + t('upd_note', { note: m[2] }) : '')],
  [/^Marked as in progress\. Assigned to (.+?)\.(?: Note: (.*))?$/s, (m) => t('upd_assigned', { names: m[1] }) + (m[2] ? ' ' + t('upd_note', { note: m[2] }) : '')],
  [/^Work started by (.+?)\.(?: Note: (.*))?$/s, (m) => t('upd_workStarted', { name: m[1] }) + (m[2] ? ' ' + t('upd_note', { note: m[2] }) : '')],
  [/^Proof of repair sent by (.+) for review\.$/, (m) => t('upd_proof', { name: m[1] })],
  [/^Not resolved: (.*)$/s, (m) => t('upd_notResolved', { reason: m[1] })],
  [/^Marked as in progress\.(?: Note: (.*))?$/s, (m) => t('upd_inProgress') + (m[1] ? ' ' + t('upd_note', { note: m[1] }) : '')],
  [/^Reopened\.(?: Note: (.*))?$/s, (m) => t('upd_reopened') + (m[1] ? ' ' + t('upd_note', { note: m[1] }) : '')],
  [/^Edited by a moderator: (.*)$/s, (m) => t('upd_editedBy', { reason: m[1] })],
  [/^Report edited and sent back for review\.$/, () => t('upd_editedReview')],
  [/^Deleted by the reporter\.$/, () => t('upd_deletedByYou')],
  [/^Removed by a moderator(?:: (.*))?\.?$/s, (m) => t('upd_removed', { reason: m[1] || '—' })],
  [/^Not approved: (.*)$/s, (m) => t('upd_rejected', { reason: m[1] })],
  [/^News link shared: (.*)$/s, (m) => t('upd_news', { title: m[1] })],
];
export function updateText(u) {
  for (const [re, fn] of UPDATE_PATTERNS) {
    const m = u.text.match(re);
    if (m) return fn(m);
  }
  return u.text;
}

export const reactionCount = (r) => Object.values(r.reactions).reduce((a, b) => a + b, 0);
/** "@sara_c" after a resident's display name (QA, Mari: the display name and the username are separate). */
export const handleTag = (h) => (h ? html` <span class="user-handle">${h}</span>` : '');
export const taggedNames = (r) => r.tagged.map((o) => o.name).join(' · ');

/** "14 days open" (red when long unresolved) or "Resolved in 3 days". */
function openDays(r) {
  if (r.level === 'RESOLVED') return html`<span class="open-days">${t('resolvedIn', { n: r.ageDays })}</span>`;
  return html`<span class="open-days ${r.level === 'LONG_UNRESOLVED' ? 'red' : ''}">${t('daysOpen', { d: days(r.ageDays) })}</span>`;
}

/** Card used in the Verified Reports feed, search results and My Reports (design 32/36/46). */
export function reportCard(r, { from = 'feed', link = `#/report/${r.id}?from=${from}` } = {}) {
  const verified = r.status === 'VERIFIED';
  // Resolved hazards are posted with the official's approved proof next to the resident's photo.
  const resolved = verified && r.level === 'RESOLVED' && r.resolvedBy;
  const moderate = verified && state.user?.isAdmin;
  return html`<article class="card report-card" data-report="${r.id}">
    <a href="${link}" tabindex="-1" aria-hidden="true">${r.afterPhotoUrl ? beforeAfter(r) : photo(r)}</a>
    <div class="body">
      ${resolved ? html`<div class="resolved-by">${ic('check', 14)}${t('resolvedByOn', { name: r.resolvedBy.name, when: shortDate(r.resolvedAt) })}</div>` : ''}
      <h2 class="h17"><a href="${link}" style="color:inherit">${r.title}</a></h2>
      <div class="meta">${r.locationText}</div>
      <div class="meta-row">${statusChip(r)}${verified ? openDays(r) : ''}</div>
      ${r.notResolvedReason ? html`<div class="small task-why">${t('notResolvedWhy', { reason: r.notResolvedReason })}</div>` : ''}
      ${r.tagged.length ? html`<div class="tagged">${t('taggedList', { names: taggedNames(r) })}</div>` : ''}
      ${moderate ? html`<div class="row-actions mod">${ic('shield', 14)}<a href="#/report/${r.id}?from=feed">${t('viewReport')}</a>
        <a class="danger" href="#/admin/delete/${r.id}">${t('removeFromFeed')}</a></div>` : ''}
      ${verified ? html`<div class="actions-row">
        <button class="act" type="button" data-react="${r.id}" aria-pressed="${r.myReactions.length > 0}">${ic('heart', 18, 'class="heart"')}${t('reactN', { n: reactionCount(r) })}</button>
        <button class="act" type="button" data-comments="${r.id}">${ic('message', 18, 'class="bubble"')}${t('commentN', { n: r.commentCount })}</button>
      </div>
      <div class="views">${ic('eye', 14)}${t('viewsUpdated', { n: r.views, date: shortDate(r.updatedAt) })}</div>` : ''}
    </div>
  </article>`;
}

export function emptyState(name, title, body = '', action = '') {
  return html`<div class="empty">${ic(name, 40)}<h3 class="h17">${title}</h3>${body ? html`<p class="small">${body}</p>` : ''}${action}</div>`;
}

/** Stylised map preview from the onboarding and start screens. */
const STREETS = raw(`<svg class="streets" viewBox="0 0 400 240" preserveAspectRatio="none" aria-hidden="true"><g fill="none" stroke="var(--map-street)" stroke-width="10" stroke-linecap="round">
  <path d="M-20 70H420M-20 150H420M-20 210H420M70-20V260M190-20V260M300-20V260"/></g></svg>`);
export function mapPreview({ markers = [], area = '', cls = '', inner = '' } = {}) {
  return html`<div class="mini-map ${cls}">${STREETS}
    ${markers.map(([color, left, top]) => html`<span style="position:absolute;left:${left}px;top:${top}px">${raw(marker(color))}</span>`)}
    ${inner}${area ? html`<span class="area">${area}</span>` : ''}</div>`;
}

/** English / Filipino segmented toggle used on onboarding and Start. */
export function langToggle() {
  const lang = getLang();
  return html`<div class="lang-toggle" role="group" aria-label="${t('language')}">
    <button type="button" data-lang="en" aria-pressed="${lang === 'en'}">English</button>
    <button type="button" data-lang="fil" aria-pressed="${lang === 'fil'}">Filipino</button></div>`;
}
export function wireLang(root, rerender) {
  root.querySelectorAll('[data-lang]').forEach((b) => b.addEventListener('click', () => {
    localStorage.setItem('pp-lang', b.dataset.lang);
    applyLang(b.dataset.lang);
    rerender();
  }));
}

// ---------------------------------------------------------------- theme & language
const mq = window.matchMedia('(prefers-color-scheme: dark)');

export function applyTheme(pref) {
  const p = pref || state.user?.theme || localStorage.getItem('pp-theme') || 'system';
  const dark = p === 'dark' || (p === 'system' && mq.matches);
  document.documentElement.dataset.theme = dark ? 'dark' : 'light';
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', dark ? '#10261A' : '#F4F9F5');
}
mq.addEventListener('change', () => applyTheme());

export function applyLang(pref) {
  setLang(pref || state.user?.language || localStorage.getItem('pp-lang') || 'en');
}
