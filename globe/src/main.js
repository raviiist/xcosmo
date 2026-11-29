// XCosmo holographic globe — three.js scene shown inside the app's WebView.
// Scene frame: TEME/inertial, 1 unit = 1 Earth radius. Z = north. The Earth group is rotated by GMST.
import * as THREE from 'three';
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js';
import { json2satrec } from '../node_modules/satellite.js/dist/io.js';
import { propagate, gstime } from '../node_modules/satellite.js/dist/propagation.js';
import * as topojson from 'topojson-client';
import world from 'world-atlas/countries-50m.json';

const RE = 6378.137;
const DEG = Math.PI / 180;
const bridge = window.XC || { onReady() {}, onSelect() {}, onStats() {}, onError() {}, onTime() {} };

// ---------- palette (alien hologram) ----------
const COL = {
  LEO: new THREE.Color('#3DF5FF'),
  MEO: new THREE.Color('#FFC14D'),
  GEO: new THREE.Color('#C77DFF'),
  HEO: new THREE.Color('#7CFF9B'),
  DEB: new THREE.Color('#FF5A7A'),
  RB: new THREE.Color('#FF9A3D'),
  STA: new THREE.Color('#FFFFFF'),
  PIN: new THREE.Color('#FFF35C'),
};

// ---------- renderer / scene ----------
const LITE = /[?&]lite=1/.test(location.search);
const canvas = document.getElementById('c');
canvas.addEventListener('webglcontextlost', e => { e.preventDefault(); console.log('globe error: webgl context lost'); try { bridge.onError('WebGL context lost'); } catch (x) {} });
const renderer = new THREE.WebGLRenderer({ canvas, antialias: !LITE, alpha: false, powerPreference: LITE ? 'default' : 'high-performance' });
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, LITE ? 1.0 : 1.5));
renderer.setClearColor(0x01020a, 1);
const scene = new THREE.Scene();
const camera = new THREE.PerspectiveCamera(45, 1, 0.01, 2000);
camera.up.set(0, 0, 1);
camera.position.set(3.2, -2.2, 1.4);
const controls = new OrbitControls(camera, canvas);
controls.enableDamping = true;
controls.dampingFactor = 0.08;
controls.minDistance = 1.25;
controls.maxDistance = 60;
controls.enablePan = false;
controls.rotateSpeed = 0.6;
controls.zoomSpeed = 0.9;
controls.autoRotate = false;

// ---------- starfield ----------
{
  const n = LITE ? 1500 : 3000, pos = new Float32Array(n * 3), col = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) {
    const u = Math.random() * 2 - 1, t = Math.random() * Math.PI * 2, r = 600 + Math.random() * 300;
    const s = Math.sqrt(1 - u * u);
    pos.set([r * s * Math.cos(t), r * s * Math.sin(t), r * u], i * 3);
    const tint = Math.random();
    const c = tint < 0.15 ? [0.6, 0.7, 1] : tint < 0.25 ? [1, 0.8, 0.9] : [0.85, 0.9, 1];
    const b = 0.35 + Math.random() * 0.65;
    col.set([c[0] * b, c[1] * b, c[2] * b], i * 3);
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  g.setAttribute('color', new THREE.BufferAttribute(col, 3));
  scene.add(new THREE.Points(g, new THREE.PointsMaterial({ size: 1.6, sizeAttenuation: false, vertexColors: true, transparent: true, opacity: 0.85, depthWrite: false })));
}

// ---------- Earth ----------
const earth = new THREE.Group();           // rotates with GMST about Z
scene.add(earth);
const sunDir = new THREE.Vector3(1, 0, 0);  // inertial

// land mask texture rendered from Natural Earth (via world-atlas) at start-up
const landTex = (() => {
  const W = 2048, H = 1024;
  const cv = document.createElement('canvas'); cv.width = W; cv.height = H;
  const ctx = cv.getContext('2d');
  ctx.fillStyle = '#000'; ctx.fillRect(0, 0, W, H);
  ctx.fillStyle = '#fff';
  const land = topojson.feature(world, world.objects.land);
  const proj = (lon, lat) => [(lon + 180) / 360 * W, (90 - lat) / 180 * H];
  const drawPoly = (rings) => {
    ctx.beginPath();
    for (const ring of rings) {
      let prev = null;
      ring.forEach(([lon, lat], i) => {
        const [x, y] = proj(lon, lat);
        if (i === 0 || (prev && Math.abs(lon - prev) > 180)) ctx.moveTo(x, y); else ctx.lineTo(x, y);
        prev = lon;
      });
      ctx.closePath();
    }
    ctx.fill('evenodd');
  };
  for (const f of land.features) {
    const g = f.geometry;
    if (g.type === 'Polygon') drawPoly(g.coordinates);
    else if (g.type === 'MultiPolygon') g.coordinates.forEach(drawPoly);
  }
  const t = new THREE.CanvasTexture(cv);
  t.colorSpace = THREE.NoColorSpace;
  t.minFilter = THREE.LinearMipmapLinearFilter;
  t.anisotropy = 4;
  return t;
})();

