// Shared helpers: safe HTML templating, API client, form errors, toasts, dialogs, sheets and formatting.
import { t, errorText, getLang } from './i18n.js';
import { icon } from './icons.js';

// ---------------------------------------------------------------- safe HTML
// Every ${value} inside html`` is escaped unless it is itself html`` (or raw()).
class SafeHtml {
  constructor(s) { this.s = s; }
  toString() { return this.s; }
}
export const raw = (s) => new SafeHtml(String(s));

function esc(v) {
  return String(v).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

function toHtml(v) {
  if (v instanceof SafeHtml) return v.s;
  if (Array.isArray(v)) return v.map(toHtml).join('');
  if (v === null || v === undefined || v === false) return '';
  return esc(v);
}

export function html(strings, ...values) {
  let out = strings[0];
  for (let i = 0; i < values.length; i++) {
    const v = values[i];
    // Inside an attribute value (aria-pressed="${on}") a boolean is spelled out; elsewhere false renders nothing.
    out += (typeof v === 'boolean' && strings[i].endsWith('="') ? String(v) : toHtml(v)) + strings[i + 1];
  }
  return new SafeHtml(out);
}

/** An icon as trusted markup for html``. */
export const ic = (name, size, extra) => raw(icon(name, size, extra));

export function render(el, content) {
  el.innerHTML = toHtml(content);
}

export const $ = (sel, root = document) => root.querySelector(sel);

// ---------------------------------------------------------------- API client
export class ApiError extends Error {
  constructor(status, error) {
    super(error?.message || 'Request failed');
    this.status = status;
    this.code = error?.code;
    this.field = error?.field;
    this.error = error;
  }
}

export async function api(method, path, body) {
  const opts = { method, credentials: 'same-origin', headers: {} };
  if (method !== 'GET') {
    opts.headers['Content-Type'] = 'application/json';
    opts.body = JSON.stringify(body ?? {});
  }
  let res;
  try {
    res = await fetch(path, opts);
  } catch {
    throw new ApiError(0, { code: 'OFFLINE', message: t('offline') });
  }
  let data = null;
  try { data = await res.json(); } catch { /* empty body */ }
  if (!res.ok) {
    if (res.status === 401 && !path.startsWith('/api/auth/')) window.dispatchEvent(new CustomEvent('pp:unauthenticated'));
    throw new ApiError(res.status, data?.error || { code: 'HTTP_' + res.status, message: t('somethingWrong') });
  }
  return data;
}
export const get = (p) => api('GET', p);
export const post = (p, b) => api('POST', p, b);
export const put = (p, b) => api('PUT', p, b);
export const del = (p) => api('DELETE', p);

// ---------------------------------------------------------------- form errors
/** The design's error notice: red-soft box with a warning triangle. */
export const notice = (message, kind = '') =>
  html`<div class="notice ${kind}" role="alert">${ic('warning', 22)}<span>${message}</span></div>`;

/**
 * Shows an API error the way the design does: the notice goes into the form's [data-msg] slot
 * (replacing whatever note sits there) and the field it concerns gets a red border.
 */
/** No connection, or a fault on the server: nothing the user typed is wrong, so offer to send it again. */
export const canRetry = (err) => err instanceof ApiError && (err.status === 0 || err.status >= 500);

export function showFormError(form, err) {
  clearFormErrors(form);
  const message = err instanceof ApiError ? errorText(err.error) : (err?.message || t('somethingWrong'));
  const slot = form.querySelector('[data-msg]');
  const box = document.createElement('div');
  render(box, notice(message));
  const el = box.firstElementChild;
  el.classList.add('form-error');
  if (canRetry(err)) {
    // QA: a failed submission says what happened and offers to try again; the form keeps what was typed.
    const again = document.createElement('button');
    again.type = 'button';
    again.className = 'retry';
    again.textContent = t('tryAgain');
    again.addEventListener('click', () => form.requestSubmit());
    el.querySelector('span').append(document.createElement('br'), again);
  }
  if (slot) {
    slot.hidden = true;
    slot.after(el);
  } else {
    form.prepend(el);
  }
  const field = err?.field ? form.querySelector(`[data-field="${err.field}"]`) : null;
  if (field) {
    field.classList.add('has-error');
    const input = field.querySelector('input, select, textarea');
    input?.setAttribute('aria-invalid', 'true');
    input?.focus({ preventScroll: true });
  }
  el.scrollIntoView({ block: 'center', behavior: 'smooth' });
}

export function clearFormErrors(form) {
  form.querySelectorAll('.form-error').forEach((e) => e.remove());
  form.querySelectorAll('.has-error').forEach((e) => e.classList.remove('has-error'));
  form.querySelectorAll('[aria-invalid]').forEach((e) => e.removeAttribute('aria-invalid'));
  form.querySelectorAll('[data-msg]').forEach((e) => { e.hidden = false; });
}

/** Wires a form: clears errors on input, disables the submit button while `action` runs, shows API errors. */
export function onSubmit(form, action) {
  form.addEventListener('input', () => clearFormErrors(form));
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    busy(form.querySelector('[type=submit]'), async () => {
      try { await action(form.elements); } catch (err) { showFormError(form, err); }
    });
  });
}

