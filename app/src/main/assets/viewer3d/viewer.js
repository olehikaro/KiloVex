import * as THREE from './vendor/three.module.min.js';
import { GLTFLoader } from './vendor/GLTFLoader.js';
import { OrbitControls } from './vendor/OrbitControls.js';

const GROUP_IDS = [
  'none',        // 0
  'chest',       // 1
  'front_delts', // 2
  'side_delts',  // 3
  'rear_delts',  // 4
  'biceps',      // 5
  'triceps',     // 6
  'forearms',    // 7
  'abs',         // 8
  'traps',       // 9
  'lats',        // 10
  'mid_back',    // 11
  'lower_back',  // 12
  'glutes',      // 13
  'quads',       // 14
  'hamstrings',  // 15
  'calves',      // 16
  'adductors',   // 17
  'neck',        // 18
];
const GROUP_TO_INDEX = Object.fromEntries(GROUP_IDS.map((g, i) => [g, i]));

let muscleDb = { groups: GROUP_IDS, parts: {} };
let bodyMesh = null;
let shaderMat = null;
let pendingHeatmap = null;
let pendingSelection = null;
let pendingIsolate = null;
let pendingScope = null;
let selectedGroupIdx = -1;
let selectedPairId = -1;
let selectScope = 0; // 0 = exact paired L+R muscle, 1 = whole group L+R
let isolateActive = false;

const targetPos = new THREE.Vector3(0.0, 0.85, 0.0);
let camGoal = null;

// Opaque WebGL2 renderer (zero Android WebView hardware-layer bugs)
const renderer = new THREE.WebGLRenderer({
  antialias: true,
  alpha: false,
  powerPreference: 'high-performance',
});
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2.0));
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.setClearColor(0x06090f, 1);
document.body.appendChild(renderer.domElement);

const scene = new THREE.Scene();
(function addStudioBackdrop() {
  const c = document.createElement('canvas');
  c.width = 512;
  c.height = 1024;
  const ctx = c.getContext('2d');
  const g = ctx.createRadialGradient(256, 420, 20, 256, 420, 480);
  g.addColorStop(0.0, '#161E30');
  g.addColorStop(0.45, '#0A0E17');
  g.addColorStop(1.0, '#05070B');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, 512, 1024);
  const bgTex = new THREE.CanvasTexture(c);
  bgTex.colorSpace = THREE.SRGBColorSpace;
  scene.background = bgTex;
})();

const camera = new THREE.PerspectiveCamera(36, window.innerWidth / window.innerHeight, 0.1, 30);
camera.position.set(0.28, 0.98, 3.38);

const controls = new OrbitControls(camera, renderer.domElement);
controls.enabled = false;
controls.enableRotate = false;
controls.enablePan = false;
controls.enableZoom = false;
controls.enableDamping = true;
controls.dampingFactor = 0.075;
controls.target.copy(targetPos);
controls.update();

// Subtle studio podium ring under feet
(function createFloorRing() {
  const c = document.createElement('canvas');
  c.width = 512;
  c.height = 512;
  const ctx = c.getContext('2d');
  const g = ctx.createRadialGradient(256, 256, 16, 256, 256, 248);
  g.addColorStop(0.0, 'rgba(0, 200, 255, 0.14)');
  g.addColorStop(0.35, 'rgba(255, 59, 92, 0.06)');
  g.addColorStop(1.0, 'rgba(0, 0, 0, 0.0)');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, 512, 512);
  ctx.strokeStyle = 'rgba(130, 175, 255, 0.16)';
  ctx.lineWidth = 2.0;
  ctx.beginPath();
  ctx.arc(256, 256, 148, 0, Math.PI * 2);
  ctx.stroke();

  const tex = new THREE.CanvasTexture(c);
  tex.colorSpace = THREE.SRGBColorSpace;
  const disc = new THREE.Mesh(
    new THREE.PlaneGeometry(1.50, 1.50),
    new THREE.MeshBasicMaterial({ map: tex, transparent: true, depthWrite: false })
  );
  disc.rotation.x = -Math.PI / 2;
  disc.position.y = 0.002;
  scene.add(disc);
})();