const earthMat = new THREE.ShaderMaterial({
  uniforms: {
    land: { value: landTex },
    sunDirE: { value: new THREE.Vector3(1, 0, 0) },   // sun direction in Earth-fixed frame
    time: { value: 0 },
  },
  vertexShader: `
    varying vec3 vN; varying vec3 vP; varying vec2 vUv; varying vec3 vView;
    void main(){
      vUv = uv;
      vP = normalize(position);
      vN = normalize(normalMatrix * normal);
      vec4 mv = modelViewMatrix * vec4(position,1.0);
      vView = normalize(-mv.xyz);
      gl_Position = projectionMatrix * mv;
    }`,
  fragmentShader: `
    uniform sampler2D land; uniform vec3 sunDirE; uniform float time;
    varying vec3 vN; varying vec3 vP; varying vec2 vUv; varying vec3 vView;
    void main(){
      vec3 P = vec3(vP.x, -vP.z, vP.y);   // geometry space (poles on Y) -> Earth-fixed (poles on Z)
      float lat = asin(clamp(P.z,-1.0,1.0));
      float lon = atan(P.y, P.x);
      vec2 uv = vec2((lon + 3.14159265)/(6.2831853), (lat + 1.5707963)/3.14159265);
      float l = texture2D(land, uv).r;
      // dot matrix on land
      float rows = 180.0;
      float cl = max(cos(lat), 0.05);
      vec2 g = vec2(uv.x * rows * 2.0 * cl, uv.y * rows);
      vec2 f = fract(g) - 0.5;
      float dotm = smoothstep(0.36, 0.18, length(f));
      float day = dot(P, normalize(sunDirE));
      float dayK = smoothstep(-0.12, 0.25, day);
      vec3 ocean = mix(vec3(0.004,0.012,0.035), vec3(0.01,0.05,0.10), dayK);
      vec3 landDay = vec3(0.25,0.95,1.0);
      vec3 landNight = vec3(0.45,0.25,0.95);
      vec3 lc = mix(landNight*0.55, landDay, dayK);
      vec3 col = ocean + l * (lc * (0.18 + 0.82*dotm) * (0.35 + 0.65*dayK));
      // night-side "city" shimmer on land
      float sparkle = step(0.985, fract(sin(dot(floor(g), vec2(12.9898,78.233))) * 43758.5453));
      col += l * (1.0-dayK) * sparkle * dotm * vec3(1.0,0.75,0.35) * 0.9;
      // terminator glow
      col += vec3(1.0,0.45,0.2) * 0.18 * exp(-pow(day*9.0,2.0));
      // scan band
      float band = exp(-pow((P.z - sin(time*0.25))*14.0, 2.0));
      col += vec3(0.1,0.9,1.0) * band * 0.10;
      // grid every 15 degrees
      float gl = abs(fract(lat/0.2617994+0.5)-0.5); float go = abs(fract(lon/0.2617994+0.5)-0.5);
      float grid = (1.0 - smoothstep(0.0, 0.025, gl)) + (1.0 - smoothstep(0.0, 0.025*1.0/cl, go));
      col += vec3(0.15,0.6,0.9) * clamp(grid,0.0,1.0) * 0.07;
      // fresnel rim
      float fr = pow(1.0 - max(dot(vN, vView),0.0), 3.0);
      col += vec3(0.2,0.85,1.0) * fr * 0.55;
      gl_FragColor = vec4(col, 1.0);
    }`,
});
const earthMesh = new THREE.Mesh(new THREE.SphereGeometry(1, LITE ? 64 : 96, LITE ? 48 : 72), earthMat);
earthMesh.rotation.x = Math.PI / 2;   // SphereGeometry poles on Y → put them on Z
earth.add(earthMesh);

// atmosphere halo
const atmo = new THREE.Mesh(new THREE.SphereGeometry(1.06, 64, 48), new THREE.ShaderMaterial({
  uniforms: { sunDirE: { value: new THREE.Vector3(1, 0, 0) } },
  vertexShader: `varying vec3 vN; varying vec3 vView; varying vec3 vP;
    void main(){ vP = normalize(position); vN = normalize(normalMatrix*normal); vec4 mv = modelViewMatrix*vec4(position,1.0); vView = normalize(-mv.xyz); gl_Position = projectionMatrix*mv; }`,
  fragmentShader: `uniform vec3 sunDirE; varying vec3 vN; varying vec3 vView; varying vec3 vP;
    void main(){ float i = pow(0.72 - dot(vN, vView), 3.0); float d = smoothstep(-0.4,0.6,dot(vP, normalize(sunDirE)));
      vec3 c = mix(vec3(0.45,0.2,1.0), vec3(0.2,0.9,1.0), d); gl_FragColor = vec4(c, clamp(i,0.0,1.0)*0.9); }`,
  side: THREE.BackSide, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false,
}));
earth.add(atmo);

// coastlines + borders as glowing lines (Earth-fixed)
function toVec(lon, lat, r) {
  const cl = Math.cos(lat * DEG);
  return [r * cl * Math.cos(lon * DEG), r * cl * Math.sin(lon * DEG), r * Math.sin(lat * DEG)];
}
function meshLines(geo, r) {
  const arr = [];
  const add = (coords) => {
    for (let i = 0; i < coords.length - 1; i++) {
      const a = coords[i], b = coords[i + 1];
      if (Math.abs(a[0] - b[0]) > 180) continue;
      arr.push(...toVec(a[0], a[1], r), ...toVec(b[0], b[1], r));
    }
  };
  if (geo.type === 'MultiLineString') geo.coordinates.forEach(add); else if (geo.type === 'LineString') add(geo.coordinates);
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.Float32BufferAttribute(arr, 3));
  return g;
}
const coast = topojson.mesh(world, world.objects.countries, (a, b) => a === b);
const borders = topojson.mesh(world, world.objects.countries, (a, b) => a !== b);
earth.add(new THREE.LineSegments(meshLines(coast, 1.0015), new THREE.LineBasicMaterial({ color: 0x5ff6ff, transparent: true, opacity: 0.85 })));
const borderLines = new THREE.LineSegments(meshLines(borders, 1.0012), new THREE.LineBasicMaterial({ color: 0x8a7dff, transparent: true, opacity: 0.35 }));
earth.add(borderLines);

