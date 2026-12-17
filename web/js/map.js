// Lightweight interactive map in plain JavaScript (no libraries).
// OpenStreetMap tiles tinted to the design's map palette (plain land colour when offline), design-style hazard
// markers, and colour clusters when zoomed out (design screen 25). Drag, wheel/pinch zoom, tap and keyboard.
import { icon, marker } from './icons.js';
import { t } from './i18n.js';

const TILE = 256;
const TILE_URL = (z, x, y) => `https://tile.openstreetmap.org/${z}/${x}/${y}.png`;
const MIN_ZOOM = 11;
const MAX_ZOOM = 19;
const CLUSTER_BELOW = 15;   // at zoom 14 and out, pins collapse into one cluster per colour
let tilesWarned = false;

function project(lat, lng, z) {
  const size = TILE * 2 ** z;
  const sin = Math.min(Math.max(Math.sin((lat * Math.PI) / 180), -0.9999), 0.9999);
  return { x: ((lng + 180) / 360) * size, y: (0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI)) * size };
}

function unproject(x, y, z) {
  const size = TILE * 2 ** z;
  return { lat: (Math.atan(Math.sinh(Math.PI * (1 - (2 * y) / size))) * 180) / Math.PI, lng: (x / size) * 360 - 180 };
}

/** Great-circle distance in kilometres. */
export function distanceKm(a, b) {
  const rad = Math.PI / 180;
  const h = Math.sin(((b.lat - a.lat) * rad) / 2) ** 2
    + Math.cos(a.lat * rad) * Math.cos(b.lat * rad) * Math.sin(((b.lng - a.lng) * rad) / 2) ** 2;
  return 12742 * Math.asin(Math.sqrt(h));
}

/**
 * opts: center, zoom, label, onPinClick(pin), onMapClick(latLng), onMove(center), onTilesUnavailable()
 * Pins: { id, lat, lng, color: red|amber|green, label }
 */