function buildPartLookupTexture(partsMap) {
  const data = new Uint8Array(256 * 4);
  for (const [k, info] of Object.entries(partsMap)) {
    const id = parseInt(k, 10);
    if (id >= 0 && id < 256) {
      data[id * 4] = info.groupIndex || 0;
      data[id * 4 + 1] = info.pairId || 0;
      data[id * 4 + 2] = info.side === 'R' ? 255 : 0;
      data[id * 4 + 3] = 255;
    }
  }
  const tex = new THREE.DataTexture(data, 256, 1, THREE.RGBAFormat);
  tex.magFilter = THREE.NearestFilter;
  tex.minFilter = THREE.NearestFilter;
  tex.generateMipmaps = false;
  tex.needsUpdate = true;
  return tex;
}

const VERT_SHADER = /* glsl */ `
attribute float aPartId;
attribute vec3 aFiber;
attribute float aTendon;

varying vec3 vWorldPos;
varying vec3 vWorldNormal;
varying vec3 vWorldFiber;
varying float vPartId;
varying float vTendon;

void main() {
  vec4 wp = modelMatrix * vec4(position, 1.0);
  vWorldPos = wp.xyz;
  vWorldNormal = normalize(mat3(modelMatrix) * normal);
  vWorldFiber = normalize(mat3(modelMatrix) * (length(aFiber) > 0.01 ? aFiber : vec3(0.0, 1.0, 0.0)));
  vPartId = aPartId;
  vTendon = aTendon;
  gl_Position = projectionMatrix * viewMatrix * wp;
}
`;