// GEO belt & orbit-regime shells (inertial, faint)
function ring(radius, color, opacity, dashed) {
  const pts = [];
  for (let i = 0; i <= 256; i++) { const a = i / 256 * Math.PI * 2; pts.push(new THREE.Vector3(radius * Math.cos(a), radius * Math.sin(a), 0)); }
  const g = new THREE.BufferGeometry().setFromPoints(pts);
  const m = dashed ? new THREE.LineDashedMaterial({ color, transparent: true, opacity, dashSize: 0.08, gapSize: 0.06 })
    : new THREE.LineBasicMaterial({ color, transparent: true, opacity });
  const l = new THREE.Line(g, m); if (dashed) l.computeLineDistances(); return l;
}
const geoBelt = ring(42164 / RE, 0xc77dff, 0.35, true);
scene.add(geoBelt);
const meoRing = ring((20200 + RE) / RE, 0xffc14d, 0.12, true);
scene.add(meoRing);

// observer marker (Earth-fixed)
const observer = new THREE.Group();
earth.add(observer);
const obsDot = new THREE.Mesh(new THREE.SphereGeometry(0.012, 16, 12), new THREE.MeshBasicMaterial({ color: 0xfff35c }));
observer.add(obsDot);
const obsRingMat = new THREE.MeshBasicMaterial({ color: 0xfff35c, transparent: true, opacity: 0.8, side: THREE.DoubleSide, depthWrite: false });
const obsRing = new THREE.Mesh(new THREE.RingGeometry(0.02, 0.026, 48), obsRingMat);
observer.add(obsRing);
let horizonLine = null;
observer.visible = false;
let obsLatLon = null;

function setObserver(lat, lon, radiusDeg) {
  obsLatLon = [lat, lon];
  const p = toVec(lon, lat, 1.003);
  obsDot.position.set(...p);
  obsRing.position.set(...p);
  obsRing.lookAt(new THREE.Vector3(...p).multiplyScalar(2));
  observer.visible = true;
  if (horizonLine) { observer.remove(horizonLine); horizonLine.geometry.dispose(); }
  // circle on the ground: where an object at ~550 km is above 10°
  const rad = (radiusDeg || 16.0) * DEG;
  const pts = [];
  const la = lat * DEG, lo = lon * DEG;
  for (let i = 0; i <= 128; i++) {
    const b = i / 128 * Math.PI * 2;
    const lat2 = Math.asin(Math.sin(la) * Math.cos(rad) + Math.cos(la) * Math.sin(rad) * Math.cos(b));
    const lon2 = lo + Math.atan2(Math.sin(b) * Math.sin(rad) * Math.cos(la), Math.cos(rad) - Math.sin(la) * Math.sin(lat2));
    pts.push(new THREE.Vector3(...toVec(lon2 / DEG, lat2 / DEG, 1.004)));
  }
  horizonLine = new THREE.Line(new THREE.BufferGeometry().setFromPoints(pts), new THREE.LineDashedMaterial({ color: 0xfff35c, transparent: true, opacity: 0.6, dashSize: 0.02, gapSize: 0.015 }));
  horizonLine.computeLineDistances();
  observer.add(horizonLine);
}

// ---------- satellites ----------
let sats = [];          // {id, name, rec, cls, kind, color, groups}
let pointsObj = null;
let posAttr, colAttr, sizeAttr;
let filter = { LEO: true, MEO: true, GEO: true, HEO: true, payload: true, debris: true, rocket: true, station: true, onlyIds: null, group: null };
const pinned = new Set();
let selectedId = -1;
let cursor = 0;
let timeOffsetMin = 0;      // minutes relative to now
let speed = 1;              // time multiplier
let simMs = Date.now();
let lastReal = performance.now();
let paused = false;
let catchUp = false;
let frameNo = 0;

const ptsMat = new THREE.ShaderMaterial({
  uniforms: { scale: { value: 1 }, pix: { value: renderer.getPixelRatio() } },
  vertexShader: `
    attribute float size; attribute vec3 color; varying vec3 vC; varying float vS;
    uniform float pix;
    void main(){ vC = color; vec4 mv = modelViewMatrix*vec4(position,1.0);
      vS = size;
      gl_PointSize = size * pix * (2.2 + 6.0 / max(-mv.z, 0.6));
      gl_Position = projectionMatrix*mv; }`,
  fragmentShader: `varying vec3 vC; varying float vS;
    void main(){ if (vS <= 0.0) discard; vec2 d = gl_PointCoord - 0.5; float r = length(d);
      float core = smoothstep(0.22, 0.0, r); float halo = smoothstep(0.5, 0.0, r) * 0.45;
      float a = core + halo; if (a < 0.02) discard; gl_FragColor = vec4(vC * (0.7 + core), a); }`,
  transparent: true, depthWrite: false, blending: THREE.AdditiveBlending,
});

function classify(rec) {
  const periodMin = 2 * Math.PI / rec.no;
  const e = rec.ecco;
  if (e > 0.25) return 'HEO';
  if (periodMin < 128) return 'LEO';
  if (periodMin > 1300 && periodMin < 1580) return 'GEO';
  if (periodMin >= 1580) return 'HEO';
  return 'MEO';
}

function baseColor(s) {
  if (pinned.has(s.id)) return COL.PIN;
  if (s.kind === 'S') return COL.STA;
  if (s.kind === 'D') return COL.DEB;
  if (s.kind === 'R') return COL.RB;
  return COL[s.cls];
}
function baseSize(s) {
  if (s.id === selectedId) return 9;
  if (pinned.has(s.id)) return 6.5;
  if (s.kind === 'S') return 6;
  if (s.kind === 'D') return 2.2;
  return s.cls === 'LEO' ? 2.6 : 3.4;
}
function passesFilter(s) {
  if (filter.onlyIds && !filter.onlyIds.has(s.id) && s.id !== selectedId) return false;
  if (!filter[s.cls]) return s.id === selectedId || pinned.has(s.id);
  if (s.kind === 'D' && !filter.debris) return false;
  if (s.kind === 'R' && !filter.rocket) return false;
  if (s.kind === 'S' && !filter.station) return false;
  if (s.kind === 'P' && !filter.payload) return false;
  if (filter.group && !(s.groups || '').includes(filter.group)) return false;
  return true;
}

