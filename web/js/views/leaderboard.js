// Accountability Leaderboard (design 49–51) and an official's resolved / pending reports (52–53).
// QA (Josh): every board can be limited to a date range and shows a Top 10, and three more boards rank officials by the
// reports tagged to them that are still Unresolved, In progress or Long unresolved.
import { html, render, ic, get, post, $, toast, toastError, levelChip, chip, onSubmit, openSheet, revealSelectedTab, loadFailed } from '../core.js';
import { t, getLang } from '../i18n.js';
import { state, go, subbar, pageHead, wireBack, bottomNav, emptyState } from './shared.js';

const PERIODS = ['day', 'week', 'month', 'all'];
const BOARDS = [['resolved', 'boardResolved', 'green'], ['unresolved', 'boardUnresolved', 'orange'],
  ['inProgress', 'boardInProgress', 'amber'], ['long', 'boardLong', 'red']];
const pad = (n) => String(n).padStart(2, '0');
const isDate = (v) => /^\d{4}-\d{2}-\d{2}$/.test(v || '');
const loc = () => (getLang() === 'fil' ? 'fil-PH' : 'en-PH');
const dayOf = (v) => { const [y, m, d] = v.split('-').map(Number); return new Date(y, m - 1, d); };
const fmt = (v) => dayOf(v).toLocaleDateString(loc(), { day: 'numeric', month: 'short', year: 'numeric' });

/** The board's window from the address: a period, or a custom range (from / to, either may be empty). */
function readRange(query, board) {
  const from = isDate(query.from) ? query.from : '';
  const to = isDate(query.to) ? query.to : '';
  if (from || to) return { period: 'custom', from, to };
  const fallback = board === 'resolved' ? 'day' : 'all';
  return { period: PERIODS.includes(query.period) ? query.period : fallback, from: '', to: '' };
}
const rangeQuery = (r) => (r.period === 'custom' ? [r.from && 'from=' + r.from, r.to && 'to=' + r.to].filter(Boolean).join('&') : 'period=' + r.period);

/** "Today · 24 November", "This week · 18–24 November", "This month · November", "All time", "1 Dec 2026 – 18 Dec 2026". */
function rangeLabel(r) {
  const now = new Date();
  const dm = (d) => d.toLocaleDateString(loc(), { day: 'numeric', month: 'long' });
  if (r.period === 'custom') return r.from && r.to ? t('dateRange', { from: fmt(r.from), to: fmt(r.to) })
    : r.from ? t('dateFrom', { date: fmt(r.from) }) : t('dateTo', { date: fmt(r.to) });
  if (r.period === 'day') return `${t('today')} · ${dm(now)}`;
  if (r.period === 'month') return `${t('thisMonth')} · ${now.toLocaleDateString(loc(), { month: 'long' })}`;
  if (r.period === 'all') return t('allTime');
  const start = new Date(now.getTime() - 6 * 864e5);
  return `${t('thisWeek')} · ${start.getDate()}–${dm(now)}`;
}

const periodTabs = (range, base) => html`<div class="tabs scroll" role="group" aria-label="${t('period')}" id="period-tabs">
  ${PERIODS.map((p) => html`<button class="tab" type="button" data-href="${base}period=${p}" aria-pressed="${p === range.period}">${t(p === 'all' ? 'allTime' : p)}</button>`)}
  <button class="tab" type="button" data-dates aria-pressed="${range.period === 'custom'}">${ic('calendar', 14)} ${t('dates')}</button></div>`;
const wireTabs = (root) => root.querySelectorAll('[data-href]').forEach((b) => b.addEventListener('click', () => go(b.dataset.href)));
const footnote = () => html`<p class="fine" style="margin-top:20px;font-size:10px">${t('lbFootnote')}</p>`;

/** Sheet to pick a date range; onPick(from, to) with yyyy-mm-dd strings (either may be empty, not both). */
function datesSheet(range, onPick) {
  const today = new Date().toISOString().slice(0, 10);
  const { sheet, close } = openSheet(html`
    <div class="sheet-head">${ic('calendar', 22, 'style="color:var(--accent)"')}<h2>${t('chooseDates')}</h2>
      <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
    <p class="fine" style="margin:4px 0 12px">${t('chooseDatesLead')}</p>
    <div class="date-range">
      <label><span>${t('fromDate')}</span><input class="input" type="date" name="from" value="${range.from}" max="${today}"></label>
      <label><span>${t('toDate')}</span><input class="input" type="date" name="to" value="${range.to}" max="${today}"></label>
    </div>
    <div class="hint" id="date-msg" aria-live="polite"></div>
    <div class="row-2 mt"><button class="btn btn-secondary" type="button" data-close>${t('cancel')}</button>
      <button class="btn btn-primary" type="button" id="d-apply">${t('applyFilters')}</button></div>`, { label: t('chooseDates') });
  $('#d-apply', sheet).addEventListener('click', () => {
    const from = sheet.querySelector('[name=from]').value;
    const to = sheet.querySelector('[name=to]').value;
    const msg = $('#date-msg', sheet);
    msg.classList.add('error-text');
    if (!from && !to) { msg.textContent = t('dateNeeded'); return; }
    if (from && to && from > to) { msg.textContent = t('dateOrder'); return; }
    close();
    onPick(from, to);
  });
}

