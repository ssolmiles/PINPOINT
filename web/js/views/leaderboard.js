// Accountability Leaderboard (design 49–51) and an official's resolved / pending reports (52–53).
import { html, render, ic, get, post, $, toast, toastError, levelChip, chip, onSubmit } from '../core.js';
import { t, getLang } from '../i18n.js';
import { state, go, subbar, pageHead, wireBack, bottomNav, emptyState } from './shared.js';

const PERIODS = ['day', 'week', 'month'];
const pad = (n) => String(n).padStart(2, '0');

/** "Today · 24 November", "This week · 18–24 November", "This month · November". */
function periodLabel(period) {
  const loc = getLang() === 'fil' ? 'fil-PH' : 'en-PH';
  const now = new Date();
  const dm = (d) => d.toLocaleDateString(loc, { day: 'numeric', month: 'long' });
  if (period === 'day') return `${t('today')} · ${dm(now)}`;
  if (period === 'month') return `${t('thisMonth')} · ${now.toLocaleDateString(loc, { month: 'long' })}`;
  const start = new Date(now.getTime() - 6 * 864e5);
  return `${t('thisWeek')} · ${start.getDate()}–${dm(now)}`;
}

const periodTabs = (active, base) => html`<div class="tabs" role="group" aria-label="${t('period')}">
  ${PERIODS.map((p) => html`<button class="tab" type="button" data-href="${base}period=${p}" aria-pressed="${p === active}">${t(p)}</button>`)}</div>`;
const wireTabs = (root) => root.querySelectorAll('[data-href]').forEach((b) => b.addEventListener('click', () => go(b.dataset.href)));
const footnote = () => html`<p class="fine" style="margin-top:20px;font-size:10px">${t('lbFootnote')}</p>`;

export async function leaderboardView(root, { query }) {
  const period = PERIODS.includes(query.period) ? query.period : 'day';
  render(root, html`<main class="page">
    ${subbar('history')}
    ${pageHead(t('lbTitle'), t('lbLead'))}
    ${periodTabs(period, '#/leaderboard?')}
    <p class="meta" id="when">${periodLabel(period)}</p>
    <div id="rows"><div class="page-loading">…</div></div>
    ${footnote()}
    ${bottomNav('leaderboard')}
  </main>`);
  wireBack(root);
  wireTabs(root);
  try {
    const { rows, sample, hidden = [] } = await get('/api/leaderboard?period=' + period);
    if (sample) $('#when', root).textContent += ` · ${t('sampleData')}`;
    const top = rows.slice(0, 5);
    const more = rows.slice(5);
    render($('#rows', root), rows.length ? html`
      <h2 class="section-title">${t('topResponders')}</h2>
      <div class="list">${top.map((r) => html`<a class="card rank-card" href="#/official/${r.officialId}?period=${period}">
        <span class="rank">${pad(r.rank)}</span>
        <span><span class="h15" style="display:block">${r.name}</span>
          <span class="badge">${ic('star', 12)}${r.badge === 'Community leader' ? t('communityLeader') : t('communityResponder')}</span>
          <span class="done">${ic('check', 14)}${t('resolvedN', { n: r.resolutions })}</span>
          ${r.description ? html`<span class="desc meta" style="display:block">${(getLang() === 'fil' && r.descriptionFil) || r.description}</span>` : ''}</span></a>`)}</div>
      ${more.length ? html`<h2 class="section-title">${t('moreResponders')}</h2>
        <div class="list">${more.map((r) => html`<a class="card rank-row" href="#/official/${r.officialId}?period=${period}">
          <span class="rank">${pad(r.rank)}</span><span class="h15 grow ellipsis">${r.name}</span><span class="done">${t('resolvedN', { n: r.resolutions })}</span></a>`)}</div>` : ''}
      ${state.user.isAdmin ? html`<p class="fine" style="margin-top:12px">${ic('shield', 12)} ${t('lbModerateHint')}</p>` : ''}`
      : emptyState('trophy', t('lbEmpty')));
    // Moderators also see who is hidden from the board, to show them again.
    if (hidden.length) {
      $('#rows', root).insertAdjacentHTML('beforeend', String(html`<h2 class="section-title">${t('lbHidden')}</h2>
        <div class="list">${hidden.map((h) => html`<a class="card rank-row" href="#/official/${h.officialId}?period=${period}">
          ${ic('eyeOff', 18)}<span class="h15 grow ellipsis">${h.name}</span><span class="done">${t('hiddenChip')}</span></a>`)}</div>`));
    }
  } catch (err) { toastError(err); }
}

export async function officialView(root, { params, query }) {
  const period = PERIODS.includes(query.period) ? query.period : 'day';
  const tab = query.tab === 'pending' ? 'pending' : 'resolved';
  let data;
  try { data = await get(`/api/officials/${params.id}?period=${period}`); } catch (err) { toastError(err); go('#/leaderboard'); return; }
  const o = data.official;
  const list = data[tab];
  const base = `#/official/${o.id}?period=${period}&tab=`;
  render(root, html`<main class="page">
    ${subbar('#/leaderboard?period=' + period)}
    ${pageHead(t('responderTitle'), o.position)}
    <section class="card overview">
      <div class="rank-line">${data.rank ? html`<span class="rank">${pad(data.rank)}</span>` : ''}${o.name}</div>
      <div class="badge">${ic('star', 14)}${data.badge === 'Community leader' ? t('communityLeader') : t('communityResponder')}</div>
      <div class="tot">${t('resolvedN', { n: data.resolved.length })}  ·  ${t('pendingN', { n: data.pending.length })}</div>
      <div class="meta">${t(period)} · ${t('communityData')}</div>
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