function rebuildStyle() {
  if (!pointsObj) return;
  for (let i = 0; i < sats.length; i++) {
    const s = sats[i];
    const c = baseColor(s);
    colAttr.setXYZ(i, c.r, c.g, c.b);
    sizeAttr.setX(i, passesFilter(s) && !s.dead ? baseSize(s) : 0);
  }
  colAttr.needsUpdate = true; sizeAttr.needsUpdate = true;
  sendStats();
}

function sendStats() {
  const st = { LEO: 0, MEO: 0, GEO: 0, HEO: 0, debris: 0, rocket: 0, shown: 0, total: sats.length };
  for (const s of sats) {
    if (s.dead) continue;
    st[s.cls]++;
    if (s.kind === 'D') st.debris++;
    if (s.kind === 'R') st.rocket++;
    if (passesFilter(s)) st.shown++;
  }
  try { bridge.onStats(JSON.stringify(st)); } catch (e) {}
}

async function loadCatalog(url) {
  const res = await fetch(url, { cache: 'no-store' });
  if (!res.ok) throw new Error('catalog ' + res.status);
  buildFromRows(await res.json());
}

function buildFromRows(rows) {   // [[id,name,objectId,epochIso,n,e,i,raan,argp,M,bstar,ndot,nddot,kind,groups],...]
  const list = [];
  for (const r of rows) {
    try {
      const rec = json2satrec({
        OBJECT_NAME: r[1], OBJECT_ID: r[2], EPOCH: r[3], MEAN_MOTION: r[4], ECCENTRICITY: r[5],
        INCLINATION: r[6], RA_OF_ASC_NODE: r[7], ARG_OF_PERICENTER: r[8], MEAN_ANOMALY: r[9],
        EPHEMERIS_TYPE: 0, CLASSIFICATION_TYPE: 'U', NORAD_CAT_ID: r[0], ELEMENT_SET_NO: 999,
        REV_AT_EPOCH: 0, BSTAR: r[10], MEAN_MOTION_DOT: r[11], MEAN_MOTION_DDOT: r[12],
      });
      if (rec.error) continue;
      list.push({ id: r[0], name: r[1], rec, cls: classify(rec), kind: r[13] || 'P', groups: r[14] || '' });
    } catch (e) { /* skip bad element set */ }
  }
  sats = list;
  if (pointsObj) { scene.remove(pointsObj); pointsObj.geometry.dispose(); }
  const g = new THREE.BufferGeometry();
  posAttr = new THREE.BufferAttribute(new Float32Array(sats.length * 3), 3);
  colAttr = new THREE.BufferAttribute(new Float32Array(sats.length * 3), 3);
  sizeAttr = new THREE.BufferAttribute(new Float32Array(sats.length), 1);
  posAttr.setUsage(THREE.DynamicDrawUsage);
  g.setAttribute('position', posAttr); g.setAttribute('color', colAttr); g.setAttribute('size', sizeAttr);
  pointsObj = new THREE.Points(g, ptsMat);
  pointsObj.frustumCulled = false;
  scene.add(pointsObj);
  for (let i = 0; i < sats.length; i++) updateSat(i, new Date(simMs));
  posAttr.needsUpdate = true;
  rebuildStyle();
}

const tmpDate = new Date();
function updateSat(i, date) {
  const s = sats[i];
  let pv = null;
  try { pv = propagate(s.rec, date); } catch (e) { pv = null; }
  const p = pv && pv.position;
  if (!p || isNaN(p.x)) {
    if (!s.dead) { s.dead = true; sizeAttr.setX(i, 0); sizeAttr.needsUpdate = true; }
    posAttr.setXYZ(i, 0, 0, 0);
    return;
  }
  if (s.dead) { s.dead = false; sizeAttr.setX(i, passesFilter(s) ? baseSize(s) : 0); sizeAttr.needsUpdate = true; }
  posAttr.setXYZ(i, p.x / RE, p.y / RE, p.z / RE);
}

// ---------- selection: orbit + ground track + footprint ----------
const selGroup = new THREE.Group(); scene.add(selGroup);
const selGround = new THREE.Group(); earth.add(selGround);
const label = document.getElementById('label');
let selOrbitAt = 0;

function clearSelectionGraphics() {
  for (const g of [selGroup, selGround]) while (g.children.length) { const c = g.children.pop(); c.geometry && c.geometry.dispose(); }
}