/** In a horizontally scrolling tab row, brings the selected tab into view (it may start off-screen on phones). */
export function revealSelectedTab(row) {
  const on = row?.querySelector('[aria-pressed="true"]');
  if (!on || row.scrollWidth <= row.clientWidth) return;
  row.scrollLeft += on.getBoundingClientRect().left - row.getBoundingClientRect().left - 16;
}

/** Disables a button while an async action runs. */
export async function busy(button, fn) {
  if (button) button.disabled = true;
  try { return await fn(); } finally { if (button) button.disabled = false; }
}

// ---------------------------------------------------------------- toasts, dialogs and sheets
export function toast(message, kind = '') {
  let wrap = $('.toast-wrap');
  if (!wrap) {
    wrap = document.createElement('div');
    wrap.className = 'toast-wrap';
    wrap.setAttribute('aria-live', 'polite');
    document.body.appendChild(wrap);
  }
  const el = document.createElement('div');
  el.className = 'toast ' + kind;
  el.textContent = message;
  wrap.appendChild(el);
  setTimeout(() => el.remove(), 3600);
}

export function toastError(err) {
  toast(err instanceof ApiError ? errorText(err.error) : (err?.message || t('somethingWrong')), 'error');
}

/**
 * A list or page that could not load: the reason (offline, server problem, ...) and a Try again button,
 * instead of an empty screen. retry() runs the same load again.
 */
export function loadFailed(el, err, retry) {
  const message = err instanceof ApiError ? errorText(err.error) : t('somethingWrong');
  render(el, html`<section class="card center load-failed" role="alert">
    <div class="h17">${canRetry(err) || !(err instanceof ApiError) ? t('loadFailed') : message}</div>
    <p class="desc">${canRetry(err) ? message : t('loadFailedBody')}</p>
    <button class="btn btn-secondary mt" type="button">${ic('refresh', 18)}${t('tryAgain')}</button></section>`);
  el.querySelector('button').addEventListener('click', (e) => busy(e.currentTarget, retry));
}

/**
 * Pull to refresh (QA: like Facebook): on a touch screen, drag down from the top of the page to reload it.
 * onRefresh is an async function. Works on the element of the current screen, so it ends with the screen.
 */
export function pullToRefresh(el, onRefresh) {
  const bar = document.createElement('div');
  bar.className = 'ptr';
  bar.setAttribute('aria-hidden', 'true');
  render(bar, html`${ic('refresh', 18)}<span></span>`);
  el.prepend(bar);
  let startY = null;
  let pulled = 0;
  let running = false;
  const show = (px, text) => {
    bar.style.height = px + 'px';
    bar.classList.toggle('ready', px >= 64);
    bar.querySelector('span').textContent = text;
  };
  el.addEventListener('touchstart', (e) => {
    startY = !running && window.scrollY <= 0 && !document.documentElement.classList.contains('modal-open') ? e.touches[0].clientY : null;
    pulled = 0;
  }, { passive: true });
  el.addEventListener('touchmove', (e) => {
    if (startY === null) return;
    pulled = Math.max(0, Math.min(96, (e.touches[0].clientY - startY) * 0.5));
    show(pulled, pulled >= 64 ? t('releaseToRefresh') : t('pullToRefresh'));
  }, { passive: true });
  el.addEventListener('touchend', async () => {
    if (startY === null) return;
    startY = null;
    if (pulled < 64) { show(0, ''); return; }
    running = true;
    show(48, t('refreshing'));
    bar.classList.add('spin');
    try { await onRefresh(); } finally {
      running = false;
      bar.classList.remove('spin');
      show(0, '');
    }
  });
}

