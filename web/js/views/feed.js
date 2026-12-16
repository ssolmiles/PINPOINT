// Verified Reports feed (design 32) with the comment sheet (33), and Search (44–48).
import { html, render, ic, get, del, $, toastError, showFormError, onSubmit, notice } from '../core.js';
import { t } from '../i18n.js';
import { go, replaceRoute, subbar, pageHead, wireBack, bottomNav, reportCard, emptyState, reactionCount } from './shared.js';
import { toggleReaction, commentsSheet } from './report.js';

const WEEK = 7 * 24 * 60 * 60 * 1000;

/** React and Comment buttons on report cards, for any list of cards. */
function wireCardActions(list) {
  list.addEventListener('click', async (e) => {
    const react = e.target.closest('[data-react]');
    const comments = e.target.closest('[data-comments]');
    if (react) {
      try {
        const r = await toggleReaction(react.dataset.react);
        react.setAttribute('aria-pressed', String(r.myReactions.length > 0));
        react.lastChild.textContent = t('reactN', { n: reactionCount(r) });
      } catch (err) { toastError(err); }
    } else if (comments) {
      commentsSheet(comments.dataset.comments, (n) => { comments.lastChild.textContent = t('commentN', { n }); });
    }
  });
}

export async function feedView(root, { query }) {
  const filter = ['long', 'recent'].includes(query.f) ? query.f : '';
  const pills = [['', t('allReports'), ''], ['long', t('longUnresolved'), 'alert'], ['recent', t('recent'), '']];
  render(root, html`<main class="page wide">
    <div style="margin-top:12px">${pageHead(t('feedTitle'), t('feedLead'))}</div>
    <div class="chips" role="group" aria-label="${t('filter')}" style="margin:-4px 0 20px">
      ${pills.map(([v, label, cls]) => html`<button class="pill ${cls}" type="button" data-f="${v}" aria-pressed="${v === filter}">${label}</button>`)}
    </div>
    <div class="list" id="list"><div class="page-loading">…</div></div>
    ${bottomNav('feed')}
  </main>`);
  root.querySelectorAll('[data-f]').forEach((b) => b.addEventListener('click', () => go('#/feed' + (b.dataset.f ? '?f=' + b.dataset.f : ''))));
  const list = $('#list', root);
  wireCardActions(list);
  try {
    let { reports } = await get('/api/feed' + (filter === 'long' ? '?level=LONG_UNRESOLVED' : ''));
    if (filter === 'recent') reports = reports.filter((r) => Date.now() - r.createdAt < WEEK);
    render(list, reports.length ? reports.map((r) => reportCard(r)) : emptyState('file', t('emptyFeed')));
  } catch (err) { toastError(err); }
}

export async function searchView(root, { query }) {
  const q = (query.q || '').trim();
  render(root, html`<main class="page wide">
    ${subbar('history')}
    ${pageHead(t('searchTitle'), t('searchLead'))}
    <form id="search-form" novalidate role="search">
      <div class="field" data-field="q" style="margin-bottom:8px">
        <label class="sr-only" for="q">${t('searchInputPh')}</label>
        <input class="input" id="q" name="q" type="search" placeholder="${t('searchInputPh')}" maxlength="100" value="${q}" autocomplete="off">
      </div>
      <button class="btn btn-primary" type="submit">${t('searchTitle')}</button>
      <span data-msg hidden></span>
    </form>
    <div id="out" class="mt"></div>
    ${bottomNav('')}
  </main>`);
  wireBack(root);
  const form = $('#search-form', root);
  const out = $('#out', root);
  wireCardActions(out);

  function guidance() {
    render(out, html`<section class="card"><div class="h17">${t('searchGuideTitle')}</div><p class="desc">${t('searchGuide')}</p></section>
      <button class="btn btn-secondary mt" type="button" id="show-recent">${t('viewRecent')}</button>`);
    $('#show-recent', root).addEventListener('click', showRecent);
  }

  async function showRecent() {
    let recent = [];
    try { recent = (await get('/api/search/recent')).recent; } catch (err) { toastError(err); return; }
    render(out, html`<h2 class="section-title" style="margin-top:0">${t('recentSearches')}</h2>
      ${recent.length ? recent.map((s) => html`<a class="card row" style="min-height:54px;margin-top:12px;padding:0 17px;color:var(--heading);font-size:14px;font-weight:600"
        href="#/search?q=${encodeURIComponent(s)}">${ic('clock', 16, 'style="color:var(--muted)"')}<span class="grow ellipsis">${s}</span>${ic('arrowUpRight', 16, 'style="color:var(--accent)"')}</a>`)
        : html`<p class="small muted">${t('noRecent')}</p>`}
      ${recent.length ? html`<button class="btn btn-secondary mt" type="button" id="clear">${t('clearRecent')}</button>` : ''}`);
    $('#clear', root)?.addEventListener('click', async () => {
      try { await del('/api/search/recent'); showRecent(); } catch (err) { toastError(err); }
    });
  }

  onSubmit(form, async (f) => {
    const value = f.q.value.trim();
    if (!value) {
      // Design 45: notice + hint, no request needed.
      render(out, html`${notice(t('enterInput'))}<p class="small muted">${t('searchEmptyHint')}</p>`);
      form.querySelector('[data-field="q"]').classList.add('has-error');
      return;
    }
    replaceRoute('#/search?q=' + encodeURIComponent(value));
  });

  if (!q) { guidance(); $('#q', root).focus(); return; }
  try {
    const res = await get('/api/search?q=' + encodeURIComponent(q));
    render(out, res.results.length
      ? html`<p class="count" style="margin-top:0">${t('resultsFor', { n: res.results.length, q: res.query })}</p>
        <div class="list">${res.results.map((r) => reportCard(r, { from: 'search' }))}</div>`
      : html`<section class="card center"><div style="font-size:40px;line-height:56px;color:var(--muted)">${ic('search', 40)}</div>
          <div class="h17" style="font-size:20px">${t('noResults')}</div><p class="desc">${t('noResultsLead', { q })}</p></section>
        <button class="btn btn-secondary mt" type="button" id="again">${t('tryAnother')}</button>`);
    $('#again', root)?.addEventListener('click', () => go('#/search'));
  } catch (err) {
    showFormError(form, err);
    out.innerHTML = '';
  }
}

