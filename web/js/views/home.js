// Home Map (design 19), Zoomed out clusters (25), Outside service area (26) and the Emergency sheet (24).
import { html, render, ic, get, toast, toastError, openSheet, days, $, busy } from '../core.js';
import { t } from '../i18n.js';
import { createMap, distanceKm } from '../map.js';
import { loadBarangays, placeAt, outlineOf, centerOf } from '../places.js';
import { state, go, bottomNav } from './shared.js';

// Four pin colours (QA): red long unresolved (8 days and beyond), orange unresolved (first week), yellow in progress, green resolved.
const LEVELS = [['LONG_UNRESOLVED', 'red', 'longUnresolved'], ['UNRESOLVED', 'orange', 'unresolved'], ['IN_PROGRESS', 'amber', 'inProgress'],
  ['RESOLVED', 'green', 'resolved']];
const HOTLINES = [['hotlineCdrrmo', '(02) 8403-2648'], ['hotlineBfp', '(02) 8808-0617']];
const tel = (n) => 'tel:' + n.replace(/[^\d+]/g, '');
/** A mouse-driven computer cannot place calls, so there a hotline tap copies the number instead (QA). */
const canCall = () => window.matchMedia('(pointer: coarse)').matches;

function greeting() {
  const h = new Date().getHours();
  return t(h < 12 ? 'goodMorning' : h < 18 ? 'goodAfternoon' : 'goodEvening');
}

function emergencySheet() {
  const { sheet } = openSheet(html`
    <div class="sheet-head">${ic('warning', 24, 'style="color:var(--red)"')}<h2 style="color:var(--red)">${t('emergency')}</h2>
      <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
    <p class="small muted pre" style="margin:12px 0 20px">${t('emergencyLead')}</p>
    <a class="btn btn-danger" style="min-height:72px;justify-content:flex-start;gap:16px;padding:0 16px" href="${tel('(02) 8567-3381')}" data-num="(02) 8567-3381">
      ${ic(canCall() ? 'phone' : 'copy', 24)}<span style="text-align:left"><span style="display:block;font-size:20px;line-height:28px;font-weight:700">(02) 8567-3381</span>
      <span style="display:block;font-size:12px;font-weight:500">${t('hotlinePnp')}</span></span></a>
    <p class="caps" style="margin:24px 0 8px;font-size:10px;font-weight:700">${t('sanPedroHotlines')}</p>
    ${HOTLINES.map(([key, num]) => html`<a class="card" style="display:block;padding:10px 16px;margin-top:8px;border-radius:12px" href="${tel(num)}" data-num="${num}">
      <span style="display:block;font-size:13px;font-weight:600;color:var(--heading)">${t(key)}</span>
      <span style="display:block;font-size:15px;font-weight:700;color:var(--accent)">${num}</span></a>`)}
    <p class="fine" style="margin:14px 0 4px;font-size:10px">${t('hotlineSource')}</p>
    <p style="margin:0;font-size:11px;font-weight:600;color:var(--red)">${t('notEmergencyService')}</p>
    ${canCall() ? '' : html`<p class="fine" style="margin-top:8px">${t('hotlineCopyHint')}</p>`}`, { label: t('emergency') });
  if (canCall()) return;
  sheet.addEventListener('click', async (e) => {
    const a = e.target.closest('[data-num]');
    if (!a) return;
    e.preventDefault();
    try {
      await navigator.clipboard.writeText(a.dataset.num);
      toast(t('numberCopied', { num: a.dataset.num }));
    } catch { toast(t('callNumber', { num: a.dataset.num })); }
  });
}

/** Map legend (QA suggestion): what each pin colour means and how a hazard moves between them. */
function legendSheet() {
  const n = state.config.longUnresolvedDays;
  openSheet(html`
    <div class="sheet-head"><h2>${t('legendTitle')}</h2>
      <button class="close" type="button" data-close aria-label="${t('close')}">${ic('x', 24)}</button></div>
    <p class="small muted" style="margin:8px 0 16px">${t('legendLead')}</p>
    <ul class="legend">
      <li>${ic('pin', 22, 'style="color:var(--red)"')}<span><strong>${t('longUnresolved')}</strong><small>${t('legendRed', { n })}</small></span></li>
      <li>${ic('pin', 22, 'style="color:var(--orange)"')}<span><strong>${t('unresolved')}</strong><small>${t('legendOrange', { n: n - 1 })}</small></span></li>
      <li>${ic('pin', 22, 'style="color:var(--amber)"')}<span><strong>${t('inProgress')}</strong><small>${t('legendAmber')}</small></span></li>
      <li>${ic('pin', 22, 'style="color:var(--green)"')}<span><strong>${t('resolved')}</strong><small>${t('legendGreen')}</small></span></li>
    </ul>
    <p class="fine" style="margin-top:16px">${t('legendFoot')}</p>`, { label: t('legendTitle') });
}