/** Refresh button for a page header: spins while onRefresh runs. */
export function refreshButton(onRefresh) {
  const b = document.createElement('button');
  b.type = 'button';
  b.className = 'refresh-btn';
  b.setAttribute('aria-label', t('refresh'));
  b.title = t('refresh');
  render(b, html`${ic('refresh', 18)}<span>${t('refresh')}</span>`);
  b.addEventListener('click', () => busy(b, async () => {
    b.classList.add('spin');
    try { await onRefresh(); } finally { b.classList.remove('spin'); }
  }));
  return b;
}

/** Confirmation dialog (design 06): warning badge, title, text, then Cancel above the confirm button. */
export function confirmDialog({ title, body, confirm, cancel = t('cancel'), danger = true }) {
  return new Promise((resolve) => {
    const d = document.createElement('dialog');
    render(d, html`<div class="dialog-head"><span class="badge-ico">${ic('warning', 22)}</span><h2>${title}</h2></div><p>${body}</p>
      <div class="actions"><button class="btn btn-secondary" value="no">${cancel}</button>
      <button class="btn ${danger ? 'btn-danger' : 'btn-primary'}" value="yes">${confirm}</button></div>`);
    document.body.appendChild(d);
    let answer = false;
    d.addEventListener('click', (e) => {
      const v = e.target.closest('button')?.value;
      if (v) { answer = v === 'yes'; d.close(); }
    });
    d.addEventListener('close', () => { d.remove(); resolve(answer); });
    d.showModal();
  });
}

export function infoDialog(title, content) {
  const d = document.createElement('dialog');
  render(d, html`<h2>${title}</h2><div class="agreement">${content}</div>
    <div class="actions"><button class="btn btn-primary" value="ok">${t('close')}</button></div>`);
  document.body.appendChild(d);
  d.addEventListener('click', (e) => { if (e.target.closest('button')) d.close(); });
  d.addEventListener('close', () => d.remove());
  d.showModal();
}

/** Bottom sheet over a dimmed page. Returns the sheet element and a close function. */
export function openSheet(content, { label = '', onClose } = {}) {
  const scrim = document.createElement('div');
  scrim.className = 'sheet-scrim';
  render(scrim, html`<section class="sheet" role="dialog" aria-modal="true" aria-label="${label}"><div class="handle"></div>${content}</section>`);
  document.body.appendChild(scrim);
  const sheet = scrim.firstElementChild;
  const prevFocus = document.activeElement;
  // While a sheet is open the page behind it (map, navigation) cannot be clicked, scrolled or tabbed to.
  const app = document.getElementById('app');
  app.inert = true;
  document.documentElement.classList.add('modal-open');
  const close = (e) => {
    if (!scrim.isConnected) return;
    app.inert = false;
    document.documentElement.classList.remove('modal-open');
    scrim.remove();
    document.removeEventListener('keydown', onKey);
    window.removeEventListener('hashchange', close);
    if (e?.type === 'hashchange') return; // the next page takes over; no focus return or close callback
    prevFocus?.focus?.();
    onClose?.();
  };
  const onKey = (e) => { if (e.key === 'Escape') close(); };
  document.addEventListener('keydown', onKey);
  // Leaving the page (browser Back, a link) closes the sheet so it never stays over the next page.
  window.addEventListener('hashchange', close);
  scrim.addEventListener('click', (e) => { if (e.target === scrim || e.target.closest('[data-close]')) close(); });
  sheet.tabIndex = -1;
  sheet.focus();
  return { sheet, close };
}

// ---------------------------------------------------------------- formatting
const locale = () => (getLang() === 'fil' ? 'fil-PH' : 'en-PH');

export function ago(ms) {
  const min = Math.floor((Date.now() - ms) / 60000);
  if (min < 1) return t('justNow');
  if (min < 60) return t('minutesAgo', { n: min });
  const h = Math.floor(min / 60);
  if (h < 24) return t(h === 1 ? 'hourAgo' : 'hoursAgo', { n: h });
  const d = Math.floor(h / 24);
  if (d === 1) return t('yesterday');
  if (d < 30) return t('daysAgo', { n: d });
  return shortDate(ms);
}

