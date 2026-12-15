// 3D plan coins for the Recall paywall. Adapted from the "coin plan picker" component
// (three.js: lathe rim, satin face, extruded emblem, procedural studio lighting).
// Only the coins live here; plan names, prices and buttons are native Compose.
//
// Bridge:
//   Kotlin -> page : window.coins.setActive(index), window.coins.celebrate(), window.coins.pause(bool)
//   page -> Kotlin : Android.onPick(index), Android.onStep(dir), Android.onReady(), Android.onFail(reason)
import * as THREE from "three";
import { SVGLoader } from "three/examples/jsm/loaders/SVGLoader.js";

interface CoinMetal { rim: string; face: string; emblem: string; glow: string }

const METALS: CoinMetal[] = [
  { rim: "#d9946c", face: "#70402b", emblem: "#f8d9c5", glow: "#ff8a4c" }, // bronze: Free
  { rim: "#f0f3f7", face: "#868d98", emblem: "#ffffff", glow: "#9dbdff" }, // silver: Pro
  { rim: "#f4d27a", face: "#8f6a1e", emblem: "#fff4cf", glow: "#ffc940" }, // gold: Ultra
];

const SPARKLE = "M12 1.5c.7 5.8 4.7 9.8 10.5 10.5C16.7 12.7 12.7 16.7 12 22.5 11.3 16.7 7.3 12.7 1.5 12 7.3 11.3 11.3 7.3 12 1.5Z";

type Bridge = { onPick(i: number): void; onStep(d: number): void; onReady(): void; onFail(r: string): void };
type Api = { setActive(i: number): void; celebrate(): void; pause(p: boolean): void };
const w = window as unknown as { Android?: Bridge; coins: Api };
const bridge = {
  pick: (i: number) => w.Android?.onPick(i),
  step: (d: number) => w.Android?.onStep(d),
  ready: () => w.Android?.onReady(),
  fail: (r: string) => w.Android?.onFail(r),
};

function makeEnvironment(renderer: THREE.WebGLRenderer) {
  const pmrem = new THREE.PMREMGenerator(renderer);
  const env = new THREE.Scene();
  env.background = new THREE.Color(0x1b1c20);
  const trash: Array<{ dispose: () => void }> = [];
  const panel = (wd: number, h: number, power: number, pos: [number, number, number], color = 0xffffff) => {
    const geo = new THREE.PlaneGeometry(wd, h);
    const mat = new THREE.MeshBasicMaterial({ color: new THREE.Color(color).multiplyScalar(power), side: THREE.DoubleSide });
    const mesh = new THREE.Mesh(geo, mat);
    mesh.position.set(...pos);
    mesh.lookAt(0, 0, 0);
    env.add(mesh);
    trash.push(geo, mat);
  };
  panel(22, 12, 7, [0, 14, 4]); // overhead softbox
  panel(3, 16, 12, [-14, 2, 8], 0xfff1e2); // warm strip, left
  panel(3, 16, 9, [14, 3, 7], 0xe4eeff); // cool strip, right
  panel(10, 7, 2.2, [-7, 5, 16]); // front fill
  panel(7, 6, 5, [8, 8, 15]); // front key
  panel(1, 12, 9, [1.5, 4, 17]); // thin strip for a crisp streak
  panel(26, 8, 2.6, [0, 6, -15]); // back rim
  panel(40, 40, 0.5, [0, -10, 0]); // floor bounce
  const target = pmrem.fromScene(env, 0.03);
  trash.forEach((t) => t.dispose());
  pmrem.dispose();
  return target;
}

function emblemGeometry(d: string) {
  const data = new SVGLoader().parse(`<svg xmlns="http://www.w3.org/2000/svg"><path d="${d.replace(/"/g, "")}"/></svg>`);
  const shapes = data.paths.flatMap((path) => path.toShapes());
  if (!shapes.length) return null;
  const box = new THREE.Box2();
  shapes.forEach((shape) => shape.getPoints(8).forEach((p) => box.expandByPoint(p)));
  const size = box.getSize(new THREE.Vector2());
  const scale = 1.16 / Math.max(size.x, size.y, 1e-6);
  const geo = new THREE.ExtrudeGeometry(shapes, {
    depth: 0.15 / scale,
    bevelEnabled: true,
    bevelThickness: 0.028 / scale,
    bevelSize: 0.02 / scale,
    bevelOffset: -0.012 / scale,
    bevelSegments: 5,
    curveSegments: 28,
  });
  geo.rotateX(Math.PI); // SVG is y-down
  geo.scale(scale, scale, scale);
  geo.center();
  return geo;
}