export async function homeView(root) {
  const cfg = state.config;
  const city = { lat: cfg.map.lat, lng: cfg.map.lng };
  let barangay = state.user.barangay || '';
  let pins = [];
  let filter = null;
  let selected = null;

  render(root, html`<main class="map-page">
    <div id="map"></div>
    <div class="map-top">
      <div class="greet"><div class="hello">${greeting()}</div><div class="who">${state.user.isAdmin ? t('adminViewMode')
          : state.user.isOfficial ? state.user.official.name : t('neighbor')}</div></div>
      <div class="map-actions">
        <a class="sq-btn" href="#/inbox" aria-label="${t('inbox')}">${ic('bell', 22)}${state.user.unread ? html`<span class="dot"></span>` : ''}</a>
        <button class="sq-btn danger" type="button" id="sos" aria-label="${t('emergency')}">${ic('warning', 22)}</button>
      </div>
      <form class="searchbar" role="search" id="search">${ic('pin', 20)}
        <label class="sr-only" for="q">${t('searchPh')}</label>
        <input id="q" name="q" type="search" placeholder="${t('searchPh')}" maxlength="100" autocomplete="off"></form>
      <div class="map-chips">
        <button class="map-chip" type="button" id="city">${ic('pin', 16)}${cfg.areaName}</button>
        <label class="map-chip select"><span id="brgy-label"></span>${ic('chevronDown', 16)}
          <select id="brgy" aria-label="${t('barangay')}">
            <option value="">${t('allBarangays')}</option>
            ${cfg.barangays.map((b) => html`<option value="${b}" ${b === barangay ? 'selected' : ''}>Brgy. ${b}</option>`)}
          </select></label>
      </div>
    </div>
    <section class="card outside" id="outside" hidden aria-live="polite">
      <h2 class="h17">${ic('warning', 24)}${t('outsideTitle')}</h2>
      <p class="small" style="margin:12px 0 14px">${t('outsideBody', { area: cfg.areaName })}</p>
      <button class="inline-link small" type="button" id="back-city">${t('backToCity')}</button>
    </section>
    <div class="map-bottom">
      <!-- zoom sits just above the glance card, so it never hides behind it on short screens -->
      <div class="map-row"><div id="preview" class="grow"></div>
        <div class="map-zoom"><button type="button" id="zin" aria-label="${t('zoomIn')}">${ic('plus', 22)}</button>
          <button type="button" id="zout" aria-label="${t('zoomOut')}">${ic('minus', 22)}</button></div></div>
      <section class="card glance" id="glance" aria-labelledby="glance-title">
        <div class="row between"><h2 id="glance-title">${t('areaGlance')}</h2>
          <span class="glance-tools">
            <button type="button" id="legend" aria-label="${t('legendTitle')}" title="${t('legendTitle')}">${ic('info', 18)}</button>
            <button type="button" id="reload" aria-label="${t('refresh')}" title="${t('refresh')}">${ic('refresh', 18)}</button>
            <button type="button" id="glance-toggle" class="glance-toggle" aria-controls="glance" aria-expanded="true"
              aria-label="${t('glanceLess')}" title="${t('glanceLess')}">${ic('chevronDown', 18)}</button>
          </span></div>
        <div class="sub" id="glance-sub"></div>
        <div class="glance-stats" id="stats"></div>
        <div class="glance-foot" id="oldest"></div>
      </section>
    </div>
    ${bottomNav('map')}
  </main>`);

  const map = createMap($('#map', root), {
    center: city,
    zoom: cfg.map.zoom,
    label: t('navMap'),
    onPinClick: (pin) => select(pin),
    onMapClick: () => select(null),
    // Outside the service area: judged by the barangay outlines when loaded (Laguna de Bay is outside too).
    onMove: (c) => { $('#outside', root).hidden = outlines ? placeAt(outlines, c.lat, c.lng).inArea : distanceKm(c, city) <= cfg.serviceRadiusKm; },
    onTilesUnavailable: () => toast(t('mapOffline')),
  });

  // Overlays cover the top and bottom of the map: centre things in the visible gap between them.
  function focus(lat, lng, z) {
    const box = $('#map', root).getBoundingClientRect();
    const top = $('.map-top', root).getBoundingClientRect().bottom - box.top;
    const bottom = $('.map-bottom', root).getBoundingClientRect().top - box.top;
    map.focus(lat, lng, z, bottom > top + 80 ? (top + bottom) / 2 + 20 : null);
  }

  const inArea = (p) => !barangay || p.barangay === barangay;
  let outlines = null;

  // Glance card: on phones it folds to the counts so the map stays visible; the choice is remembered.
  const glance = $('#glance', root);
  const phone = matchMedia('(max-width: 767px)');
  function foldGlance(folded) {
    glance.classList.toggle('folded', folded);
    const b = $('#glance-toggle', root);
    b.setAttribute('aria-expanded', String(!folded));
    b.setAttribute('aria-label', t(folded ? 'glanceMore' : 'glanceLess'));
    b.title = t(folded ? 'glanceMore' : 'glanceLess');
  }
  foldGlance(phone.matches && localStorage.getItem('pp-glance') !== 'open');
  $('#glance-toggle', root).addEventListener('click', () => {
    const folded = !glance.classList.contains('folded');
    localStorage.setItem('pp-glance', folded ? 'folded' : 'open');
    foldGlance(folded);
  });

  /** Move to a barangay and outline it (or back to the whole city). */
  function showBarangay(name, zoom = 16) {
    const c = name ? centerOf(outlines, name) : null;
    map.setOutline(name ? outlineOf(outlines, name) : []);
    if (c) focus(c.lat, c.lng, zoom);
    else focus(city.lat, city.lng, cfg.map.zoom);
  }

  function select(pin) {
    selected = pin;
    map.select(pin ? pin.id : null);
    render($('#preview', root), pin ? html`<a class="preview-chip" href="#/report/${pin.id}?from=map">
      ${ic('pin', 18, `style="color:var(--${pin.color})"`)}<span class="ellipsis">${pin.title} · ${days(pin.ageDays)}</span></a>` : '');
  }

  function draw() {
    const area = pins.filter(inArea);
    map.setPins(area.filter((p) => !filter || p.level === filter).map((p) => ({ ...p, label: `${p.title} · ${days(p.ageDays)}` })));
    if (selected && (!inArea(selected) || (filter && selected.level !== filter))) select(null);

    $('#brgy-label', root).textContent = barangay ? `Brgy. ${barangay}` : t('allBarangays');
    $('#glance-sub', root).textContent = barangay ? `Brgy. ${barangay} · ${cfg.areaName}` : cfg.areaName;
    render($('#stats', root), LEVELS.map(([level, color, key]) => html`
      <button class="glance-stat ${color}" type="button" data-level="${level}" aria-pressed="${filter === level}">
        <span class="num">${String(area.filter((p) => p.level === level).length).padStart(2, '0')}</span><span class="lbl">${t(key)}</span></button>`));
    const oldest = area.filter((p) => p.level !== 'RESOLVED').sort((a, b) => b.ageDays - a.ageDays)[0];
    const foot = $('#oldest', root);
    foot.classList.toggle('ok', !oldest);
    render(foot, oldest
      ? html`${ic('warning', 14)}<button type="button" data-oldest="${oldest.id}">${t('oldestOpen', { d: days(oldest.ageDays) })}</button>`
      : html`${ic('check', 14)}<span>${t('noOpen')}</span>`);
    return oldest;
  }

  $('#stats', root).addEventListener('click', (e) => {
    const b = e.target.closest('[data-level]');
    if (!b) return;
    filter = filter === b.dataset.level ? null : b.dataset.level;
    draw();
  });
  $('#oldest', root).addEventListener('click', (e) => {
    const pin = pins.find((p) => String(p.id) === e.target.closest('[data-oldest]')?.dataset.oldest);
    if (pin) { select(pin); focus(pin.lat, pin.lng); }
  });
  $('#brgy', root).addEventListener('change', (e) => {
    barangay = e.target.value;
    filter = null;
    showBarangay(barangay);
    draw();
  });
  $('#search', root).addEventListener('submit', (e) => {
    e.preventDefault();
    const q = $('#q', root).value.trim();
    go('#/search' + (q ? '?q=' + encodeURIComponent(q) : ''));
  });
  const home = () => focus(city.lat, city.lng, cfg.map.zoom);
  $('#city', root).addEventListener('click', () => {
    barangay = '';
    $('#brgy', root).value = '';
    filter = null;
    showBarangay('');
    draw();
  });
  $('#back-city', root).addEventListener('click', home);
  $('#zin', root).addEventListener('click', () => map.zoomIn());
  $('#zout', root).addEventListener('click', () => map.zoomOut());
  $('#sos', root).addEventListener('click', emergencySheet);
  $('#legend', root).addEventListener('click', legendSheet);
  // Refresh (QA): fetch the latest verified pins without reopening the page.
  async function loadPins() {
    try {
      pins = (await get('/api/map/pins')).pins;
      return draw();
    } catch (err) { toastError(err); return null; }
  }
  $('#reload', root).addEventListener('click', (e) => busy(e.currentTarget, async () => {
    e.currentTarget.classList.add('spin');
    try { if (await loadPins() !== null) toast(t('mapUpdated')); } finally { $('#reload', root)?.classList.remove('spin'); }
  }));

  // Open on the city, then on the resident's own barangay, outlined, once the outlines are in.
  requestAnimationFrame(() => {
    home();
    loadBarangays().then((list) => {
      outlines = list;
      if (list && barangay && root.isConnected) showBarangay(barangay, 15);
    });
  });
  draw();
  const oldest = await loadPins();
  if (oldest) select(oldest);
  return () => map.destroy();
}