/** "23 Nov" */
export const shortDate = (ms) => new Date(ms).toLocaleDateString(locale(), { day: 'numeric', month: 'short' });
/** "23 Nov, 3:15 PM" */
export const dateTime = (ms) => `${shortDate(ms)}, ${new Date(ms).toLocaleTimeString(locale(), { hour: 'numeric', minute: '2-digit' })}`;

export const days = (n) => t(n === 1 ? 'oneDay' : 'days', { n });

// ---------------------------------------------------------------- status chips
// Four pin colours: red long unresolved (8+ days), orange unresolved (first week), yellow ("amber") in progress, green resolved.
const LEVEL = { LONG_UNRESOLVED: ['red', 'longUnresolved'], UNRESOLVED: ['orange', 'unresolved'], IN_PROGRESS: ['amber', 'inProgress'],
  RESOLVED: ['green', 'resolved'] };
const STAGE = { PENDING: ['pending', 'pending'], VERIFIED: ['green', 'verified'], IN_PROGRESS: ['amber', 'inProgress'],
  RESOLVED: ['green', 'resolved'], NOT_RESOLVED: ['orange', 'notResolved'], REJECTED: ['red', 'notAdmitted'], DELETED: ['grey', 'deleted'] };
const STATUS = { PENDING: ['pending', 'pending'], VERIFIED: ['green', 'verified'], REJECTED: ['red', 'notAdmitted'], DELETED: ['grey', 'deleted'] };

/** Chip with the pin icon (never colour alone). kind: pending | red | orange | amber | green | grey */
export const chip = (kind, label, size = '') => html`<span class="status ${kind} ${size}">${ic('pin', size ? 14 : 16)}${label}</span>`;

/** Hazard state of a public report: Long unresolved / In progress / Resolved. */
export function levelChip(r, size) {
  const [kind, key] = LEVEL[r.level] || LEVEL.UNRESOLVED;
  return chip(kind, t(key), size);
}

/** Where a report is in Admin Mode's flow: Pending, Verified, In progress, Resolved, Not resolved, Not admitted, Deleted. */
export function stageChip(r, size) {
  const [kind, key] = STAGE[r.stage] || STAGE.PENDING;
  return chip(kind, t(key), size);
}

/** Moderation state: Pending / Verified / Not admitted / Deleted; verified reports show their hazard state. */
export function statusChip(r, size) {
  if (r.status === 'VERIFIED') return levelChip(r, size);
  const [kind, key] = STATUS[r.status];
  return chip(kind, t(key), size);
}

// ---------------------------------------------------------------- device helpers
/**
 * Reads an image file into a data URL after checking it (QA: proper messages for an invalid photo):
 * JPG or PNG, within the size limit, a picture the browser can actually open, and big enough to show a hazard.
 */
export function readPhoto(file, maxBytes) {
  return new Promise((resolve, reject) => {
    if (!['image/jpeg', 'image/png'].includes(file.type)) return reject(new Error(t('photoType')));
    if (file.size > maxBytes) return reject(new Error(t('photoTooBig')));
    if (file.size === 0) return reject(new Error(t('photoUnreadable')));
    const fr = new FileReader();
    fr.onload = () => {
      const img = new Image();
      img.onload = () => (img.naturalWidth < 200 || img.naturalHeight < 200
        ? reject(new Error(t('photoTooSmall'))) : resolve(fr.result));
      img.onerror = () => reject(new Error(t('photoUnreadable')));
      img.src = fr.result;
    };
    fr.onerror = () => reject(new Error(t('photoUnreadable')));
    fr.readAsDataURL(file);
  });
}

/**
 * The device location. Rejects with an Error whose message says why, in the user's language
 * (QA: a clear message when location permission is off).
 */
export function currentPosition() {
  return new Promise((resolve, reject) => {
    if (!navigator.geolocation || !window.isSecureContext) return reject(new Error(t('locUnsupported')));
    navigator.geolocation.getCurrentPosition(
      (p) => resolve({ lat: p.coords.latitude, lng: p.coords.longitude }),
      (e) => reject(new Error(t(e.code === 1 ? 'locDenied' : e.code === 3 ? 'locTimeout' : 'locUnavailable'))),
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 });
  });
}