function glowTexture() {
  const size = 512;
  const canvas = document.createElement("canvas");
  canvas.width = canvas.height = size;
  const ctx = canvas.getContext("2d")!;
  const c = size / 2;
  const halo = ctx.createRadialGradient(c, c, 0, c, c, c);
  halo.addColorStop(0, "rgba(255,255,255,.95)");
  halo.addColorStop(0.3, "rgba(255,255,255,.5)");
  halo.addColorStop(0.55, "rgba(255,255,255,.14)");
  halo.addColorStop(0.8, "rgba(255,255,255,0)");
  ctx.fillStyle = halo;
  ctx.fillRect(0, 0, size, size);
  ctx.filter = "blur(3px)";
  ctx.strokeStyle = "rgba(255,255,255,.9)";
  ctx.lineWidth = 5;
  ctx.beginPath();
  ctx.arc(c, c, size * 0.3, 0, Math.PI * 2);
  ctx.stroke();
  const texture = new THREE.CanvasTexture(canvas);
  texture.colorSpace = THREE.SRGBColorSpace;
  return texture;
}

// Cross-section of the polished ring (radius, height), spun around the coin's axis.
const RIM_PROFILE: Array<[number, number]> = [
  [0.79, 0.05], [0.8, 0.084], [0.826, 0.108], [0.862, 0.116], [0.94, 0.116], [0.976, 0.105], [0.995, 0.08], [1, 0.044],
  [1, -0.044], [0.995, -0.08], [0.976, -0.105], [0.94, -0.116], [0.862, -0.116], [0.826, -0.108], [0.8, -0.084], [0.79, -0.05],
];