// Silky Zero-Moiré Kajiya-Kay Anisotropic Fiber Shader (GLSL ES 1.00 / WebGL2)
const FRAG_SHADER = /* glsl */ `
#ifdef GL_OES_standard_derivatives
#extension GL_OES_standard_derivatives : enable
#endif
precision highp float;

uniform sampler2D uPartLut;
uniform float uGroupIntensity[19];
uniform float uSelectedGroupIdx;
uniform float uSelectedPairId;
uniform float uSelectScope;
uniform float uIsolate;
uniform float uTime;

varying vec3 vWorldPos;
varying vec3 vWorldNormal;
varying vec3 vWorldFiber;
varying float vPartId;
varying float vTendon;

float getGroupIntensity(int gIdx) {
  float v = 0.0;
  for (int i = 0; i < 19; i++) {
    if (i == gIdx) v = uGroupIntensity[i];
  }
  return v;
}

vec3 acesTone(vec3 x) {
  const float a = 2.51, b = 0.03, c = 2.43, d = 0.59, e = 0.14;
  return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

void main() {
  vec3 N = normalize(vWorldNormal);
  vec3 V = normalize(cameraPosition - vWorldPos);
  if (!gl_FrontFacing) N = -N;

  float pid = floor(vPartId + 0.5);
  float lutU = (clamp(pid, 0.0, 255.0) + 0.5) / 256.0;
  vec4 lut = texture2D(uPartLut, vec2(lutU, 0.5));
  int groupIdx = int(floor(lut.r * 255.0 + 0.5));
  int pairId = int(floor(lut.g * 255.0 + 0.5));

  bool isMannequin = (pid < 0.5);
  bool inMidBackZone = !isMannequin && ((pid >= 50.5 && pid <= 52.5) || (pid >= 26.5 && pid <= 28.5));
  bool inLowerBackZone = (vWorldPos.y >= 0.94 && vWorldPos.y <= 1.155 && vWorldPos.z < -0.035 && abs(vWorldPos.x) <= 0.092 && groupIdx != 13);
  float midBackHeat = getGroupIntensity(11);
  float lowerBackHeat = getGroupIntensity(12);
  bool selMidBack = abs(uSelectedGroupIdx - 11.0) < 0.5;
  bool selLowerBack = abs(uSelectedGroupIdx - 12.0) < 0.5;
  if (inLowerBackZone && (lowerBackHeat > 0.01 || selLowerBack)) {
    isMannequin = false;
  }
  float intensity = isMannequin ? 0.0 : getGroupIntensity(groupIdx);
  if (inMidBackZone) intensity = max(intensity, midBackHeat);
  if (inLowerBackZone) intensity = max(intensity, lowerBackHeat);

  // Paired symmetrical selection: BOTH L+R sides light up!
  // Scope 0 = exact individual paired muscle (pairId), Scope 1 = full muscle group (groupIdx).
  bool hasSelection = (uSelectedGroupIdx > 0.5) || (uSelectedPairId > 0.5);
  bool inSelectedGroup = !isMannequin && (uSelectedGroupIdx > 0.5) && (
    (groupIdx == int(floor(uSelectedGroupIdx + 0.5))) ||
    (selMidBack && inMidBackZone) ||
    (selLowerBack && inLowerBackZone)
  );
  bool isExactPair = !isMannequin && (uSelectedPairId > 0.5) && (pairId == int(floor(uSelectedPairId + 0.5)));
  bool isSelected = (uSelectScope > 0.5) ? inSelectedGroup : (isExactPair || (uSelectedPairId < 0.5 && inSelectedGroup));
  bool isSiblingHint = !isSelected && inSelectedGroup && (uSelectScope < 0.5) && (uIsolate < 0.5);

  // Real tangent fiber direction projected onto surface
  vec3 Fproj = vWorldFiber - N * dot(vWorldFiber, N);
  vec3 F = length(Fproj) > 0.02 ? normalize(Fproj) : vec3(0.0, 1.0, 0.0);

  // Tendon mask (smoothly blends muscle -> cool silver fascia)
  float tendonMask = smoothstep(0.22, 0.85, vTendon);
  float muscleMask = isMannequin ? 0.0 : (1.0 - tendonMask);

  // Subtle world-stable micro-fiber grain with smooth screen-space damping (ZERO moiré/zebra rings!)
  vec3 stableRef = abs(F.y) < 0.86 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
  vec3 fiberPerp = normalize(cross(F, stableRef));
  float fCoord = dot(vWorldPos, fiberPerp) * 180.0;
  float fiberWave = 0.5 + 0.5 * sin(fCoord);
  #ifdef GL_OES_standard_derivatives
    float aa = 1.0 - smoothstep(0.25, 1.35, fwidth(fCoord));
  #else
    float aa = 0.4;
  #endif
  float microGrain = mix(1.0, mix(0.90, 1.10, fiberWave), aa * muscleMask);

  // Non-scary sculpted AAA palette (traps, delts & resting muscles ALWAYS clearly visible!)
  vec3 colMannequin = vec3(0.068, 0.082, 0.115);   // satin obsidian carbon head/hands/feet
  vec3 colIdle      = vec3(0.215, 0.255, 0.340);   // sculpted athletic slate-steel (visible traps & delts!)
  vec3 colTendon    = vec3(0.355, 0.400, 0.485);   // clean silver-titanium fascia
  vec3 colLow       = vec3(0.840, 0.560, 0.100);   // burnished amber-gold
  vec3 colMed       = vec3(0.920, 0.340, 0.070);   // rich ember orange
  vec3 colHigh      = vec3(0.950, 0.120, 0.280);   // electric crimson
  vec3 colCyan      = vec3(0.000, 0.820, 1.000);   // crisp turquoise-cyan selection

  vec3 baseColor = colIdle;
  float emissiveBoost = 0.0;

  if (isMannequin) {
    baseColor = colMannequin;
  } else {
    vec3 heatColor = colIdle;
    if (intensity >= 2.5) {
      heatColor = colHigh;
      emissiveBoost = 0.22;
    } else if (intensity >= 1.5) {
      heatColor = colMed;
      emissiveBoost = 0.16;
    } else if (intensity >= 0.5) {
      heatColor = colLow;
      emissiveBoost = 0.10;
    }

    vec3 muscleCol = heatColor * microGrain;
    baseColor = mix(muscleCol, colTendon, tendonMask);

    if (isSelected) {
      float pulse = 0.90 + 0.10 * sin(uTime * 3.0);
      vec3 selMuscle = colCyan * mix(0.82, 1.18, microGrain * 0.5 + 0.25);
      baseColor = mix(selMuscle, vec3(0.70, 0.94, 1.0), tendonMask * 0.45);
      emissiveBoost = 0.38 * pulse;
    } else if (isSiblingHint) {
      baseColor = mix(baseColor, colCyan, 0.18);
      emissiveBoost = max(emissiveBoost, 0.06);
    } else if (hasSelection && uIsolate > 0.5) {
      // Calm smoked slate-obsidian fade (zero muddy brown!)
      baseColor = mix(baseColor, vec3(0.095, 0.115, 0.165), 0.80);
      emissiveBoost *= 0.04;
    }
  }

  // 3-point studio lighting + Kajiya-Kay anisotropic fiber sheen
  vec3 Lkey  = normalize(vec3(0.55, 0.78, 0.88));
  vec3 LrimL = normalize(vec3(-0.85, 0.48, -0.35));
  vec3 LrimR = normalize(vec3(0.72, 0.30, -0.82));

  float diffKey  = max(dot(N, Lkey), 0.0);
  float diffRimL = max(dot(N, LrimL), 0.0);
  float diffRimR = max(dot(N, LrimR), 0.0);
  float hemi     = 0.5 + 0.5 * N.y;

  // Anisotropic silky sheen perpendicular to real _FIBER orientation
  vec3 Hkey = normalize(Lkey + V);
  float TdotH = dot(F, Hkey);
  float sinTH = sqrt(max(0.0, 1.0 - TdotH * TdotH));
  float anisoSpec = pow(sinTH, 22.0) * max(dot(N, Lkey), 0.0);
  float isoSpec = pow(max(dot(N, Hkey), 0.0), mix(34.0, 68.0, tendonMask));

  float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);

  vec3 lit = baseColor * (0.24 + 0.24 * hemi);
  lit += baseColor * diffKey * vec3(1.04, 1.01, 0.98) * 1.08;
  lit += baseColor * diffRimL * vec3(0.45, 0.78, 1.05) * 0.52;
  lit += baseColor * diffRimR * vec3(0.72, 0.68, 0.88) * 0.34;

  // Blend anisotropic fiber sheen (muscle bellies) + crisp specular (tendons)
  float specMul = isMannequin ? 0.16 : ((hasSelection && uIsolate > 0.5 && !isSelected) ? 0.08 : 0.28);
  lit += mix(vec3(0.96, 0.98, 1.0) * isoSpec, (baseColor * 0.55 + vec3(0.50)) * anisoSpec, muscleMask * 0.72) * specMul;

  vec3 rimColor = isSelected ? colCyan : (intensity >= 2.5 ? colHigh : vec3(0.32, 0.58, 0.90));
  float rimPower = isSelected ? 0.78 : ((hasSelection && uIsolate > 0.5 && !isMannequin) ? 0.16 : 0.32);
  lit += rimColor * fresnel * rimPower;

  lit += baseColor * emissiveBoost;

  gl_FragColor = vec4(acesTone(lit), 1.0);
}
`;