function boardRow(r, board, href) {
  if (board === 'resolved') return '';
  const n = { n: r.count };
  return html`<a class="card rank-row board-row" href="${href}">
    <span class="rank">${pad(r.rank)}</span>
    <span class="grow"><span class="h15 ellipsis" style="display:block">${r.name}</span>
      <span class="meta">${t('oldestN', { n: r.oldestDays })} · ${t('avgOpenN', { n: r.avgDays })}</span></span>
    <span class="done ${BOARDS.find(([b]) => b === board)[2]}">${t('openCount_' + board, n)}</span></a>`;
}

export async function leaderboardView(root, { query }) {
  const board = BOARDS.some(([b]) => b === query.board) ? query.board : 'resolved';
  const range = readRange(query, board);
  const boardQ = board === 'resolved' ? '' : 'board=' + board + '&';
  const officialHref = (id) => `#/official/${id}?${rangeQuery(range)}`;
  render(root, html`<main class="page">
    ${subbar('history')}
    ${pageHead(t('lbTitle'), t('lbLead'))}
    <div class="tabs scroll board-tabs" role="group" aria-label="${t('leaderboards')}" id="board-tabs">
      ${BOARDS.map(([b, key, cls]) => html`<button class="tab ${cls}" type="button" data-href="#/leaderboard?${b === 'resolved' ? '' : 'board=' + b + '&'}${rangeQuery(range)}"
        aria-pressed="${b === board}"><span class="dot ${cls}" aria-hidden="true"></span>${t(key)}</button>`)}</div>
    <p class="fine" style="margin:6px 0 10px">${t('boardLead_' + board, { n: state.config.longUnresolvedDays })}</p>
    ${periodTabs(range, '#/leaderboard?' + boardQ)}
    <p class="meta" id="when">${rangeLabel(range)}</p>
    <div id="rows"><div class="page-loading">…</div></div>
    ${footnote()}
    ${bottomNav('leaderboard')}
  </main>`);
  wireBack(root);
  wireTabs(root);
  revealSelectedTab($('#board-tabs', root));
  revealSelectedTab($('#period-tabs', root));
  $('[data-dates]', root).addEventListener('click', () => datesSheet(range, (from, to) =>
    go('#/leaderboard?' + boardQ + [from && 'from=' + from, to && 'to=' + to].filter(Boolean).join('&'))));
  const rowsEl = $('#rows', root);
  async function load() {
    let data;
    try {
      data = await get(`/api/leaderboard?board=${board}&${rangeQuery(range)}`);
    } catch (err) { loadFailed(rowsEl, err, load); return; }
    const { rows, sample, hidden = [] } = data;
    if (sample && !$('#when', root).textContent.includes(t('sampleData'))) $('#when', root).textContent += ` · ${t('sampleData')}`;
    if (board !== 'resolved') {
      render(rowsEl, rows.length ? html`<h2 class="section-title">${t('top10')}</h2>
        <div class="list">${rows.map((r) => boardRow(r, board, officialHref(r.officialId)))}</div>`
        : emptyState('check', t('boardEmpty_' + board)));
    } else {
      const top = rows.slice(0, 5);
      const more = rows.slice(5);
      render(rowsEl, rows.length ? html`
      <h2 class="section-title">${t('topResponders')}</h2>
      <div class="list">${top.map((r) => html`<a class="card rank-card" href="${officialHref(r.officialId)}">
        <span class="rank">${pad(r.rank)}</span>
        <span><span class="h15" style="display:block">${r.name}</span>
          <span class="badge">${ic('star', 12)}${r.badge === 'Community leader' ? t('communityLeader') : t('communityResponder')}</span>
          <span class="done">${ic('check', 14)}${t('resolvedN', { n: r.resolutions })}</span>
          ${r.description ? html`<span class="desc meta" style="display:block">${(getLang() === 'fil' && r.descriptionFil) || r.description}</span>` : ''}</span></a>`)}</div>
      ${more.length ? html`<h2 class="section-title">${t('moreResponders')}</h2>
        <div class="list">${more.map((r) => html`<a class="card rank-row" href="${officialHref(r.officialId)}">
          <span class="rank">${pad(r.rank)}</span><span class="h15 grow ellipsis">${r.name}</span><span class="done">${t('resolvedN', { n: r.resolutions })}</span></a>`)}</div>` : ''}`
        : emptyState('trophy', t('lbEmpty')));
    }
    if (state.user.isAdmin && rows.length) rowsEl.insertAdjacentHTML('beforeend', String(html`<p class="fine" style="margin-top:12px">${ic('shield', 12)} ${t('lbModerateHint')}</p>`));
    // Moderators also see who is hidden from the boards, to show them again.
    if (hidden.length) {
      rowsEl.insertAdjacentHTML('beforeend', String(html`<h2 class="section-title">${t('lbHidden')}</h2>
        <div class="list">${hidden.map((h) => html`<a class="card rank-row" href="${officialHref(h.officialId)}">
          ${ic('eyeOff', 18)}<span class="h15 grow ellipsis">${h.name}</span><span class="done">${t('hiddenChip')}</span></a>`)}</div>`));
    }
  }
  await load();
}

