// Report filters shared by the Feed and Admin Mode (QA, Josh): sort by Days or Popularity, filter by Status, and limit
// to a range of report dates. The choice lives in the page address (?sort=&status=&from=&to=), so Back, Refresh and
// shared links keep it.
import { html, ic, $, openSheet } from '../core.js';
import { t } from '../i18n.js';
import { reactionCount } from './shared.js';

/** When a report last had news for the feed: verified, or resolved (so resolved issues come back to the top). */
const posted = (r) => Math.max(r.verifiedAt || 0, r.createdAt, r.level === 'RESOLVED' ? r.resolvedAt || 0 : 0);
const newest = (a, b) => posted(b) - posted(a);
const engagement = (r) => reactionCount(r) + r.commentCount;

/** Sort orders, grouped as the QA asked. "recent" is the default and has no chip of its own. */
export const SORTS = {
  recent: { group: '', label: 'recent', cmp: newest },
  longest: { group: 'days', label: 'longestDays', cmp: (a, b) => b.ageDays - a.ageDays || newest(a, b) },
  shortest: { group: 'days', label: 'shortestDays', cmp: (a, b) => a.ageDays - b.ageDays || newest(a, b) },
  comments: { group: 'popularity', label: 'mostComments', cmp: (a, b) => b.commentCount - a.commentCount || newest(a, b) },
  views: { group: 'popularity', label: 'mostViews', cmp: (a, b) => (b.views || 0) - (a.views || 0) || newest(a, b) },
  reacted: { group: 'popularity', label: 'mostReacted', cmp: (a, b) => reactionCount(b) - reactionCount(a) || newest(a, b) },
  // Least engagement first, oldest first, so overlooked open reports get a spotlight.
  attention: { group: 'popularity', label: 'needsAttention', cmp: (a, b) => engagement(a) - engagement(b) || a.createdAt - b.createdAt },
};

/** Status filters: the four pin colours. */
export const STATUSES = {
  all: { label: 'allStatuses', test: () => true },
  unresolved: { label: 'unresolved', test: (r) => r.level === 'UNRESOLVED', cls: 'orange' },
  long: { label: 'longUnresolved', test: (r) => r.level === 'LONG_UNRESOLVED', cls: 'alert' },
  inProgress: { label: 'inProgress', test: (r) => r.level === 'IN_PROGRESS' },
  resolved: { label: 'resolved', test: (r) => r.level === 'RESOLVED' },
};

const DAY = 86400000;
const isDate = (s) => /^\d{4}-\d{2}-\d{2}$/.test(s || '') && !Number.isNaN(Date.parse(s));
/** Start of a yyyy-mm-dd day in the viewer's time zone. */
const dayStart = (s) => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d).getTime(); };

/** Reads the filter from the page address; unknown values fall back to the defaults. */
export function readFilter(query) {
  const f = {
    sort: SORTS[query.sort] ? query.sort : 'recent',
    status: STATUSES[query.status] ? query.status : 'all',
    from: isDate(query.from) ? query.from : '',
    to: isDate(query.to) ? query.to : '',
  };
  if (f.from && f.to && f.from > f.to) [f.from, f.to] = [f.to, f.from];
  return f;
}

/** The filter as query parameters (defaults left out), e.g. "sort=views&status=resolved". */
export function filterQuery(f, extra = {}) {
  const p = new URLSearchParams();
  for (const [k, v] of Object.entries(extra)) if (v) p.set(k, v);
  if (f.sort !== 'recent') p.set('sort', f.sort);
  if (f.status !== 'all') p.set('status', f.status);
  if (f.from) p.set('from', f.from);
  if (f.to) p.set('to', f.to);
  return p.toString();
}

export const activeCount = (f) => (f.sort !== 'recent') + (f.status !== 'all') + (f.from || f.to ? 1 : 0);

/** Filters and sorts a list of report views. */
export function applyFilter(list, f, { status = true, keepOrder = false } = {}) {
  const from = f.from ? dayStart(f.from) : -Infinity;
  const to = f.to ? dayStart(f.to) + DAY : Infinity; // the whole "to" day counts
  const out = list.filter((r) => (!status || STATUSES[f.status].test(r)) && r.createdAt >= from && r.createdAt < to);
  // keepOrder: with no sort chosen, keep the list's own order (Admin Mode lists pending reports oldest first).
  return keepOrder && f.sort === 'recent' ? out : out.sort(SORTS[f.sort].cmp);
}

const dateLabel = (s) => new Date(dayStart(s)).toLocaleDateString(undefined, { month: 'short', day: 'numeric', year: 'numeric' });

/**
 * The filter bar: a "Filter & sort" button with the active choices as removable chips. `onChange(f)` gets the new
 * filter (the page navigates with it). Admin Mode passes status:false because its stage tabs already filter by status.
 */
