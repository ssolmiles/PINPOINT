// PINPOINT front end: hash router, session bootstrap and screen registry.
import { get, toast, render, html } from './core.js';
import { t } from './i18n.js';
import { state, go, applyTheme, applyLang, homeHash } from './views/shared.js';
import { introView, welcomeView, startView, byeView } from './views/start.js';
import { loginView, registerView, createdView, forgotView } from './views/auth.js';
import { homeView } from './views/home.js';
import { reportView, reportFormView, submittedView } from './views/report.js';
import { feedView, searchView } from './views/feed.js';
import { leaderboardView, officialView } from './views/leaderboard.js';
import { accountView, inboxView, inboxItemView, myReportsView, settingsView, logoutView } from './views/account.js';
import {
  adminView, usersView, activityView, reviewView, rejectView, blockView, userReportsView, deleteView, savedView,
  assignView, proofReviewView, notResolvedView,
} from './views/admin.js';
import { tasksView, taskView, proofFormView } from './views/official.js';

const GUEST = 0;   // only when signed out (signed-in users go to the map)
const OPEN = 1;    // anyone
const USER = 2;    // signed in
const ADMIN = 3;   // signed-in admin
const OFFICIAL = 4;   // signed-in barangay captain or city office

const routes = [
  ['/intro/:n', introView, GUEST], ['/welcome', welcomeView, GUEST], ['/start', startView, GUEST],
  ['/login', loginView, GUEST], ['/register', registerView, GUEST], ['/created', createdView, OPEN],
  ['/forgot', forgotView, OPEN], ['/logout', logoutView, OPEN], ['/bye', byeView, OPEN],
  ['/map', homeView, USER], ['/feed', feedView, USER], ['/search', searchView, USER],
  ['/drop', reportFormView, USER], ['/report/:id/edit', reportFormView, USER], ['/report/:id', reportView, USER],
  ['/submitted/:id', submittedView, USER],
  ['/leaderboard', leaderboardView, USER], ['/official/:id', officialView, USER],
  ['/account', accountView, USER], ['/account/reports', myReportsView, USER], ['/account/settings', settingsView, USER],
  ['/inbox', inboxView, USER], ['/inbox/:id', inboxItemView, USER],
  ['/admin', adminView, ADMIN], ['/admin/review/:id', reviewView, ADMIN], ['/admin/reject/:id', rejectView, ADMIN],
  ['/admin/block/:id', blockView, ADMIN], ['/admin/user/:id', userReportsView, ADMIN],
  ['/admin/delete/:id', deleteView, ADMIN], ['/admin/saved', savedView, ADMIN],
  ['/admin/users', usersView, ADMIN], ['/admin/activity', activityView, ADMIN], ['/admin/assign/:id', assignView, ADMIN],
  ['/admin/proof/:id', proofReviewView, ADMIN], ['/admin/not-resolved/:id', notResolvedView, ADMIN],
  ['/tasks', tasksView, OFFICIAL], ['/task/:id', taskView, OFFICIAL], ['/task/:id/proof', proofFormView, OFFICIAL],
].map(([pattern, view, access]) => ({ parts: pattern.split('/'), view, access }));

function match(path) {
  const a = path.split('/');
  for (const route of routes) {
    if (route.parts.length !== a.length) continue;
    const params = {};
    if (route.parts.every((seg, i) => (seg.startsWith(':') ? (params[seg.slice(1)] = decodeURIComponent(a[i])) : seg === a[i]))) {
      return { ...route, params };
    }
  }
  return null;
}

const landing = () => (state.user ? homeHash() : localStorage.getItem('pp-intro') ? '#/start' : '#/intro/1');

const app = document.getElementById('app');
let cleanup = null;
let navToken = 0;

async function navigate() {
  const token = ++navToken;
  const [path, qs] = (location.hash.slice(1) || '/').split('?');
  const query = Object.fromEntries(new URLSearchParams(qs || ''));
  const route = match(path);
  if (!route) { go(landing()); return; }

  if (route.access >= USER) {
    // Refresh the session each time so the inbox badge stays current and expired sessions are noticed.
    try { state.user = (await get('/api/auth/me')).user; } catch { /* offline: keep last known */ }
    if (!state.user) { go(landing()); return; }
    if (route.access === ADMIN && !state.user.isAdmin) { go(homeHash()); return; }
    if (route.access === OFFICIAL && !state.user.isOfficial) { go(homeHash()); return; }
  } else if (route.access === GUEST && state.user) {
    go(homeHash());
    return;
  }
  if (token !== navToken) return;

  if (typeof cleanup === 'function') cleanup();
  cleanup = null;
  const container = document.createElement('div');
  app.replaceChildren(container);
  window.scrollTo(0, 0);
  try {
    cleanup = await route.view(container, { params: route.params, query });
  } catch (err) {
    console.error(err);
    render(container, html`<main class="page no-nav"><div class="empty"><h1 class="h17">${t('somethingWrong')}</h1></div></main>`);
  }
  const h1 = container.querySelector('h1');
  document.title = h1 ? `${h1.textContent.replace(/\s+/g, ' ').trim()} · PINPOINT` : 'PINPOINT';
}

/**
 * Actions by other roles (a verified report, an assigned task, a resident's comment) reach the inbox on the server.
 * Check every 30 s while the tab is visible, and update the Account badge in place without re-rendering the page.
 */
async function checkInbox() {
  if (document.hidden || !state.user) return;
  let me;
  try { me = (await get('/api/auth/me')).user; } catch { return; }
  if (!me || !state.user || me.id !== state.user.id || me.unread === state.user.unread) return;
  state.user.unread = me.unread;
  const link = document.querySelector('.bottom-nav a[href="#/account"]');
  if (!link) return;
  link.querySelector('.badge-dot')?.remove();
  if (me.unread) link.insertAdjacentHTML('beforeend', `<span class="badge-dot">${me.unread > 99 ? '99+' : me.unread}</span>`);
}
setInterval(checkInbox, 30_000);
document.addEventListener('visibilitychange', checkInbox);

window.addEventListener('hashchange', navigate);
window.addEventListener('pp:unauthenticated', () => {
  if (state.user) toast(t('sessionExpired'), 'error');
  state.user = null;
  go(landing());
});

async function boot() {
  applyLang();
  applyTheme();
  try {
    const [config, me] = await Promise.all([get('/api/config'), get('/api/auth/me')]);
    state.config = config;
    state.user = me.user;
  } catch {
    render(app, html`<main class="page no-nav"><div class="empty"><h1 class="h17">${t('offline')}</h1></div></main>`);
    return;
  }
  applyLang();
  applyTheme();
  navigate();
}

boot();