function buildSelection() {
  clearSelectionGraphics();
  const s = sats.find(x => x.id === selectedId);
  if (!s) { label.style.display = 'none'; return; }
  const periodMin = 2 * Math.PI / s.rec.no;
  const n = 240;
  const orbit = [], track = [];
  const t0 = simMs;
  for (let k = 0; k <= n; k++) {
    const dt = (k / n) * periodMin * 60000;
    const d = new Date(t0 + dt);
    const pv = propagate(s.rec, d);
    if (!pv.position) continue;
    const p = pv.position;
    orbit.push(new THREE.Vector3(p.x / RE, p.y / RE, p.z / RE));
  }
  // ground track: one period back and one ahead (Earth-fixed)
  const segs = [];
  let prevLon = null, cur = [];
  for (let k = -n; k <= n; k++) {
    const d = new Date(t0 + (k / n) * periodMin * 60000);
    const pv = propagate(s.rec, d);
    if (!pv.position) continue;
    const g = gstime(d);
    const p = pv.position;
    const x = Math.cos(g) * p.x + Math.sin(g) * p.y, y = -Math.sin(g) * p.x + Math.cos(g) * p.y;
    const lon = Math.atan2(y, x) / DEG, lat = Math.atan2(p.z, Math.hypot(x, y)) / DEG;
    if (prevLon !== null && Math.abs(lon - prevLon) > 180) { segs.push(cur); cur = []; }
    cur.push(new THREE.Vector3(...toVec(lon, lat, 1.005)));
    prevLon = lon;
  }
  segs.push(cur);
  const om = new THREE.LineBasicMaterial({ color: baseColor(s), transparent: true, opacity: 0.85 });
  selGroup.add(new THREE.Line(new THREE.BufferGeometry().setFromPoints(orbit), om));
  const tm = new THREE.LineDashedMaterial({ color: 0xfff35c, transparent: true, opacity: 0.7, dashSize: 0.015, gapSize: 0.01 });
  for (const sg of segs) if (sg.length > 1) { const l = new THREE.Line(new THREE.BufferGeometry().setFromPoints(sg), tm); l.computeLineDistances(); selGround.add(l); }
  selOrbitAt = simMs;
  updateFootprint(s);
}

let footprint = null;
let beam = null;
function updateFootprint(s) {
  if (footprint) { selGround.remove(footprint); footprint.geometry.dispose(); footprint = null; }
  if (beam) { selGroup.remove(beam); beam.geometry.dispose(); beam = null; }
  const d = new Date(simMs);
  const pv = propagate(s.rec, d);
  if (!pv.position) return;
  const p = pv.position;
  const g = gstime(d);
  const x = Math.cos(g) * p.x + Math.sin(g) * p.y, y = -Math.sin(g) * p.x + Math.cos(g) * p.y;
  const r = Math.hypot(x, y, p.z);
  const lat = Math.asin(p.z / r), lon = Math.atan2(y, x);
  const rad = Math.acos(RE / r);   // horizon (0° elevation) footprint
  const pts = [];
  for (let i = 0; i <= 128; i++) {
    const b = i / 128 * Math.PI * 2;
    const lat2 = Math.asin(Math.sin(lat) * Math.cos(rad) + Math.cos(lat) * Math.sin(rad) * Math.cos(b));
    const lon2 = lon + Math.atan2(Math.sin(b) * Math.sin(rad) * Math.cos(lat), Math.cos(rad) - Math.sin(lat) * Math.sin(lat2));
    pts.push(new THREE.Vector3(...toVec(lon2 / DEG, lat2 / DEG, 1.006)));
  }
  footprint = new THREE.Line(new THREE.BufferGeometry().setFromPoints(pts), new THREE.LineBasicMaterial({ color: baseColor(s), transparent: true, opacity: 0.55 }));
  selGround.add(footprint);
  // vertical beam from the object to the ground
  const sp = new THREE.Vector3(p.x / RE, p.y / RE, p.z / RE);
  beam = new THREE.Line(new THREE.BufferGeometry().setFromPoints([sp, sp.clone().normalize()]), new THREE.LineBasicMaterial({ color: baseColor(s), transparent: true, opacity: 0.5 }));
  selGroup.add(beam);
}

function select(id, fly) {
  selectedId = id;
  rebuildStyle();
  buildSelection();
  const s = sats.find(x => x.id === id);
  if (s && fly) flyTo(s);
}

function flyTo(s) {
  const pv = propagate(s.rec, new Date(simMs));
  if (!pv.position) return;
  const p = new THREE.Vector3(pv.position.x / RE, pv.position.y / RE, pv.position.z / RE);
  if (filter.onlyIds && filter.onlyIds.size === 1 && pv.velocity) {
    // solo orbit view: look from above the orbit plane so the whole ellipse is visible
    const rp = p.clone().normalize();
    const n = rp.clone().cross(new THREE.Vector3(pv.velocity.x, pv.velocity.y, pv.velocity.z)).normalize();
    startFlight(n.multiplyScalar(0.8).add(rp.multiplyScalar(0.6)).normalize().multiplyScalar(Math.max(p.length() * 2.9, 4.3)));
    return;
  }
  const dist = Math.max(p.length() * 1.9, 2.6);
  startFlight(p.clone().normalize().multiplyScalar(dist));
}
let flight = null;
function startFlight(to) { flight = { from: camera.position.clone(), to: to.clone(), t0: performance.now(), dur: 1400 }; }


// ---------- custom object from a user state vector (HPOP ephemeris, TEME km on a fixed time grid) ----------
const CUSTOM_COLOR = 0xff6bd6;
const customGroup = new THREE.Group(); scene.add(customGroup);
const customGround = new THREE.Group(); earth.add(customGround);
const clabel = document.getElementById('clabel');
let custom = null, customBuiltAt = -1e18;
const customMarker = new THREE.Mesh(new THREE.OctahedronGeometry(0.022, 0), new THREE.MeshBasicMaterial({ color: CUSTOM_COLOR }));
const customHalo = new THREE.Mesh(new THREE.SphereGeometry(0.045, 16, 12), new THREE.MeshBasicMaterial({ color: CUSTOM_COLOR, transparent: true, opacity: 0.25, depthWrite: false }));
customMarker.add(customHalo);
customMarker.visible = false; scene.add(customMarker);