function setCameraPreset(preset, instant = false) {
  let theta = 0.16;
  let phi = 1.43;
  let radius = 3.38;
  let tx = 0.0;
  let ty = 0.85;
  let tz = 0.0;

  if (preset === 'back') {
    theta = Math.PI - 0.14;
    phi = 1.42;
  } else if (preset === 'front') {
    theta = 0.14;
    phi = 1.43;
  } else if (preset === 'reset') {
    theta = 0.16;
    phi = 1.43;
    radius = 3.38;
    clearSelectionInternal(true);
  }

  if (instant) {
    controls.target.set(tx, ty, tz);
    const sph = new THREE.Spherical(radius, phi, theta);
    camera.position.setFromSpherical(sph).add(controls.target);
    controls.update();
    camGoal = null;
  } else {
    camGoal = { theta, phi, radius, targetX: tx, targetY: ty, targetZ: tz };
  }
}

function focusHeight(worldY) {
  const curSph = new THREE.Spherical().setFromVector3(camera.position.clone().sub(controls.target));
  camGoal = {
    theta: curSph.theta,
    phi: curSph.phi,
    radius: Math.max(1.9, Math.min(curSph.radius, 2.75)),
    targetX: 0.0,
    targetY: Math.max(0.35, Math.min(worldY, 1.42)),
    targetZ: 0.0,
  };
}

// Raycast tap detection (strictly separated from orbit drag)
const raycaster = new THREE.Raycaster();
const ndc = new THREE.Vector2();
let downInfo = null;
let lastTapTime = 0;

renderer.domElement.addEventListener('pointerdown', (e) => {
  camGoal = null;
  downInfo = { x: e.clientX, y: e.clientY, t: performance.now(), id: e.pointerId };
});

