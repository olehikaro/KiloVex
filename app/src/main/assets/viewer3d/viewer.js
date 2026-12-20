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
];
const GROUP_TO_INDEX = Object.fromEntries(GROUP_IDS.map((g, i) => [g, i]));

// State
let muscleDb = { groups: GROUP_IDS, parts: {} };
let bodyMesh = null;
let shaderMat = null;
let pendingHeatmap = null;
let pendingSelection = null;
let pendingIsolate = null;
let currentView = 'front';
let selectedPartId = -1;
let selectedGroupIdx = -1;
let isolateActive = false;

// Smooth camera animation target
const targetPos = new THREE.Vector3(0.0, 0.90, 0.0);
let camGoal = null; // { theta, phi, radius, targetY }

// Renderer (opaque WebGL2 buffer avoids Android WebView hardware-layer transparency bugs)
const renderer = new THREE.WebGLRenderer({
  antialias: true,
  alpha: false,
  powerPreference: 'high-performance',
});
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2.0));
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.setClearColor(0x070a11, 1);
document.body.appendChild(renderer.domElement);

// Crisp obsidian-radial backdrop dome so WebGL2 has rich studio depth without alpha compositing
const scene = new THREE.Scene();
scene.background = new THREE.Color(0x070a11);
(function addStudioBackdrop() {
  const c = document.createElement('canvas');
  c.width = 512;
  c.height = 1024;
  const ctx = c.getContext('2d');
  const g = ctx.createRadialGradient(256, 440, 20, 256, 440, 480);
  g.addColorStop(0.0, '#182236');
  g.addColorStop(0.42, '#0B101B');
  g.addColorStop(1.0, '#05070B');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, 512, 1024);
  const bgTex = new THREE.CanvasTexture(c);
  bgTex.colorSpace = THREE.SRGBColorSpace;
  scene.background = bgTex;
})();

const camera = new THREE.PerspectiveCamera(36, window.innerWidth / window.innerHeight, 0.1, 30);
camera.position.set(0.30, 1.02, 3.40);

const controls = new OrbitControls(camera, renderer.domElement);
controls.enableDamping = true;
controls.dampingFactor = 0.075;
controls.enablePan = false;
controls.rotateSpeed = 0.72;
controls.zoomSpeed = 0.85;
controls.minDistance = 1.15;
controls.maxDistance = 4.2;
controls.minPolarAngle = 0.25;
controls.maxPolarAngle = Math.PI - 0.35;
controls.target.copy(targetPos);
controls.update();

// Subtle glowing studio podium ring under feet (grounds the 3D body in space)
function createFloorRing() {
  const c = document.createElement('canvas');
  c.width = 512;
  c.height = 512;
  const ctx = c.getContext('2d');
  const g = ctx.createRadialGradient(256, 256, 16, 256, 256, 248);
  g.addColorStop(0.0, 'rgba(0, 200, 255, 0.16)');
  g.addColorStop(0.32, 'rgba(255, 59, 92, 0.08)');
  g.addColorStop(0.58, 'rgba(18, 26, 44, 0.05)');
  g.addColorStop(1.0, 'rgba(0, 0, 0, 0.0)');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, 512, 512);

  // Thin crisp ring
  ctx.strokeStyle = 'rgba(120, 175, 255, 0.18)';
  ctx.lineWidth = 2.0;
  ctx.beginPath();
  ctx.arc(256, 256, 150, 0, Math.PI * 2);
  ctx.stroke();

  const tex = new THREE.CanvasTexture(c);
  const disc = new THREE.Mesh(
    new THREE.PlaneGeometry(1.55, 1.55),
    new THREE.MeshBasicMaterial({ map: tex, transparent: true, depthWrite: false })
  );
  disc.rotation.x = -Math.PI / 2;
  disc.position.y = 0.002;
  scene.add(disc);
}
createFloorRing();