function customAt(ms) {
  if (!custom) return null;
  const f = (ms - custom.t0) / custom.dt;
  if (f < 0 || f > custom.n - 1) return null;
  const i = Math.min(custom.n - 2, Math.floor(f)), u = f - i, p = custom.p;
  return [p[3 * i] + (p[3 * i + 3] - p[3 * i]) * u, p[3 * i + 1] + (p[3 * i + 4] - p[3 * i + 1]) * u, p[3 * i + 2] + (p[3 * i + 5] - p[3 * i + 2]) * u];
}
function clearCustomGraphics() {
  for (const g of [customGroup, customGround]) while (g.children.length) { const c = g.children.pop(); c.geometry && c.geometry.dispose(); }
}
function buildCustom() {
  clearCustomGraphics();
  customBuiltAt = simMs;
  if (!custom) return;
  const per = custom.period * 1000;
  // one revolution around the current time (the real, perturbed path — not a Kepler ellipse)
  let a = Math.floor((simMs - per / 2 - custom.t0) / custom.dt), b = Math.ceil((simMs + per / 2 - custom.t0) / custom.dt);
  a = Math.max(0, a); b = Math.min(custom.n - 1, b);
  if (b - a < 2) { a = 0; b = custom.n - 1; }
  const orbit = [];
  for (let i = a; i <= b; i++) orbit.push(new THREE.Vector3(custom.p[3 * i] / RE, custom.p[3 * i + 1] / RE, custom.p[3 * i + 2] / RE));
  customGroup.add(new THREE.Line(new THREE.BufferGeometry().setFromPoints(orbit), new THREE.LineBasicMaterial({ color: CUSTOM_COLOR, transparent: true, opacity: 0.9 })));
  // a thin glowing tube so the propagated orbit stands out among thousands of dots
  if (orbit.length > 3) {
    const curve = new THREE.CatmullRomCurve3(orbit);
    const tube = new THREE.Mesh(new THREE.TubeGeometry(curve, Math.min(600, orbit.length * 2), LITE ? 0.006 : 0.0075, 6, false),
      new THREE.MeshBasicMaterial({ color: CUSTOM_COLOR, transparent: true, opacity: 0.55, depthWrite: false }));
    tube.renderOrder = 5;
    customGroup.add(tube);
  }
  // ground track: one period back and one ahead, Earth-fixed
  let ga = Math.max(0, Math.floor((simMs - per - custom.t0) / custom.dt)), gb = Math.min(custom.n - 1, Math.ceil((simMs + per - custom.t0) / custom.dt));
  const segs = []; let cur = [], prevLon = null;
  const step = Math.max(1, Math.floor((gb - ga) / 900));
  for (let i = ga; i <= gb; i += step) {
    const g = gstime(new Date(custom.t0 + i * custom.dt));
    const x0 = custom.p[3 * i], y0 = custom.p[3 * i + 1], z0 = custom.p[3 * i + 2];
    const x = Math.cos(g) * x0 + Math.sin(g) * y0, y = -Math.sin(g) * x0 + Math.cos(g) * y0;
    const lon = Math.atan2(y, x) / DEG, lat = Math.atan2(z0, Math.hypot(x, y)) / DEG;
    if (prevLon !== null && Math.abs(lon - prevLon) > 180) { segs.push(cur); cur = []; }
    cur.push(new THREE.Vector3(...toVec(lon, lat, 1.005))); prevLon = lon;
  }
  segs.push(cur);
  const tm = new THREE.LineDashedMaterial({ color: CUSTOM_COLOR, transparent: true, opacity: 0.6, dashSize: 0.015, gapSize: 0.01 });
  for (const sg of segs) if (sg.length > 1) { const l = new THREE.Line(new THREE.BufferGeometry().setFromPoints(sg), tm); l.computeLineDistances(); customGround.add(l); }
}
function updateCustom() {
  if (!custom) { customMarker.visible = false; clabel.style.display = 'none'; return; }
  if (Math.abs(simMs - customBuiltAt) > custom.period * 1000 / 30) buildCustom();
  const p = customAt(simMs);
  if (!p) { customMarker.visible = false; clabel.style.display = 'none'; return; }
  customMarker.visible = true;
  customMarker.position.set(p[0] / RE, p[1] / RE, p[2] / RE);
  customHalo.scale.setScalar(1 + 0.25 * Math.sin(performance.now() / 250));
  const v = customMarker.position.clone();
  const pr = v.clone().project(camera);
  if (pr.z < 1 && !isOccluded(v)) {
    clabel.style.display = 'block';
    clabel.style.left = ((pr.x + 1) / 2 * window.innerWidth + 12) + 'px';
    clabel.style.top = ((1 - pr.y) / 2 * window.innerHeight - 10) + 'px';
    clabel.textContent = custom.name + ' · HPOP';
  } else clabel.style.display = 'none';
}
function flyToCustom() {
  if (!custom) return;
  // look from above the orbit plane at the current (or first) point
  let i = Math.round((simMs - custom.t0) / custom.dt); i = Math.max(1, Math.min(custom.n - 2, i));
  const p = new THREE.Vector3(custom.p[3 * i], custom.p[3 * i + 1], custom.p[3 * i + 2]);
  const q = new THREE.Vector3(custom.p[3 * i + 3], custom.p[3 * i + 4], custom.p[3 * i + 5]);
  const rp = p.clone().normalize(), n = p.clone().cross(q.sub(p)).normalize();
  startFlight(n.multiplyScalar(0.8).add(rp.multiplyScalar(0.6)).normalize().multiplyScalar(Math.max(p.length() / RE * 2.9, 4.3)));
}