renderer.domElement.addEventListener('pointerup', (e) => {
  if (!downInfo || downInfo.id !== e.pointerId) return;
  const dist = Math.hypot(e.clientX - downInfo.x, e.clientY - downInfo.y);
  const dt = performance.now() - downInfo.t;
  downInfo = null;

  if (dist > 14 || dt > 400 || !bodyMesh) return;

  const rect = renderer.domElement.getBoundingClientRect();
  ndc.x = ((e.clientX - rect.left) / rect.width) * 2 - 1;
  ndc.y = -((e.clientY - rect.top) / rect.height) * 2 + 1;
  raycaster.setFromCamera(ndc, camera);

  const hits = raycaster.intersectObject(bodyMesh, false);
  if (!hits.length) {
    clearSelectionInternal(true);
    return;
  }

  const hit = hits[0];
  const partAttr = bodyMesh.geometry.getAttribute('aPartId');
  const face = hit.face;
  if (!partAttr || !face) {
    clearSelectionInternal(true);
    return;
  }

  const pid = Math.round(partAttr.getX(face.a));
  if (pid <= 0) {
    clearSelectionInternal(true);
    return;
  }

  const info = muscleDb.parts[String(pid)];
  if (!info || !info.groupId || info.groupId === 'none') {
    clearSelectionInternal(true);
    return;
  }

  // Paired symmetrical selection: highlight exact L+R muscle pair (pairId) by default
  selectedGroupIdx = info.groupIndex || 0;
  selectedPairId = info.pairId || -1;
  updateSelectionUniforms();

  if (isolateActive) {
    focusHeight(hit.point.y);
  }

  if (window.AndroidBridge && window.AndroidBridge.onMuscleTapped) {
    window.AndroidBridge.onMuscleTapped(pid, info.groupId, info.nameRu, info.funcRu || '');
  }
});

function updateSelectionUniforms() {
  if (!shaderMat) return;
  shaderMat.uniforms.uSelectedGroupIdx.value = selectedGroupIdx;
  shaderMat.uniforms.uSelectedPairId.value = selectedPairId;
  shaderMat.uniforms.uSelectScope.value = selectScope;
  shaderMat.uniforms.uIsolate.value = isolateActive ? 1.0 : 0.0;
}

function clearSelectionInternal(notify) {
  selectedGroupIdx = -1;
  selectedPairId = -1;
  isolateActive = false;
  updateSelectionUniforms();
  if (notify && window.AndroidBridge && window.AndroidBridge.onMuscleCleared) {
    window.AndroidBridge.onMuscleCleared();
  }
}

function applyHeatmap(mapObj) {
  if (!shaderMat) {
    pendingHeatmap = mapObj;
    return;
  }
  const arr = shaderMat.uniforms.uGroupIntensity.value;
  arr.fill(0);
  if (mapObj && typeof mapObj === 'object') {
    for (const [k, v] of Object.entries(mapObj)) {
      const idx = GROUP_TO_INDEX[k];
      if (idx > 0) arr[idx] = Number(v) || 0;
    }
  }
}

let currentGender = new URLSearchParams(window.location.search).get('gender') === 'female' ? 'female' : 'male';
let bodyRoot = null;

async function loadBodyModel(gender) {
  const file = gender === 'female' ? './body_female.glb' : './body.glb';
  const gltf = await new GLTFLoader().loadAsync(file);

  if (bodyRoot) {
    scene.remove(bodyRoot);
    bodyRoot.traverse((obj) => {
      if (obj.isMesh && obj.geometry) obj.geometry.dispose();
    });
    bodyRoot = null;
    bodyMesh = null;
  }

  gltf.scene.traverse((obj) => {
    if (obj.isMesh && !bodyMesh) {
      bodyMesh = obj;
      const g = obj.geometry;
      const partAttr = g.getAttribute('_part_id') || g.getAttribute('_PART_ID');
      const fiberAttr = g.getAttribute('_fiber') || g.getAttribute('_FIBER');
      const tendonAttr = g.getAttribute('_tendon') || g.getAttribute('_TENDON');

      if (partAttr) g.setAttribute('aPartId', partAttr);
      else g.setAttribute('aPartId', new THREE.BufferAttribute(new Float32Array(g.attributes.position.count), 1));

      if (fiberAttr) g.setAttribute('aFiber', fiberAttr);
      else {
        const fallback = new Float32Array(g.attributes.position.count * 3);
        for (let i = 0; i < g.attributes.position.count; i++) fallback[i * 3 + 1] = 1.0;
        g.setAttribute('aFiber', new THREE.BufferAttribute(fallback, 3));
      }

      if (tendonAttr) g.setAttribute('aTendon', tendonAttr);
      else g.setAttribute('aTendon', new THREE.BufferAttribute(new Float32Array(g.attributes.position.count), 1));

      obj.material = shaderMat;
    }
  });

  bodyRoot = gltf.scene;
  scene.add(bodyRoot);
  renderer.render(scene, camera);
}