export async function officialView(root, { params, query }) {
  const range = readRange(query, 'resolved');
  const tab = query.tab === 'pending' ? 'pending' : 'resolved';
  let data;
  try { data = await get(`/api/officials/${params.id}?${rangeQuery(range)}`); } catch (err) { toastError(err); go('#/leaderboard'); return; }
  const o = data.official;
  const list = data[tab];
  const base = `#/official/${o.id}?${rangeQuery(range)}&tab=`;
  render(root, html`<main class="page">
    ${subbar('#/leaderboard?' + rangeQuery(range))}
    ${pageHead(t('responderTitle'), o.position)}
    <section class="card overview">
      <div class="rank-line">${data.rank ? html`<span class="rank">${pad(data.rank)}</span>` : ''}${o.name}</div>
      <div class="badge">${ic('star', 14)}${data.badge === 'Community leader' ? t('communityLeader') : t('communityResponder')}</div>
      <div class="tot">${t('resolvedN', { n: data.resolved.length })}  ·  ${t('pendingN', { n: data.pending.length })}</div>
      <div class="meta">${rangeLabel(range)} · ${t('communityData')}</div>
    </section>
    ${state.user.isAdmin ? html`<section class="card soft mt lb-mod">
      <div class="row between"><div class="h15">${ic('shield', 16)} ${t('lbModeration')}</div>${o.hidden ? chip('red', t('hiddenChip'), 'sm') : chip('green', t('shownChip'), 'sm')}</div>
      <p class="desc">${t(o.hidden ? 'lbHiddenBody' : 'lbShownBody')}</p>
      <form novalidate id="lb-form"><span data-msg hidden></span>
        ${o.hidden ? '' : html`<div class="field" data-field="reason"><label class="label" for="reason">${t('reason')}</label>
          <input class="input" id="reason" name="reason" maxlength="200" placeholder="${t('lbHideReasonPh')}"></div>`}
        <button class="btn ${o.hidden ? 'btn-primary' : 'btn-danger'}" type="submit">${t(o.hidden ? 'lbShow' : 'lbHide')}</button></form>
    </section>` : ''}
    <div class="tabs mt" role="group">
      <button class="tab" type="button" data-href="${base}resolved" aria-pressed="${tab === 'resolved'}">${t('resolved')}</button>
      <button class="tab" type="button" data-href="${base}pending" aria-pressed="${tab === 'pending'}">${t('pending')}</button>
    </div>
    <div class="list">${list.length ? list.map((r) => html`<a class="card" style="display:block;color:inherit" href="#/report/${r.id}?from=official">
      <div class="h15">${r.title}</div><div class="meta" style="margin-top:8px;font-size:12px">#${r.code} · ${r.barangay ? 'Brgy. ' + r.barangay : r.locationText}</div>
      <div class="meta-row">${tab === 'pending' ? chip('pending', t('pending')) : levelChip(r)}</div></a>`)
      : emptyState(tab === 'pending' ? 'clock' : 'check', t(tab === 'pending' ? 'noPendingTagged' : 'noResolvedPeriod'))}</div>
    ${footnote()}
    ${bottomNav('leaderboard')}
  </main>`);
  wireBack(root);
  wireTabs(root);
  const form = $('#lb-form', root);
  if (form) {
    onSubmit(form, async (f) => {
      await post(`/api/admin/officials/${o.id}/leaderboard`, { hidden: !o.hidden, reason: f.reason?.value });
      toast(t(o.hidden ? 'lbShownToast' : 'lbHiddenToast'));
      officialView(root, { params, query });
    });
  }
}