export function filterBar(f, { status = true, count } = {}) {
  const chips = [];
  if (f.sort !== 'recent') chips.push(['sort', t(SORTS[f.sort].label)]);
  if (status && f.status !== 'all') chips.push(['status', t(STATUSES[f.status].label)]);
  if (f.from || f.to) chips.push(['dates', f.from && f.to ? t('dateRange', { from: dateLabel(f.from), to: dateLabel(f.to) })
    : f.from ? t('dateFrom', { date: dateLabel(f.from) }) : t('dateTo', { date: dateLabel(f.to) })]);
  const n = chips.length;
  return html`<div class="filter-bar">
    <button class="btn btn-secondary btn-sm filter-btn" type="button" data-filter-open aria-haspopup="dialog">
      ${ic('sliders', 16)}<span>${t('filterSort')}</span>${n ? html`<b class="count">${n}</b>` : ''}</button>
    ${chips.map(([key, label]) => html`<button class="pill on" type="button" data-filter-clear="${key}" aria-label="${t('removeFilter', { name: label })}">
      ${label}${ic('x', 12)}</button>`)}
    ${n > 1 ? html`<button class="link small" type="button" data-filter-clear="all">${t('clearAll')}</button>` : ''}
    ${count === undefined ? '' : html`<span class="fine grow filter-count" aria-live="polite">${t('showingN', { n: count })}</span>`}
  </div>`;
}

/** Wires the bar: removable chips and the sheet with the three groups and the date range. */
export function wireFilterBar(root, f, onChange, { status = true } = {}) {
  root.querySelectorAll('[data-filter-clear]').forEach((b) => b.addEventListener('click', () => {
    const k = b.dataset.filterClear;
    const next = { ...f };
    if (k === 'sort' || k === 'all') next.sort = 'recent';
    if (k === 'status' || k === 'all') next.status = 'all';
    if (k === 'dates' || k === 'all') { next.from = ''; next.to = ''; }
    onChange(next);
  }));
  $('[data-filter-open]', root)?.addEventListener('click', () => filterSheet(f, onChange, { status }));
}

function filterSheet(current, onChange, { status }) {
  const f = { ...current };
  const group = (key, entries, pick) => html`<fieldset class="filter-group">
    <legend class="caps">${t('filterGroup_' + key)}</legend>
    <div class="chips">${entries.map(([v, e]) => html`<button class="pill ${e.cls || ''}" type="button" data-${pick}="${v}"
      aria-pressed="${f[pick] === v}">${t(e.label)}</button>`)}</div></fieldset>`;
  const sortsIn = (g) => Object.entries(SORTS).filter(([, e]) => e.group === g);
  const today = new Date().toISOString().slice(0, 10);
  const { sheet, close } = openSheet(html`
    <div class="sheet-head">${ic('sliders', 22, 'style="color:var(--accent)"')}<h2>${t('filterSort')}</h2>
      <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
    <p class="fine" style="margin:4px 0 0">${t('filterLead')}</p>
    ${group('days', sortsIn('days'), 'sort')}
    ${status ? group('status', Object.entries(STATUSES), 'status') : ''}
    ${group('popularity', sortsIn('popularity'), 'sort')}
    <fieldset class="filter-group">
      <legend class="caps">${t('filterGroup_dates')}</legend>
      <div class="date-range">
        <label><span>${t('fromDate')}</span><input class="input" type="date" name="from" value="${f.from}" max="${today}"></label>
        <label><span>${t('toDate')}</span><input class="input" type="date" name="to" value="${f.to}" max="${today}"></label>
      </div>
      <div class="hint" id="date-msg" aria-live="polite"></div>
    </fieldset>
    <div class="row-2 mt">
      <button class="btn btn-secondary" type="button" id="f-reset">${t('resetFilters')}</button>
      <button class="btn btn-primary" type="button" id="f-apply">${t('applyFilters')}</button>
    </div>`, { label: t('filterSort') });
  // A Days or Popularity chip picks the sort order; tapping the chosen one again goes back to Recent.
  sheet.querySelectorAll('[data-sort]').forEach((b) => b.addEventListener('click', () => {
    f.sort = f.sort === b.dataset.sort ? 'recent' : b.dataset.sort;
    sheet.querySelectorAll('[data-sort]').forEach((x) => x.setAttribute('aria-pressed', String(x.dataset.sort === f.sort)));
  }));
  sheet.querySelectorAll('[data-status]').forEach((b) => b.addEventListener('click', () => {
    f.status = b.dataset.status;
    sheet.querySelectorAll('[data-status]').forEach((x) => x.setAttribute('aria-pressed', String(x.dataset.status === f.status)));
  }));
  $('#f-reset', sheet).addEventListener('click', () => { close(); onChange({ sort: 'recent', status: 'all', from: '', to: '' }); });
  $('#f-apply', sheet).addEventListener('click', () => {
    const from = sheet.querySelector('[name=from]').value;
    const to = sheet.querySelector('[name=to]').value;
    if (from && to && from > to) {
      $('#date-msg', sheet).textContent = t('dateOrder');
      $('#date-msg', sheet).classList.add('error-text');
      return;
    }
    close();
    onChange({ ...f, from, to });
  });
}
