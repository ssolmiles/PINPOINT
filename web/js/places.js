// Barangay outlines of San Pedro, Laguna (OpenStreetMap, ODbL), shared with the server's Barangays.java so the
// browser and the server agree on which barangay a pin is in (QA, Josh: accurate mapping, barangay and pinning).
// Maharlika and San Lorenzo Ruiz are points only in OpenStreetMap; borders get a little slack.

const KX = 107800;   // metres per degree of longitude at 14.35° N
const KY = 110600;   // metres per degree of latitude
const POINT_RADIUS_M = 300;
const POINT_ACCEPT_M = 600;
const BORDER_SLACK_M = 150;

let loading = null;

/** The outlines, loaded once; null when the file cannot be read (then every check passes, as on the server). */
export function loadBarangays() {
  loading ||= fetch('/assets/san-pedro-barangays.json')
    .then((r) => (r.ok ? r.json() : null))
    .then((d) => (d ? d.barangays.map((b) => ({ ...b, area: b.rings.reduce((s, r) => s + Math.abs(area(r)), 0) })) : null))
    .catch(() => { loading = null; return null; });
  return loading;
}

function area(ring) {
  let a = 0;
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) a += ring[j][0] * KX * ring[i][1] * KY - ring[i][0] * KX * ring[j][1] * KY;
  return a / 2;
}
const metres = (lat, lng, b) => Math.hypot((lng - b.center[0]) * KX, (lat - b.center[1]) * KY);
function contains(b, lat, lng) {
  let inside = false;
  for (const r of b.rings) {
    for (let i = 0, j = r.length - 1; i < r.length; j = i++) {
      const [xi, yi] = r[i];
      const [xj, yj] = r[j];
      if ((yi > lat) !== (yj > lat) && lng < ((xj - xi) * (lat - yi)) / (yj - yi) + xi) inside = !inside;
    }
  }
  return inside;
}
function edge(b, lat, lng) {
  let best = Infinity;
  for (const r of b.rings) {
    for (let i = 0; i + 1 < r.length; i++) {
      const ax = (r[i][0] - lng) * KX; const ay = (r[i][1] - lat) * KY;
      const dx = (r[i + 1][0] - lng) * KX - ax; const dy = (r[i + 1][1] - lat) * KY - ay;
      const len2 = dx * dx + dy * dy;
      const t = len2 ? Math.max(0, Math.min(1, -(ax * dx + ay * dy) / len2)) : 0;
      best = Math.min(best, Math.hypot(ax + t * dx, ay + t * dy));
    }
  }
  return best;
}

/**
 * Where a point is: { barangay, acceptable: [names], inArea }. barangay is a point-only barangay close by, else
 * the outline it is in (the smaller one where outlines overlap), else one within the border slack.
 */
export function placeAt(list, lat, lng) {
  if (!list) return { barangay: null, acceptable: [], inArea: true, known: false };
  const points = list.filter((b) => !b.rings.length);
  const shapes = list.filter((b) => b.rings.length);
  const near = points.map((b) => [b, metres(lat, lng, b)]).filter(([, d]) => d <= POINT_RADIUS_M).sort((a, b) => a[1] - b[1])[0];
  const inside = shapes.filter((b) => contains(b, lat, lng)).sort((a, b) => a.area - b.area)[0];
  const border = shapes.map((b) => [b, edge(b, lat, lng)]).filter(([, d]) => d <= BORDER_SLACK_M).sort((a, b) => a[1] - b[1])[0];
  const acceptable = list.filter((b) => (b.rings.length ? contains(b, lat, lng) || edge(b, lat, lng) <= BORDER_SLACK_M
    : metres(lat, lng, b) <= POINT_ACCEPT_M)).map((b) => b.name);
  return { barangay: near?.[0].name || inside?.name || border?.[0].name || null, acceptable, inArea: acceptable.length > 0, known: true };
}

/** The outline rings ([lng, lat] points) of a barangay, or [] for a point-only one. */
export const outlineOf = (list, name) => list?.find((b) => b.name === name)?.rings || [];

/** A point well inside a barangay, { lat, lng }, or null. */
export function centerOf(list, name) {
  const b = list?.find((x) => x.name === name);
  return b ? { lat: b.center[1], lng: b.center[0] } : null;
}