function start(mount: HTMLElement, initial: number, calm: boolean) {
  const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true, powerPreference: "high-performance" });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
  renderer.toneMapping = THREE.NeutralToneMapping;
  renderer.toneMappingExposure = 1.05;
  renderer.setClearColor(0x000000, 0);
  const canvas = renderer.domElement;
  canvas.style.cssText = "display:block;width:100%;height:100%;outline:none;touch-action:pan-y";
  mount.appendChild(canvas);

  const scene = new THREE.Scene();
  scene.environment = makeEnvironment(renderer).texture;
  const camera = new THREE.PerspectiveCamera(26, 1, 0.1, 60);
  camera.position.set(0, 0.15, 9);
  camera.lookAt(0, 0, 0);

  const key = new THREE.DirectionalLight(0xffffff, 1.6);
  key.position.set(-3, 5, 6);
  scene.add(key);
  const neon = new THREE.PointLight(0xffffff, 26, 9, 2);
  neon.position.set(0, 0.1, -1.4);
  scene.add(neon);

  const rimGeo = new THREE.LatheGeometry(RIM_PROFILE.map(([x, y]) => new THREE.Vector2(x, y)), 128);
  const faceGeo = new THREE.CylinderGeometry(0.805, 0.805, 0.1, 96);
  const grooveGeo = new THREE.TorusGeometry(0.69, 0.012, 12, 96);
  const hitGeo = new THREE.CircleGeometry(1.08, 40);
  const hitMat = new THREE.MeshBasicMaterial({ transparent: true, opacity: 0, depthWrite: false });
  let emblemGeo: THREE.BufferGeometry | null = null;
  try { emblemGeo = emblemGeometry(SPARKLE); } catch { emblemGeo = null; }

  const count = METALS.length;
  const stepAngle = (Math.PI * 2) / Math.max(count, 3);
  const SPREAD = 2.95; // how far the side coins sit to the left and right
  const DEPTH = 1.5; // how far back they sit
  // The glow sits well behind the deepest point a coin reaches while turning (about z = -3.7),
  // otherwise a coin passing behind gets cut in half by it. Scaled so it looks the same size.
  const GLOW_Z = -5.5;
  const GLOW = 6.9 * ((9 - GLOW_Z) / (9 + 3.2));

  const coins = METALS.map((metal, index) => {
    const rimMat = new THREE.MeshPhysicalMaterial({ color: metal.rim, metalness: 1, roughness: 0.13, clearcoat: 1, clearcoatRoughness: 0.08, side: THREE.DoubleSide });
    const faceMat = new THREE.MeshPhysicalMaterial({ color: metal.face, metalness: 1, roughness: 0.46 });
    const emblemMat = new THREE.MeshPhysicalMaterial({ color: metal.emblem, metalness: 0.85, roughness: 0.2, clearcoat: 1, clearcoatRoughness: 0.1 });
    const group = new THREE.Group();
    const tilt = new THREE.Group();
    const spin = new THREE.Group();
    group.add(tilt);
    tilt.add(spin);
    const rim = new THREE.Mesh(rimGeo, rimMat);
    rim.rotation.x = Math.PI / 2;
    const face = new THREE.Mesh(faceGeo, faceMat);
    face.rotation.x = Math.PI / 2;
    spin.add(rim, face);
    [1, -1].forEach((side) => {
      const groove = new THREE.Mesh(grooveGeo, rimMat);
      groove.position.z = side * 0.05;
      spin.add(groove);
      if (!emblemGeo) return;
      const emblem = new THREE.Mesh(emblemGeo, emblemMat);
      emblem.position.z = side * 0.1;
      if (side < 0) emblem.rotation.y = Math.PI;
      spin.add(emblem);
    });
    const hit = new THREE.Mesh(hitGeo, hitMat);
    hit.userData.index = index;
    group.add(hit);
    scene.add(group);
    return { group, tilt, spin, mats: [rimMat, faceMat, emblemMat], hit, spinAt: -10, kickAt: -10, hover: 0, glow: new THREE.Color(metal.glow) };
  });

  const glowMat = new THREE.MeshBasicMaterial({ map: glowTexture(), transparent: true, depthWrite: false, toneMapped: false, opacity: 0.9 });
  const glow = new THREE.Mesh(new THREE.PlaneGeometry(1, 1), glowMat);
  glow.position.set(0, 0, GLOW_Z);
  glow.scale.setScalar(GLOW);
  scene.add(glow);

  let active = initial;
  let celebrate = 0;
  let elapsed = 0;

  // touch: tap a side coin to pick it, tap the front coin to spin it, swipe to step
  const raycaster = new THREE.Raycaster();
  const ndc = new THREE.Vector2();
  const pointer = { x: 0, y: 0, inside: false, downX: 0, downY: 0, down: false, pressed: -1 };
  const hits = coins.map((c) => c.hit);
  const locate = (e: PointerEvent) => {
    const rect = canvas.getBoundingClientRect();
    ndc.set(((e.clientX - rect.left) / rect.width) * 2 - 1, -((e.clientY - rect.top) / rect.height) * 2 + 1);
    pointer.x = ndc.x;
    pointer.y = ndc.y;
  };
  const probe = () => {
    raycaster.setFromCamera(ndc, camera);
    const hit = raycaster.intersectObjects(hits, false)[0];
    return hit ? (hit.object.userData.index as number) : -1;
  };
  const release = () => { pointer.down = false; pointer.inside = false; pointer.pressed = -1; };
  canvas.addEventListener("pointerdown", (e) => {
    locate(e);
    pointer.down = true;
    pointer.inside = true;
    pointer.downX = e.clientX;
    pointer.downY = e.clientY;
    pointer.pressed = probe();
    if (pointer.pressed >= 0) coins[pointer.pressed].kickAt = elapsed;
  });
  canvas.addEventListener("pointermove", (e) => { if (pointer.down) locate(e); });
  canvas.addEventListener("pointercancel", release);
  canvas.addEventListener("pointerleave", release);
  canvas.addEventListener("pointerup", (e) => {
    if (!pointer.down) return;
    release();
    const dx = e.clientX - pointer.downX;
    if (Math.abs(dx) > 36 && Math.abs(dx) > Math.abs(e.clientY - pointer.downY)) { bridge.step(dx < 0 ? 1 : -1); return; }
    locate(e);
    const index = probe();
    if (index < 0) return;
    if (index === active) coins[index].spinAt = elapsed;
    else bridge.pick(index);
  });

  let last = performance.now();
  let position = active;
  let lastActive = active;
  let lastCelebrate = celebrate;
  let tiltX = 0;
  let tiltY = 0;
  let raf = 0;
  let running = false;
  let paused = false;
  let visible = !document.hidden;
  const glowColor = coins[active].glow.clone();

  const frame = () => {
    raf = requestAnimationFrame(frame);
    const time = performance.now();
    const dt = Math.min((time - last) / 1000, 0.05);
    last = time;
    elapsed += dt;
    const now = elapsed;
    const ease = (k: number) => 1 - Math.exp(-dt * k);
    if (active !== lastActive) { lastActive = active; coins[lastActive].spinAt = now; }
    if (celebrate !== lastCelebrate) { lastCelebrate = celebrate; coins[lastActive].spinAt = now; }
    let diff = (active - position) % count;
    if (diff > count / 2) diff -= count;
    if (diff < -count / 2) diff += count;
    position += calm ? diff : diff * ease(5.2);
    tiltX += ((pointer.inside ? pointer.y : 0) - tiltX) * ease(6);
    tiltY += ((pointer.inside ? pointer.x : 0) - tiltY) * ease(6);
    coins.forEach((coin, i) => {
      let d = (i - position) % count;
      if (d > count / 2) d -= count;
      if (d < -count / 2) d += count;
      const angle = d * stepAngle;
      const front = Math.max(0, 1 - Math.abs(d));
      coin.hover += ((pointer.pressed === i ? 1 : 0) - coin.hover) * ease(9);
      coin.group.position.set(Math.sin(angle) * SPREAD, Math.sin(now * 1.1 + i * 2.1) * 0.05 * (calm ? 0 : 1), (Math.cos(angle) - 1) * DEPTH);
      coin.group.scale.setScalar(1 + front * 0.2 + coin.hover * 0.06);
      coin.tilt.rotation.set(-0.16 - tiltX * 0.3 * front, -angle * 0.22 - 0.42 * front + tiltY * 0.38 * front, -0.16);
      const spinP = Math.min(1, (now - coin.spinAt) / 1.15);
      const spin = calm ? 0 : (1 - Math.pow(1 - spinP, 3)) * Math.PI * 2;
      const kickP = Math.min(1, (now - coin.kickAt) / 0.7);
      const kick = calm ? 0 : Math.sin(kickP * Math.PI * 2) * (1 - kickP) * 0.42;
      coin.spin.rotation.y = spin + kick + Math.sin(now * 0.8 + i) * 0.14 * front * (calm ? 0 : 1);
      coin.spin.rotation.x = Math.cos(now * 0.65 + i) * 0.05 * front * (calm ? 0 : 1);
      const power = 0.5 + front * 0.62 + coin.hover * 0.18;
      coin.mats.forEach((mat) => (mat.envMapIntensity = power));
    });
    glowColor.lerp(coins[active].glow, ease(4));
    glowMat.color.copy(glowColor);
    glowMat.opacity = 0.78 + Math.sin(now * 1.7) * 0.1 * (calm ? 0 : 1);
    glow.scale.setScalar(GLOW + Math.sin(now * 1.7) * 0.2 * (calm ? 0 : 1));
    neon.color.copy(glowColor);
    renderer.render(scene, camera);
  };

  const run = () => {
    const should = visible && !paused;
    if (should && !running) { running = true; last = performance.now(); raf = requestAnimationFrame(frame); }
    if (!should && running) { running = false; cancelAnimationFrame(raf); }
  };

  // Size from the stage element: the page sizes it by width, because the WebView viewport height can read as 0.
  const resize = () => {
    const wd = mount.clientWidth || 1;
    const h = mount.clientHeight || 1;
    renderer.setSize(wd, h, false);
    camera.aspect = wd / h;
    camera.updateProjectionMatrix();
  };
  new ResizeObserver(resize).observe(mount);
  resize();
  document.addEventListener("visibilitychange", () => { visible = !document.hidden; run(); });
  canvas.addEventListener("webglcontextlost", (e) => { e.preventDefault(); bridge.fail("context lost"); });

  w.coins = {
    setActive(i: number) { if (i >= 0 && i < count) active = i; },
    celebrate() { celebrate++; },
    pause(p: boolean) { paused = p; run(); },
  };
  run();
  // tell Kotlin once the first frames are on screen, so it can fade the coins in
  requestAnimationFrame(() => requestAnimationFrame(() => bridge.ready()));
}

(function boot() {
  w.coins = { setActive() {}, celebrate() {}, pause() {} };
  const params = new URLSearchParams(location.search);
  const initial = Math.max(0, Math.min(2, Number(params.get("active") ?? 1) || 0));
  const calm = params.get("calm") === "1" || window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const mount = document.getElementById("stage");
  try {
    if (!mount) throw new Error("no stage");
    const test = document.createElement("canvas");
    if (!test.getContext("webgl2") && !test.getContext("webgl")) throw new Error("no webgl");
    start(mount, initial, calm);
  } catch (e) {
    bridge.fail(String((e as Error)?.message ?? e));
  }
})();