window.Kilo3D = {
  setHeatmap(mapObj) { applyHeatmap(mapObj); },
  setGender(g) {
    const target = g === 'female' ? 'female' : 'male';
    if (target === currentGender || !shaderMat) return;
    currentGender = target;
    loadBodyModel(target).catch((err) => console.error('Kilo3D gender switch error:', err));
  },
  selectGroup(groupId) {
    if (!shaderMat) { pendingSelection = groupId; return; }
    if (!groupId) { clearSelectionInternal(false); return; }
    selectedGroupIdx = GROUP_TO_INDEX[groupId] ?? -1;
    selectedPairId = -1;
    updateSelectionUniforms();
  },
  clearSelection() { clearSelectionInternal(false); },
  setSelectScope(wholeGroup) {
    selectScope = wholeGroup ? 1 : 0;
    if (!shaderMat) { pendingScope = selectScope; return; }
    updateSelectionUniforms();
  },
  setIsolate(flag) {
    isolateActive = !!flag;
    if (!shaderMat) { pendingIsolate = isolateActive; return; }
    updateSelectionUniforms();
  },
  setView(preset) {
    if (preset === 'flip') {
      const rel = camera.position.clone().sub(controls.target);
      const liveTheta = Math.atan2(rel.x, rel.z);
      const targetPreset = Math.abs(liveTheta) < (Math.PI * 0.5) ? 'back' : 'front';
      setCameraPreset(targetPreset);
    } else {
      setCameraPreset(preset || 'front');
    }
  },
};

async function init() {
  try {
    muscleDb = await fetch('./muscles_ru.json').then((r) => r.json());
    const lutTex = buildPartLookupTexture(muscleDb.parts);

    shaderMat = new THREE.ShaderMaterial({
      vertexShader: VERT_SHADER,
      fragmentShader: FRAG_SHADER,
      side: THREE.DoubleSide,
      extensions: { derivatives: true },
      uniforms: {
        uPartLut: { value: lutTex },
        uGroupIntensity: { value: new Array(19).fill(0) },
        uSelectedGroupIdx: { value: -1 },
        uSelectedPairId: { value: -1 },
        uSelectScope: { value: 0 },
        uIsolate: { value: 0 },
        uTime: { value: 0 },
      },
    });

    await loadBodyModel(currentGender);

    if (pendingHeatmap) { applyHeatmap(pendingHeatmap); pendingHeatmap = null; }
    if (pendingSelection !== null) { window.Kilo3D.selectGroup(pendingSelection); pendingSelection = null; }
    if (pendingScope !== null) { selectScope = pendingScope; updateSelectionUniforms(); pendingScope = null; }
    if (pendingIsolate !== null) { isolateActive = pendingIsolate; updateSelectionUniforms(); pendingIsolate = null; }

    setCameraPreset('front', true);
    renderer.render(scene, camera);

    if (window.AndroidBridge && window.AndroidBridge.onReady) {
      window.AndroidBridge.onReady();
    }
  } catch (err) {
    console.error('Kilo3D init error:', err);
  }
}

window.addEventListener('resize', () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
});

const clock = new THREE.Clock();
function animate() {
  requestAnimationFrame(animate);
  const dt = Math.min(clock.getDelta(), 0.05);
  if (shaderMat) shaderMat.uniforms.uTime.value = clock.elapsedTime;

  if (camGoal) {
    const curSph = new THREE.Spherical().setFromVector3(camera.position.clone().sub(controls.target));
    let dTheta = camGoal.theta - curSph.theta;
    while (dTheta > Math.PI) dTheta -= Math.PI * 2;
    while (dTheta < -Math.PI) dTheta += Math.PI * 2;
    const k = 1 - Math.exp(-8.5 * dt);

    curSph.theta += dTheta * k;
    curSph.phi += (camGoal.phi - curSph.phi) * k;
    curSph.radius += (camGoal.radius - curSph.radius) * k;
    controls.target.x += ((camGoal.targetX ?? 0) - controls.target.x) * k;
    controls.target.y += (camGoal.targetY - controls.target.y) * k;
    controls.target.z += ((camGoal.targetZ ?? 0) - controls.target.z) * k;
    camera.position.setFromSpherical(curSph).add(controls.target);

    if (Math.abs(dTheta) < 0.008 && Math.abs(camGoal.phi - curSph.phi) < 0.008 &&
        Math.abs(camGoal.radius - curSph.radius) < 0.01 &&
        Math.abs((camGoal.targetX ?? 0) - controls.target.x) < 0.01 &&
        Math.abs(camGoal.targetY - controls.target.y) < 0.01 &&
        Math.abs((camGoal.targetZ ?? 0) - controls.target.z) < 0.01) {
      camGoal = null;
    }
  }

  controls.update();
  renderer.render(scene, camera);
}

init();
animate();
