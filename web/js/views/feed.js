// Verified Reports feed (design 32) with the comment sheet (33), and Search (44–48).
import { html, render, ic, get, del, $, toastError, showFormError, onSubmit, notice, loadFailed, pullToRefresh, refreshButton } from '../core.js';
import { t } from '../i18n.js';
import { go, replaceRoute, subbar, pageHead, wireBack, bottomNav, reportCard, emptyState, reactionCount } from './shared.js';
import { toggleReaction, commentsSheet } from './report.js';

/** Reactions plus comments: how much attention a report has had. */
const engagement = (r) => reactionCount(r) + r.commentCount;
/** Latest activity: a report comes back to the top when it is resolved, so the feed posts resolved issues. */
const posted = (r) => Math.max(r.verifiedAt, r.createdAt, r.level === 'RESOLVED' ? r.resolvedAt : 0);
const newest = (a, b) => posted(b) - posted(a);

/**
 * Feed filters (QA): Recent stays the default so new and urgent reports are always seen; Most reacted is an
 * extra view; Needs attention puts the reports with the least engagement first, oldest first, so they get a spotlight.
 */
const SORTS = {
  recent: (list) => [...list].sort(newest),
  reacted: (list) => [...list].sort((a, b) => engagement(b) - engagement(a) || newest(a, b)),
  attention: (list) => [...list].filter((r) => r.progress !== 'RESOLVED')
    .sort((a, b) => engagement(a) - engagement(b) || a.createdAt - b.createdAt),
  long: (list) => [...list].sort((a, b) => b.ageDays - a.ageDays),
};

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
  const filter = SORTS[query.f] ? query.f : 'recent';
  const pills = [['recent', t('recent'), ''], ['reacted', t('mostReacted'), ''], ['attention', t('needsAttention'), ''],
    ['long', t('longUnresolved'), 'alert']];
  render(root, html`<main class="page wide">
    <div class="head-row" style="margin-top:12px">${pageHead(t('feedTitle'), t('feedLead'))}<span id="refresh-slot"></span></div>
    <div class="chips" role="group" aria-label="${t('filter')}" style="margin:-4px 0 8px">
      ${pills.map(([v, label, cls]) => html`<button class="pill ${cls}" type="button" data-f="${v}" aria-pressed="${v === filter}">${label}</button>`)}
    </div>
    <p class="fine" style="margin:0 0 16px">${t('sortHint_' + filter)}</p>
    <div class="list" id="list"><div class="page-loading">…</div></div>
    ${bottomNav('feed')}
  </main>`);
  root.querySelectorAll('[data-f]').forEach((b) => b.addEventListener('click', () => go('#/feed' + (b.dataset.f === 'recent' ? '' : '?f=' + b.dataset.f))));
  const list = $('#list', root);
  wireCardActions(list);
  async function load() {
    try {
      const { reports } = await get('/api/feed' + (filter === 'long' ? '?level=LONG_UNRESOLVED' : ''));
      const shown = SORTS[filter](reports);
      render(list, shown.length ? shown.map((r) => reportCard(r)) : emptyState('file', t('emptyFeed')));
    } catch (err) { loadFailed(list, err, load); }
  }
  $('#refresh-slot', root).replaceWith(refreshButton(load));
  pullToRefresh(root, load);
  await load();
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