// ---------- picking ----------
const ray = new THREE.Raycaster();
const ndc = new THREE.Vector2();
let downAt = null;
canvas.addEventListener('pointerdown', e => { downAt = [e.clientX, e.clientY, performance.now()]; });
canvas.addEventListener('pointerup', e => {
  if (!downAt) return;
  const moved = Math.hypot(e.clientX - downAt[0], e.clientY - downAt[1]);
  const quick = performance.now() - downAt[2] < 350;
  downAt = null;
  if (moved > 8 || !quick || !pointsObj) return;
  pick(e.clientX, e.clientY);
});
function pick(cx, cy) {
  const rect = canvas.getBoundingClientRect();
  const W = rect.width, H = rect.height;
  // screen-space nearest point (robust for tiny points)
  const v = new THREE.Vector3();
  let best = -1, bestD = 26 * 26;
  const camDir = camera.position.clone();
  for (let i = 0; i < sats.length; i++) {
    if (sizeAttr.getX(i) <= 0) continue;
    v.set(posAttr.getX(i), posAttr.getY(i), posAttr.getZ(i));
    // hidden behind Earth?
    if (isOccluded(v)) continue;
    v.project(camera);
    if (v.z > 1) continue;
    const sx = (v.x + 1) / 2 * W, sy = (1 - v.y) / 2 * H;
    const d = (sx - (cx - rect.left)) ** 2 + (sy - (cy - rect.top)) ** 2;
    if (d < bestD) { bestD = d; best = i; }
  }
  if (best >= 0) { select(sats[best].id, false); try { bridge.onSelect(sats[best].id); } catch (e) {} }
  else { selectedId = -1; rebuildStyle(); clearSelectionGraphics(); label.style.display = 'none'; try { bridge.onSelect(-1); } catch (e) {} }
}
const tmpV = new THREE.Vector3();
function isOccluded(p) {
  // segment camera→p intersects unit sphere before reaching p?
  const o = camera.position; tmpV.copy(p).sub(o);
  const L = tmpV.length(); tmpV.divideScalar(L);
  const b = o.dot(tmpV), c = o.lengthSq() - 1;
  const disc = b * b - c;
  if (disc < 0) return false;
  const t = -b - Math.sqrt(disc);
  return t > 0 && t < L;
}

// ---------- resize / loop ----------
function resize() {
  const w = window.innerWidth, h = window.innerHeight;
  renderer.setSize(w, h, false);
  camera.aspect = w / Math.max(h, 1);
  camera.updateProjectionMatrix();
}
window.addEventListener('resize', resize);
resize();

const t0Boot = performance.now();
let _frameRef = null;
let statT = 0, timeT = 0;
function frame() {
  requestAnimationFrame(_frameRef);
  if (canvas.clientWidth && (Math.abs(canvas.clientWidth * renderer.getPixelRatio() - canvas.width) > 2 || Math.abs(canvas.clientHeight * renderer.getPixelRatio() - canvas.height) > 2)) resize();
  const now = performance.now();
  const dtReal = now - lastReal; lastReal = now;
  if (!paused) {
    if (speed === 1 && timeOffsetMin === 0) simMs = Date.now();
    else simMs += dtReal * speed;
  }
  const date = new Date(simMs);
  const g = gstime(date);
  earth.rotation.z = g;
  // Sun direction (inertial) → Earth-fixed for shaders
  const jd = simMs / 86400000 + 2440587.5;
  const nD = jd - 2451545.0;
  const L = (280.460 + 0.9856474 * nD) * DEG, Gm = (357.528 + 0.9856003 * nD) * DEG;
  const lam = L + (1.915 * Math.sin(Gm) + 0.020 * Math.sin(2 * Gm)) * DEG, eps = (23.439 - 0.0000004 * nD) * DEG;
  sunDir.set(Math.cos(lam), Math.cos(eps) * Math.sin(lam), Math.sin(eps) * Math.sin(lam));
  const se = new THREE.Vector3(Math.cos(g) * sunDir.x + Math.sin(g) * sunDir.y, -Math.sin(g) * sunDir.x + Math.cos(g) * sunDir.y, sunDir.z);
  earthMat.uniforms.sunDirE.value.copy(se);
  atmo.material.uniforms.sunDirE.value.copy(se);
  earthMat.uniforms.time.value = (now - t0Boot) / 1000;

  // propagate a slice of objects each frame
  if (pointsObj && sats.length) {
    const fast = Math.abs(speed) > 30;
    const batch = catchUp ? sats.length : (fast ? Math.min(sats.length, 3000) : Math.min(sats.length, 1200));
    catchUp = false;
    for (let k = 0; k < batch; k++) {
      updateSat(cursor, date);
      cursor = (cursor + 1) % sats.length;
    }
    // selected object every frame
    const si = selectedId >= 0 ? sats.findIndex(x => x.id === selectedId) : -1;
    if (si >= 0) updateSat(si, date);
    posAttr.needsUpdate = true;
    if (si >= 0) {
      if (Math.abs(simMs - selOrbitAt) > 60000 * (Math.abs(speed) > 1 ? 10 : 2)) buildSelection(); else updateFootprint(sats[si]);
      tmpV.set(posAttr.getX(si), posAttr.getY(si), posAttr.getZ(si));
      const occl = isOccluded(tmpV);
      const pr = tmpV.clone().project(camera);
      if (pr.z < 1 && !occl) {
        label.style.display = 'block';
        label.style.left = ((pr.x + 1) / 2 * window.innerWidth + 12) + 'px';
        label.style.top = ((1 - pr.y) / 2 * window.innerHeight - 10) + 'px';
        label.textContent = sats[si].name;
      } else label.style.display = 'none';
    }
  }
  updateCustom();
  // pulsing observer ring
  const pulse = 1 + 0.5 * Math.sin(now / 300);
  obsRing.scale.setScalar(pulse);
  obsRingMat.opacity = 0.9 - 0.4 * (pulse - 0.5);

  if (flight) {
    const t = Math.min(1, (now - flight.t0) / flight.dur);
    const k = t * t * (3 - 2 * t);
    // move along the sphere (never through the Earth): slerp direction, lerp distance
    const r0 = flight.from.length(), r1 = flight.to.length();
    const a = flight.from.clone().normalize(), b = flight.to.clone().normalize();
    const ang = Math.acos(Math.min(1, Math.max(-1, a.dot(b))));
    let dir;
    if (ang < 1e-4) dir = b;
    else {
      const sa = Math.sin(ang);
      dir = a.multiplyScalar(Math.sin((1 - k) * ang) / sa).add(b.multiplyScalar(Math.sin(k * ang) / sa)).normalize();
    }
    camera.position.copy(dir.multiplyScalar(r0 + (r1 - r0) * k));
    if (t >= 1) flight = null;
  }
  controls.update();
  renderer.render(scene, camera);
  frameNo++;
  if (frameNo === 90 || frameNo === 600) {
    try {
      const gl = renderer.getContext(); const px = new Uint8Array(4); const out = [];
      for (const [fx, fy] of [[0.5, 0.5], [0.5, 0.35], [0.2, 0.8]]) {
        gl.readPixels(Math.floor(canvas.width * fx), Math.floor(canvas.height * fy), 1, 1, gl.RGBA, gl.UNSIGNED_BYTE, px); out.push(Array.from(px).join('/'));
      }
      console.log('globe frame ' + frameNo + ': pixels ' + out.join(' ') + ' calls=' + renderer.info.render.calls + ' tris=' + renderer.info.render.triangles +
        ' pts=' + renderer.info.render.points + ' glErr=' + gl.getError() + ' vis=' + document.visibilityState + ' cam=' + camera.position.toArray().map(v => v.toFixed(2)).join(','));
    } catch (e) { console.log('globe diag failed ' + e); }
  }

  statT += dtReal; timeT += dtReal;
  if (timeT > 500) { timeT = 0; try { bridge.onTime(String(simMs)); } catch (e) {} }
}