export function createMap(container, opts = {}) {
  let center = { ...opts.center };
  let zoom = opts.zoom || 16;
  let pins = [];
  let selectedId = null;
  let picker = null;
  let outline = [];   // rings of [lng, lat] points
  let width = 0;
  let height = 0;
  let tilesFailed = 0;
  let tilesLoaded = 0;
  const tileCache = new Map();

  container.classList.add('pp-map');
  container.tabIndex = 0;
  container.setAttribute('role', 'application');
  container.setAttribute('aria-label', opts.label || t('navMap'));
  container.innerHTML = `<div class="pp-tiles"></div><svg class="pp-outline" aria-hidden="true"></svg><div class="pp-markers"></div>
    <div class="pp-attrib">© <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a></div>`;
  const tilesEl = container.querySelector('.pp-tiles');
  const markersEl = container.querySelector('.pp-markers');
  const outlineEl = container.querySelector('.pp-outline');

  function renderOutline(tl = topLeft()) {
    if (!outline.length) { outlineEl.innerHTML = ''; return; }
    const d = outline.map((ring) => 'M' + ring.map(([lng, lat]) => { const s = toScreen(lat, lng, tl); return s.x + ' ' + s.y; }).join('L') + 'Z').join('');
    outlineEl.setAttribute('viewBox', `0 0 ${width} ${height}`);
    outlineEl.innerHTML = `<path d="${d}" fill-rule="evenodd"/>`;
  }

  const topLeft = () => {
    const c = project(center.lat, center.lng, zoom);
    return { x: c.x - width / 2, y: c.y - height / 2 };
  };
  const toScreen = (lat, lng, tl) => {
    const p = project(lat, lng, zoom);
    return { x: Math.round(p.x - tl.x), y: Math.round(p.y - tl.y) };
  };

  function renderTiles(tl) {
    const n = 2 ** zoom;
    const keep = new Set();
    for (let tx = Math.floor(tl.x / TILE); tx <= Math.floor((tl.x + width) / TILE); tx++) {
      for (let ty = Math.floor(tl.y / TILE); ty <= Math.floor((tl.y + height) / TILE); ty++) {
        if (ty < 0 || ty >= n) continue;
        const key = `${zoom}/${tx}/${ty}`;
        keep.add(key);
        let img = tileCache.get(key);
        if (!img) {
          img = new Image();
          img.alt = '';
          img.decoding = 'async';
          img.referrerPolicy = 'strict-origin-when-cross-origin';
          img.onload = () => { tilesLoaded++; };
          img.onerror = () => {
            img.remove();
            if (++tilesFailed === 4 && !tilesLoaded && !tilesWarned && opts.onTilesUnavailable) {
              tilesWarned = true;
              opts.onTilesUnavailable();
            }
          };
          img.src = TILE_URL(zoom, ((tx % n) + n) % n, ty);
          tileCache.set(key, img);
          tilesEl.appendChild(img);
        }
        img.style.left = `${Math.round(tx * TILE - tl.x)}px`;
        img.style.top = `${Math.round(ty * TILE - tl.y)}px`;
      }
    }
    for (const [key, img] of tileCache) if (!keep.has(key)) { img.remove(); tileCache.delete(key); }
  }

  function renderMarkers(tl = topLeft()) {
    let out = '';
    if (zoom < CLUSTER_BELOW && pins.length) {
      // One cluster per colour, placed at the average position of its pins.
      const groups = {};
      for (const p of pins) (groups[p.color] ||= []).push(p);
      for (const [color, list] of Object.entries(groups)) {
        const lat = list.reduce((s, p) => s + p.lat, 0) / list.length;
        const lng = list.reduce((s, p) => s + p.lng, 0) / list.length;
        const s = toScreen(lat, lng, tl);
        out += `<button type="button" class="pp-cluster ${color}" data-cluster="${color}" style="left:${s.x}px;top:${s.y}px"
          aria-label="${t('clusterLabel', { n: list.length })}">${icon('pin', 16)}${list.length}</button>`;
      }
    } else {
      for (const p of pins) {
        const s = toScreen(p.lat, p.lng, tl);
        out += `<button type="button" class="pp-marker marker ${p.color}${p.id === selectedId ? ' selected' : ''}" data-id="${p.id}"
          style="left:${s.x}px;top:${s.y}px" title="${p.label || ''}" aria-label="${p.label || ''}">${icon('pin', 20)}</button>`;
      }
    }
    if (picker) {
      const s = toScreen(picker.lat, picker.lng, tl);
      out += `<div class="pp-picker" style="left:${s.x}px;top:${s.y}px">${icon('pin', 44, 'fill="var(--surface)"')}</div>`;
    }
    markersEl.innerHTML = out;
  }

  function redraw() {
    if (!width || !height) return;
    const tl = topLeft();
    renderTiles(tl);
    renderOutline(tl);
    renderMarkers(tl);
    opts.onMove?.({ ...center });
  }

  function setZoom(z, anchor) {
    const nz = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, z));
    if (nz === zoom) return;
    if (anchor) {   // keep the point under the cursor fixed
      const tl = topLeft();
      const at = unproject(tl.x + anchor.x, tl.y + anchor.y, zoom);
      const p = project(at.lat, at.lng, nz);
      center = unproject(p.x - anchor.x + width / 2, p.y - anchor.y + height / 2, nz);
    }
    zoom = nz;
    redraw();
  }

  function panBy(dx, dy) {
    const c = project(center.lat, center.lng, zoom);
    center = unproject(c.x + dx, c.y + dy, zoom);
    redraw();
  }

  // ---- pointer handling: drag to pan, tap to select/place, pinch to zoom
  const pointers = new Map();
  let drag = null;
  let pinch = null;

  container.addEventListener('pointerdown', (e) => {
    if (e.target.closest('.pp-attrib')) return;
    container.setPointerCapture(e.pointerId);
    pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (pointers.size === 1) drag = { x: e.clientX, y: e.clientY, moved: 0, target: e.target };
    else if (pointers.size === 2) {
      const [a, b] = [...pointers.values()];
      pinch = { dist: Math.hypot(a.x - b.x, a.y - b.y), zoom };
      drag = null;
    }
  });
  container.addEventListener('pointermove', (e) => {
    if (!pointers.has(e.pointerId)) return;
    pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (pinch && pointers.size === 2) {
      const [a, b] = [...pointers.values()];
      setZoom(pinch.zoom + Math.round(Math.log2(Math.hypot(a.x - b.x, a.y - b.y) / pinch.dist)));
      return;
    }
    if (!drag) return;
    const dx = e.clientX - drag.x;
    const dy = e.clientY - drag.y;
    drag.moved += Math.abs(dx) + Math.abs(dy);
    drag.x = e.clientX;
    drag.y = e.clientY;
    if (drag.moved > 4) container.classList.add('dragging');
    panBy(-dx, -dy);
  });
  const end = (e) => {
    if (!pointers.delete(e.pointerId)) return;
    if (pointers.size < 2) pinch = null;
    if (drag && e.type === 'pointerup' && drag.moved <= 6) tap(e, drag.target);
    drag = null;
    container.classList.remove('dragging');
  };
  container.addEventListener('pointerup', end);
  container.addEventListener('pointercancel', end);

  function tap(e, target) {
    const m = target.closest?.('[data-id]');
    const cluster = target.closest?.('[data-cluster]');
    if (m) {
      const pin = pins.find((p) => String(p.id) === m.dataset.id);
      if (pin) opts.onPinClick?.(pin);
    } else if (cluster) {
      setZoom(CLUSTER_BELOW);
    } else if (opts.onMapClick) {
      const r = container.getBoundingClientRect();
      const tl = topLeft();
      opts.onMapClick(unproject(tl.x + e.clientX - r.left, tl.y + e.clientY - r.top, zoom));
    }
  }

  let wheel = 0;
  container.addEventListener('wheel', (e) => {
    e.preventDefault();
    wheel += e.deltaY;
    if (Math.abs(wheel) < 60) return;
    const r = container.getBoundingClientRect();
    setZoom(zoom + (wheel < 0 ? 1 : -1), { x: e.clientX - r.left, y: e.clientY - r.top });
    wheel = 0;
  }, { passive: false });

  container.addEventListener('keydown', (e) => {
    if (e.target !== container) return;
    const keys = { ArrowLeft: [-80, 0], ArrowRight: [80, 0], ArrowUp: [0, -80], ArrowDown: [0, 80] };
    if (keys[e.key]) { e.preventDefault(); panBy(...keys[e.key]); }
    if (e.key === '+' || e.key === '=') setZoom(zoom + 1);
    if (e.key === '-') setZoom(zoom - 1);
  });

  const ro = new ResizeObserver(() => {
    width = container.clientWidth;
    height = container.clientHeight;
    redraw();
  });
  ro.observe(container);

  return {
    setPins(list) { pins = list; renderMarkers(); },
    select(id) { selectedId = id; renderMarkers(); },
    zoomIn() { setZoom(zoom + 1); },
    zoomOut() { setZoom(zoom - 1); },
    /** Centre on a point; screenY moves it off-centre when overlays cover part of the map. */
    focus(lat, lng, z, screenY) {
      center = { lat, lng };
      if (z) zoom = z;
      if (screenY != null && height) {
        const c = project(lat, lng, zoom);
        center = unproject(c.x, c.y + (height / 2 - screenY), zoom);
      }
      redraw();
    },
    setPicker(p) { picker = p; renderMarkers(); },
    /** Draw a barangay outline (rings of [lng, lat]); an empty list clears it. */
    setOutline(rings) { outline = rings || []; renderOutline(); },
    destroy() { ro.disconnect(); },
  };
}