// 256x1 DataTexture mapping _PART_ID -> KiloVex groupIndex (0..16)
function buildPartLookupTexture(partsMap) {
  const data = new Uint8Array(256 * 4);
  for (const [k, info] of Object.entries(partsMap)) {
    const id = parseInt(k, 10);
    if (id >= 0 && id < 256) {
      data[id * 4] = info.groupIndex || 0;
      data[id * 4 + 1] = info.side === 'R' ? 255 : 0;
      data[id * 4 + 2] = 255;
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

const FRAG_SHADER = /* glsl */ `
precision highp float;

uniform sampler2D uPartLut;
uniform float uGroupIntensity[17];
uniform float uSelectedPartId;
uniform float uSelectedGroupIdx;
uniform float uIsolate;
uniform float uTime;

varying vec3 vWorldPos;
varying vec3 vWorldNormal;
varying vec3 vWorldFiber;
varying float vPartId;
varying float vTendon;

float getGroupIntensity(int gIdx) {
  float v = 0.0;
  for (int i = 0; i < 17; i++) {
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
  float pid = floor(vPartId + 0.5);
  float lutU = (clamp(pid, 0.0, 255.0) + 0.5) / 256.0;
  int groupIdx = int(floor(texture2D(uPartLut, vec2(lutU, 0.5)).r * 255.0 + 0.5));

  bool isMannequin = (pid < 0.5);
  float intensity = isMannequin ? 0.0 : getGroupIntensity(groupIdx);

  // Selected exact muscle head OR whole group (when selected from Atlas/code)
  bool isExactHead = (uSelectedPartId > 0.5) && (abs(pid - uSelectedPartId) < 0.5);
  bool isSameGroup = (uSelectedGroupIdx > 0.5) && (groupIdx == int(floor(uSelectedGroupIdx + 0.5)));
  bool isSelected = isExactHead || (uSelectedPartId < 0.5 && isSameGroup);
  bool hasSelection = (uSelectedPartId > 0.5 || uSelectedGroupIdx > 0.5);

  // Clean, sculpted parallel anatomical muscle fibers (no moire whorls)
  vec3 Fproj = vWorldFiber - N * dot(vWorldFiber, N);
  vec3 F = length(Fproj) > 0.02 ? normalize(Fproj) : vec3(0.0, 1.0, 0.0);
  vec3 across = normalize(cross(N, F) + vec3(0.0001));

  // Project onto local tangent plane perpendicular to fiber direction
  float coordAcross = dot(vWorldPos, across);
  float coordAlong  = dot(vWorldPos, F);
  float gentleCurve = sin(coordAlong * 18.0) * 0.18;
  float fiberMajor  = 0.5 + 0.5 * sin(coordAcross * 255.0 + gentleCurve);
  float fiberSubtle = 0.5 + 0.5 * sin(coordAcross * 510.0 + gentleCurve);
  float striation   = mix(fiberMajor, fiberSubtle, 0.22);
  striation = smoothstep(0.08, 0.92, striation);

  // Tendon mask (smooth pearlescent fascia transition)
  float tendonMask = smoothstep(0.20, 0.85, vTendon);
  float muscleMask = isMannequin ? 0.0 : (1.0 - tendonMask);

  // Crisp subtle normal perturbation along fiber bundle direction
  vec3 Np = normalize(N + across * ((striation - 0.5) * 0.22 * muscleMask));

  // Rich, deep non-scary AAA color palette (tuned for OLED black)
  vec3 colMannequin = vec3(0.058, 0.072, 0.105);   // satin obsidian carbon head/hands/feet
  vec3 colIdle      = vec3(0.115, 0.140, 0.195);   // deep athletic graphite
  vec3 colTendon    = vec3(0.240, 0.275, 0.345);   // cool titanium fascia
  vec3 colLow       = vec3(0.880, 0.520, 0.050);   // warm amber-gold (not washed yellow)
  vec3 colMed       = vec3(0.950, 0.300, 0.030);   // deep ember orange
  vec3 colHigh      = vec3(0.960, 0.100, 0.260);   // electric crimson
  vec3 colCyan      = vec3(0.000, 0.820, 1.000);   // crisp anatomy cyan

  vec3 baseColor = colIdle;
  float emissiveBoost = 0.0;

  if (isMannequin) {
    baseColor = colMannequin;
  } else {
    vec3 heatColor = colIdle;
    if (intensity >= 2.5) {
      heatColor = colHigh;
      emissiveBoost = 0.30;
    } else if (intensity >= 1.5) {
      heatColor = colMed;
      emissiveBoost = 0.22;
    } else if (intensity >= 0.5) {
      heatColor = colLow;
      emissiveBoost = 0.14;
    }

    // Deep sculptural grooves & crisp lit muscle bundle crests
    float groove = mix(0.42, 1.22, striation);
    vec3 muscleCol = heatColor * mix(1.0, groove, intensity > 0.5 ? 0.85 : 0.55);
    if (intensity > 0.5) {
      muscleCol += heatColor * pow(striation, 2.8) * 0.18;
    }

    baseColor = mix(muscleCol, colTendon, tendonMask);

    // Subtle sibling highlight (other heads of same muscle group)
    if (isSameGroup && !isSelected) {
      baseColor = mix(baseColor, colCyan * mix(0.38, 0.78, striation), 0.22);
      emissiveBoost = max(emissiveBoost, 0.08);
    }

    // Selected muscle: electric cyan illuminated parallel fibers + subtle pulse
    if (isSelected) {
      float pulse = 0.88 + 0.12 * sin(uTime * 3.2);
      vec3 cyanFibers = colCyan * mix(0.40, 1.28, striation) + vec3(0.45, 0.94, 1.0) * pow(striation, 3.2) * 0.35;
      baseColor = mix(cyanFibers, vec3(0.68, 0.92, 1.0), tendonMask * 0.50);
      emissiveBoost = 0.44 * pulse;
    } else if (hasSelection && uIsolate > 0.5) {
      baseColor = mix(baseColor, vec3(0.042, 0.054, 0.082), 0.86);
      emissiveBoost *= 0.05;
    }
  }

  // 3-point studio lighting + Fresnel rim
  vec3 Lkey  = normalize(vec3(0.55, 0.78, 0.88));
  vec3 LrimL = normalize(vec3(-0.85, 0.45, -0.35));
  vec3 LrimR = normalize(vec3(0.70, 0.30, -0.80));

  float diffKey  = max(dot(Np, Lkey), 0.0);
  float diffRimL = max(dot(Np, LrimL), 0.0);
  float diffRimR = max(dot(Np, LrimR), 0.0);
  float hemi     = 0.5 + 0.5 * Np.y;

  // Blinn-Phong studio specular (tighter sheen on tendons & loaded muscle bellies)
  float shininess = isMannequin ? 28.0 : mix(42.0, 76.0, tendonMask);
  float specKey  = pow(max(dot(Np, normalize(Lkey + V)), 0.0), shininess);
  float specRimL = pow(max(dot(Np, normalize(LrimL + V)), 0.0), shininess * 0.8);

  float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);

  vec3 lit = baseColor * (0.18 + 0.22 * hemi);
  lit += baseColor * diffKey * vec3(1.05, 1.02, 0.98) * 1.15;
  lit += baseColor * diffRimL * vec3(0.45, 0.78, 1.05) * 0.55;
  lit += baseColor * diffRimR * vec3(0.75, 0.65, 0.85) * 0.38;

  // Specular highlights
  float specStrength = isMannequin ? 0.22 : mix(0.26, 0.52, tendonMask);
  lit += vec3(0.96, 0.97, 1.0) * specKey * specStrength;
  lit += vec3(0.38, 0.82, 1.0) * specRimL * (specStrength * 0.7);

  // Subtle rim halo for AAA depth
  vec3 rimColor = isSelected ? colCyan : (intensity >= 2.5 ? colHigh : vec3(0.28, 0.56, 0.88));
  float rimPower = isSelected ? 0.85 : ((hasSelection && uIsolate > 0.5 && !isMannequin) ? 0.14 : 0.34);
  lit += rimColor * fresnel * rimPower;

  // Emissive glow for active/selected fibers
  lit += baseColor * emissiveBoost;

  // Slight fade transparency feel via dark luminance when isolated
  gl_FragColor = vec4(acesTone(lit), 1.0);
}
`;

// Camera framing presets
function setCameraPreset(preset, instant = false) {
  currentView = preset;
  let theta = 0.16; // heroic subtle 3/4 turn
  let phi = 1.43;
  let radius = 3.45; // full head-to-toe framing inside the Home hero stage
  let ty = 0.84;

  if (preset === 'back') {
    theta = Math.PI - 0.16;
    phi = 1.42;
  } else if (preset === 'reset') {
    theta = 0.16;
    phi = 1.43;
    radius = 3.45;
  } else if (preset === 'front') {
    theta = 0.16;
    phi = 1.43;
  }

  if (instant) {
    controls.target.set(0, ty, 0);
    const sph = new THREE.Spherical(radius, phi, theta);
    camera.position.setFromSpherical(sph).add(controls.target);
    controls.update();
    camGoal = null;
  } else {
    camGoal = { theta, phi, radius, targetY: ty };
  }
}

function focusHeight(worldY) {
  const curSph = new THREE.Spherical().setFromVector3(camera.position.clone().sub(controls.target));
  camGoal = {
    theta: curSph.theta,
    phi: curSph.phi,
    radius: Math.max(1.85, Math.min(curSph.radius, 2.55)),
    targetY: Math.max(0.35, Math.min(worldY, 1.42)),
  };
}

// Raycast tap detection (strictly separated from orbit drag!)
const raycaster = new THREE.Raycaster();
const ndc = new THREE.Vector2();
let downInfo = null;
let lastTapTime = 0;

renderer.domElement.addEventListener('pointerdown', (e) => {
  camGoal = null; // user takes over camera immediately
  downInfo = { x: e.clientX, y: e.clientY, t: performance.now(), id: e.pointerId };
});

renderer.domElement.addEventListener('pointerup', (e) => {
  if (!downInfo || downInfo.id !== e.pointerId) return;
  const dist = Math.hypot(e.clientX - downInfo.x, e.clientY - downInfo.y);
  const dt = performance.now() - downInfo.t;
  downInfo = null;

  if (dist > 10 || dt > 350 || !bodyMesh) return;

  // Double-tap resets view
  const now = performance.now();
  if (now - lastTapTime < 260) {
    lastTapTime = 0;
    setCameraPreset('reset');
    return;
  }
  lastTapTime = now;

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
    // Tapped mannequin head/hand/foot -> clear muscle selection
    clearSelectionInternal(true);
    return;
  }

  const info = muscleDb.parts[String(pid)];
  if (!info || !info.groupId || info.groupId === 'none') {
    clearSelectionInternal(true);
    return;
  }

  selectedPartId = pid;
  selectedGroupIdx = info.groupIndex || 0;
  updateSelectionUniforms();

  if (isolateActive) {
    focusHeight(hit.point.y);
  }

  if (window.AndroidBridge && window.AndroidBridge.onMuscleTapped) {
    window.AndroidBridge.onMuscleTapped(pid, info.groupId, info.nameRu, info.latin || '');
  }
});

function updateSelectionUniforms() {
  if (!shaderMat) return;
  shaderMat.uniforms.uSelectedPartId.value = selectedPartId;
  shaderMat.uniforms.uSelectedGroupIdx.value = selectedGroupIdx;
  shaderMat.uniforms.uIsolate.value = isolateActive ? 1.0 : 0.0;
}

function clearSelectionInternal(notify) {
  selectedPartId = -1;
  selectedGroupIdx = -1;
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

// Public bridge for Kotlin
window.Kilo3D = {
  setHeatmap(mapObj) {
    applyHeatmap(mapObj);
  },
  selectGroup(groupId) {
    if (!shaderMat) {
      pendingSelection = groupId;
      return;
    }
    if (!groupId) {
      clearSelectionInternal(false);
      return;
    }
    selectedPartId = -1;
    selectedGroupIdx = GROUP_TO_INDEX[groupId] ?? -1;
    updateSelectionUniforms();
  },
  clearSelection() {
    clearSelectionInternal(false);
  },
  setIsolate(flag) {
    isolateActive = !!flag;
    if (!shaderMat) {
      pendingIsolate = isolateActive;
      return;
    }
    updateSelectionUniforms();
  },
  setView(preset) {
    if (preset === 'flip') {
      setCameraPreset(currentView === 'front' ? 'back' : 'front');
    } else {
      setCameraPreset(preset || 'front');
    }
  },
};

// Load vocabulary + GLB in parallel
async function init() {
  try {
    const [dbResp, gltf] = await Promise.all([
      fetch('./muscles_ru.json').then((r) => r.json()),
      new GLTFLoader().loadAsync('./body.glb'),
    ]);
    muscleDb = dbResp;
    const lutTex = buildPartLookupTexture(muscleDb.parts);

    const intensityArr = new Array(17).fill(0);
    shaderMat = new THREE.ShaderMaterial({
      vertexShader: VERT_SHADER,
      fragmentShader: FRAG_SHADER,
      side: THREE.DoubleSide,
      uniforms: {
        uPartLut: { value: lutTex },
        uGroupIntensity: { value: intensityArr },
        uSelectedPartId: { value: -1 },
        uSelectedGroupIdx: { value: -1 },
        uIsolate: { value: 0 },
        uTime: { value: 0 },
      },
    });

    gltf.scene.traverse((obj) => {
      if (obj.isMesh && !bodyMesh) {
        bodyMesh = obj;
        const g = obj.geometry;

        // Normalize custom attribute names regardless of GLTFLoader lowercasing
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
        console.log('Kilo3D loaded mesh verts=' + g.attributes.position.count +
          ' hasPart=' + !!partAttr + ' hasFiber=' + !!fiberAttr + ' hasTendon=' + !!tendonAttr);
      }
    });

    scene.add(gltf.scene);

    if (pendingHeatmap) { applyHeatmap(pendingHeatmap); pendingHeatmap = null; }
    if (pendingSelection !== null) { window.Kilo3D.selectGroup(pendingSelection); pendingSelection = null; }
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

  if (shaderMat) {
    shaderMat.uniforms.uTime.value = clock.elapsedTime;
  }

  if (camGoal) {
    const curSph = new THREE.Spherical().setFromVector3(camera.position.clone().sub(controls.target));
    // Shortest angular path around Y axis
    let dTheta = camGoal.theta - curSph.theta;
    while (dTheta > Math.PI) dTheta -= Math.PI * 2;
    while (dTheta < -Math.PI) dTheta += Math.PI * 2;
    const k = 1 - Math.exp(-8.5 * dt);

    curSph.theta += dTheta * k;
    curSph.phi += (camGoal.phi - curSph.phi) * k;
    curSph.radius += (camGoal.radius - curSph.radius) * k;
    controls.target.y += (camGoal.targetY - controls.target.y) * k;

    camera.position.setFromSpherical(curSph).add(controls.target);

    if (Math.abs(dTheta) < 0.008 && Math.abs(camGoal.phi - curSph.phi) < 0.008 &&
        Math.abs(camGoal.radius - curSph.radius) < 0.01 && Math.abs(camGoal.targetY - controls.target.y) < 0.01) {
      camGoal = null;
    }
  }

  controls.update();
  renderer.render(scene, camera);
}

init();
animate();