// ---------- API for the app ----------
window.XCG = {
  // single-object view (satellite profile): Earth + this object's orbit, track and footprint
  loadRows(rows, focusId) {
    try { buildFromRows(rows); select(focusId, false); const s = sats.find(x => x.id === focusId);
      if (s) { const pv = propagate(s.rec, new Date(simMs)); if (pv.position) { const r = Math.hypot(pv.position.x, pv.position.y, pv.position.z) / RE;
        // look at the orbit from above its plane (tilted), so the whole ellipse is visible
        const rp = new THREE.Vector3(pv.position.x, pv.position.y, pv.position.z).normalize();
        const vv = new THREE.Vector3(pv.velocity.x, pv.velocity.y, pv.velocity.z);
        const n = rp.clone().cross(vv).normalize();
        camera.position.copy(n.multiplyScalar(0.8).add(rp.multiplyScalar(0.6)).normalize().multiplyScalar(Math.max(r * 2.9, 4.3))); } }
      try { bridge.onReady(String(sats.length)); } catch (e) {}
    } catch (e) { try { bridge.onError(String(e)); } catch (x) {} }
  },
  setAutoRotate(on) { controls.autoRotate = !!on; controls.autoRotateSpeed = 0.6; },
  load(url) { loadCatalog(url).then(() => { try { bridge.onReady(String(sats.length)); } catch (e) {} }).catch(e => { try { bridge.onError(String(e)); } catch (x) {} }); },
  setFilter(f) { Object.assign(filter, f); filter.onlyIds = f.onlyIds ? new Set(f.onlyIds) : (f.onlyIds === null ? null : filter.onlyIds); rebuildStyle(); },
  setPinned(ids) { pinned.clear(); (ids || []).forEach(i => pinned.add(i)); rebuildStyle(); },
  select(id, fly) { select(id, fly !== false); },
  loadCustom(url) {
    fetch(url, { cache: 'no-store' }).then(r => r.json()).then(o => {
      custom = { name: o.name, t0: o.t0, dt: o.dt, period: o.period, p: Float64Array.from(o.p), n: Math.floor(o.p.length / 3) };
      buildCustom(); flyToCustom();
    }).catch(e => { try { bridge.onError('custom: ' + e); } catch (x) {} });
  },
  clearCustom() { custom = null; clearCustomGraphics(); customMarker.visible = false; clabel.style.display = 'none'; },
  focusCustom() { flyToCustom(); },
  clearSelection() { selectedId = -1; rebuildStyle(); clearSelectionGraphics(); label.style.display = 'none'; },
  setObserver(lat, lon, r) { setObserver(lat, lon, r); },
  focusObserver() {
    if (!obsLatLon) return;
    const v = new THREE.Vector3(...toVec(obsLatLon[1], obsLatLon[0], 1)).applyAxisAngle(new THREE.Vector3(0, 0, 1), earth.rotation.z);
    startFlight(v.multiplyScalar(2.6));
  },
  // offset in minutes from now; speed multiplier (1 = real time)
  setTime(offsetMin, spd) {
    timeOffsetMin = offsetMin; speed = spd;
    simMs = Date.now() + offsetMin * 60000;
    catchUp = true;
    if (selectedId >= 0) selOrbitAt = -1e15;   // rebuild orbit/track on next frame
  },
  setPaused(p) { paused = !!p; },
  setBorders(on) { borderLines.visible = !!on; },
  setRings(on) { geoBelt.visible = !!on; meoRing.visible = !!on; },
  resetView() { startFlight(new THREE.Vector3(3.2, -2.2, 1.4)); },
  zoomTo(dist) { startFlight(camera.position.clone().normalize().multiplyScalar(dist)); },
};

let frames = 0;
const _frame = frame;
_frameRef = frame;
console.log('globe boot: webgl2=' + renderer.capabilities.isWebGL2 + ' size=' + window.innerWidth + 'x' + window.innerHeight + ' dpr=' + window.devicePixelRatio);
window.addEventListener('error', e => console.log('globe error: ' + e.message));
_frame();
setTimeout(() => console.log('globe status: sats=' + sats.length + ' canvas=' + canvas.width + 'x' + canvas.height), 15000);
try { bridge.onBoot(); } catch (e) {}
