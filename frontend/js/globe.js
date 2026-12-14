// Renderização 3D do globo, nós, rotas, navios e zonas de bloqueio (Three.js).
// Convenção de coordenadas idêntica ao backend: globo unitário, Y para cima,
// x = cos(lat)cos(lon), y = sin(lat), z = -cos(lat)sin(lon).

import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { CSS2DRenderer, CSS2DObject } from 'three/addons/renderers/CSS2DRenderer.js';

const COLORS = {
  mine: 0xffb648, refinery: 0x7cf29a, open: 0x39d0ff, embargo: 0xff9f1c,
  blockade: 0xff3b5c, ship: 0xffffff, held: 0xff3b5c, chokepoint: 0x8aa0c0,
};
const EARTH_TEXTURE = 'https://cdn.jsdelivr.net/gh/mrdoob/three.js@r160/examples/textures/planets/earth_atmos_2048.jpg';
const MAX_SHIPS = 4096;

export const toVec = (a) => new THREE.Vector3(a[0], a[1], a[2]);

export function toLatLon(v) {
  const n = v.clone().normalize();
  return { lat: THREE.MathUtils.radToDeg(Math.asin(n.y)), lon: THREE.MathUtils.radToDeg(Math.atan2(-n.z, n.x)) };
}

export function latLonToVec(lat, lon, r = 1) {
  const la = THREE.MathUtils.degToRad(lat), lo = THREE.MathUtils.degToRad(lon);
  return new THREE.Vector3(r * Math.cos(la) * Math.cos(lo), r * Math.sin(la), -r * Math.cos(la) * Math.sin(lo));
}

/** Slerp entre dois pontos da esfera (vetores), com elevação senoidal opcional. */
function arcPoints(a, b, segments = 48, altitude = 0.05) {
  const ua = a.clone().normalize(), ub = b.clone().normalize();
  const axis = new THREE.Vector3().crossVectors(ua, ub).normalize();
  const angle = ua.angleTo(ub);
  const q = new THREE.Quaternion();
  const pts = [];
  for (let i = 0; i <= segments; i++) {
    const t = i / segments;
    q.setFromAxisAngle(axis, angle * t);
    pts.push(ua.clone().applyQuaternion(q).multiplyScalar(1 + altitude * Math.sin(Math.PI * t)));
  }
  return pts;
}

export class Globe {
  constructor(container) {
    this.container = container;
    this.listeners = {};
    this.facilities = new Map();
    this.routes = new Map();
    this.ships = new Map();
    this.blockades = new Map();
    this.nationLabels = new Map();
    this.embargoGroup = new THREE.Group();
    this.tickMs = 250;
    this.blockMode = false;

    this.#initScene();
    this.#initEarth();
    this.#initShips();
    this.#bindEvents();
    this.renderer.setAnimationLoop(() => this.#frame());
  }

  on(evt, fn) { (this.listeners[evt] ??= []).push(fn); }
  #emit(evt, payload) { (this.listeners[evt] ?? []).forEach((fn) => fn(payload)); }

  // ------------------------------------------------------------------ cena
  #initScene() {
    const w = this.container.clientWidth, h = this.container.clientHeight;
    this.scene = new THREE.Scene();
    this.camera = new THREE.PerspectiveCamera(45, w / h, 0.01, 100);
    this.camera.position.copy(latLonToVec(10, -30, 3.4));

    this.renderer = new THREE.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true });
    this.renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
    this.renderer.setSize(w, h);
    this.container.appendChild(this.renderer.domElement);

    this.labelRenderer = new CSS2DRenderer();
    this.labelRenderer.setSize(w, h);
    Object.assign(this.labelRenderer.domElement.style, { position: 'absolute', top: '0', pointerEvents: 'none' });
    this.container.appendChild(this.labelRenderer.domElement);

    this.controls = new OrbitControls(this.camera, this.renderer.domElement);
    this.controls.enableDamping = true;
    this.controls.minDistance = 1.3;
    this.controls.maxDistance = 8;
    this.controls.rotateSpeed = 0.5;

    this.scene.add(new THREE.AmbientLight(0xffffff, 0.55));
    const sun = new THREE.DirectionalLight(0xffffff, 1.6);
    sun.position.set(5, 3, 5);
    this.scene.add(sun);

    // Estrelas
    const starGeo = new THREE.BufferGeometry();
    const pos = new Float32Array(3000 * 3);
    for (let i = 0; i < pos.length; i += 3) {
      const v = new THREE.Vector3().randomDirection().multiplyScalar(30 + Math.random() * 20);
      pos.set([v.x, v.y, v.z], i);
    }
    starGeo.setAttribute('position', new THREE.BufferAttribute(pos, 3));
    this.scene.add(new THREE.Points(starGeo, new THREE.PointsMaterial({ color: 0x8899bb, size: 0.06 })));

    this.world = new THREE.Group();
    this.scene.add(this.world);
    this.world.add(this.embargoGroup);

    this.raycaster = new THREE.Raycaster();
    this.raycaster.params.Line.threshold = 0.01;
    this.pointer = new THREE.Vector2();
  }

  #initEarth() {
    const geo = new THREE.SphereGeometry(1, 128, 96);
    const mat = new THREE.MeshPhongMaterial({ color: 0xffffff, shininess: 12, specular: 0x223344 });
    mat.map = this.#fallbackTexture();
    new THREE.TextureLoader().load(EARTH_TEXTURE, (tex) => {
      tex.colorSpace = THREE.SRGBColorSpace;
      tex.anisotropy = 8;
      mat.map = tex;
      mat.color.setHex(0x9aa6b8); // escurece a textura para destacar as camadas de dados
      mat.needsUpdate = true;
    });
    this.earth = new THREE.Mesh(geo, mat);
    this.world.add(this.earth);

    // Graticule (paralelos e meridianos a cada 30°)
    const grat = new THREE.Group();
    const gm = new THREE.LineBasicMaterial({ color: 0x3a5a80, transparent: true, opacity: 0.25 });
    for (let lat = -60; lat <= 60; lat += 30) {
      const pts = [];
      for (let lon = -180; lon <= 180; lon += 3) pts.push(latLonToVec(lat, lon, 1.001));
      grat.add(new THREE.Line(new THREE.BufferGeometry().setFromPoints(pts), gm));
    }
    for (let lon = -180; lon < 180; lon += 30) {
      const pts = [];
      for (let lat = -90; lat <= 90; lat += 3) pts.push(latLonToVec(lat, lon, 1.001));
      grat.add(new THREE.Line(new THREE.BufferGeometry().setFromPoints(pts), gm));
    }
    this.world.add(grat);

    // Atmosfera (fresnel)
    const atmo = new THREE.Mesh(
      new THREE.SphereGeometry(1.06, 64, 48),
      new THREE.ShaderMaterial({
        transparent: true, side: THREE.BackSide, blending: THREE.AdditiveBlending, depthWrite: false,
        vertexShader: `varying vec3 vN; void main(){ vN = normalize(normalMatrix*normal);
          gl_Position = projectionMatrix*modelViewMatrix*vec4(position,1.0); }`,
        fragmentShader: `varying vec3 vN; void main(){ float i = pow(0.75 - dot(vN, vec3(0,0,1.0)), 3.0);
          gl_FragColor = vec4(0.22,0.65,1.0,1.0)*i; }`,
      }));
    this.scene.add(atmo);
  }

  /** Textura procedural usada enquanto (ou se) a textura da Terra não carregar. */
  #fallbackTexture() {
    const c = document.createElement('canvas');
    c.width = 1024; c.height = 512;
    const g = c.getContext('2d');
    const grd = g.createLinearGradient(0, 0, 0, 512);
    grd.addColorStop(0, '#0b2140'); grd.addColorStop(0.5, '#0f2d55'); grd.addColorStop(1, '#0b2140');
    g.fillStyle = grd; g.fillRect(0, 0, 1024, 512);
    const tex = new THREE.CanvasTexture(c);
    tex.colorSpace = THREE.SRGBColorSpace;
    return tex;
  }

  #initShips() {
    const geo = new THREE.ConeGeometry(0.006, 0.022, 6);
    geo.rotateX(Math.PI / 2); // aponta para +Z (direção usada por lookAt)
    this.shipMesh = new THREE.InstancedMesh(geo, new THREE.MeshBasicMaterial({ color: 0xffffff }), MAX_SHIPS);
    this.shipMesh.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
    this.shipMesh.count = 0;
    this.shipMesh.frustumCulled = false;
    this.world.add(this.shipMesh);
    this._dummy = new THREE.Object3D();
    this._color = new THREE.Color();
  }

  // ------------------------------------------------------------------ dados
  setTopology(topo) {
    // limpa anteriores
    for (const f of this.facilities.values()) this.world.remove(f.mesh);
    for (const r of this.routes.values()) this.world.remove(r.line);
    for (const l of this.nationLabels.values()) this.world.remove(l.obj);
    this.facilities.clear(); this.routes.clear(); this.nationLabels.clear();
    this.nationPos = new Map(topo.nations.map((n) => [n.code, toVec(n.pos)]));

    const sphere = new THREE.SphereGeometry(0.012, 16, 12);
    for (const f of topo.facilities) {
      const color = f.type === 'MINE' ? COLORS.mine : COLORS.refinery;
      const mesh = new THREE.Mesh(sphere, new THREE.MeshBasicMaterial({ color }));
      mesh.position.copy(toVec(f.pos).multiplyScalar(1.004));
      mesh.userData = { kind: 'facility', data: f };
      this.world.add(mesh);
      this.facilities.set(f.id, { mesh, data: f, state: null });
    }

    for (const r of topo.routes) {
      const geo = new THREE.BufferGeometry().setFromPoints(r.arc.map(toVec));
      const line = new THREE.Line(geo, this.#routeMaterial('OPEN'));
      line.computeLineDistances();
      line.userData = { kind: 'route', data: r };
      this.world.add(line);
      this.routes.set(r.id, { line, data: r, status: 'OPEN' });
    }

    for (const n of topo.nations) {
      const el = document.createElement('div');
      el.textContent = n.code;
      el.title = n.name;
      Object.assign(el.style, { color: '#9fb4d0', font: '600 10px system-ui', letterSpacing: '1px',
        textShadow: '0 0 4px #000', padding: '1px 3px' });
      const obj = new CSS2DObject(el);
      obj.position.copy(toVec(n.pos).multiplyScalar(1.03));
      this.world.add(obj);
      this.nationLabels.set(n.code, { obj, el, normal: toVec(n.pos).normalize() });
    }

    for (const c of topo.chokepoints) {
      const m = new THREE.Mesh(new THREE.RingGeometry(0.008, 0.011, 20),
        new THREE.MeshBasicMaterial({ color: COLORS.chokepoint, side: THREE.DoubleSide, transparent: true, opacity: 0.7 }));
      const p = toVec(c.pos);
      m.position.copy(p.clone().multiplyScalar(1.002));
      m.lookAt(p.clone().multiplyScalar(2));
      m.userData = { kind: 'chokepoint', data: c };
      this.world.add(m);
    }
  }

  #routeMaterial(status) {
    this._routeMats ??= {
      OPEN: new THREE.LineBasicMaterial({ color: COLORS.open, transparent: true, opacity: 0.55 }),
      EMBARGO: new THREE.LineDashedMaterial({ color: COLORS.embargo, dashSize: 0.02, gapSize: 0.015, transparent: true, opacity: 0.85 }),
      BLOCKADE: new THREE.LineDashedMaterial({ color: COLORS.blockade, dashSize: 0.012, gapSize: 0.012 }),
    };
    return this._routeMats[status];
  }

  /** Recebe um WorldState da API e atualiza a cena. */
  update(state, tickMs) {
    if (tickMs) this.tickMs = tickMs;
    const now = performance.now();

    for (const rs of state.routes) {
      const r = this.routes.get(rs.id);
      if (r && r.status !== rs.status) {
        r.status = rs.status;
        r.line.material = this.#routeMaterial(rs.status);
      }
      if (r) r.state = rs;
    }

    for (const fs of state.facilities) {
      const f = this.facilities.get(fs.id);
      if (f) f.state = fs;
    }

    // Navios: interpola da posição atual renderizada até a nova posição do servidor
    const seen = new Set();
    for (const s of state.ships) {
      seen.add(s.id);
      const target = toVec(s.pos);
      const prev = this.ships.get(s.id);
      if (prev) {
        prev.from = prev.current.clone();
        prev.to = target;
        prev.t0 = now;
        prev.data = s;
      } else {
        this.ships.set(s.id, { from: target.clone(), to: target, current: target.clone(), t0: now, data: s });
      }
    }
    for (const id of [...this.ships.keys()]) if (!seen.has(id)) this.ships.delete(id);

    // Bloqueios
    const bSeen = new Set();
    for (const b of state.blockades) {
      bSeen.add(b.id);
      if (!this.blockades.has(b.id)) this.blockades.set(b.id, this.#makeBlockade(b));
      this.blockades.get(b.id).data = b;
    }
    for (const [id, b] of this.blockades) {
      if (!bSeen.has(id)) { this.world.remove(b.group); this.blockades.delete(id); }
    }

    this.#updateEmbargoArcs(state.relations);
  }

  #makeBlockade(b) {
    const group = new THREE.Group();
    const center = toVec(b.pos);
    const sphere = new THREE.Mesh(
      new THREE.SphereGeometry(b.radiusUnit, 32, 24),
      new THREE.MeshBasicMaterial({ color: COLORS.blockade, transparent: true, opacity: 0.18, depthWrite: false }));
    sphere.position.copy(center);
    sphere.userData = { kind: 'blockade', data: b };
    const ring = new THREE.Mesh(
      new THREE.RingGeometry(b.radiusUnit * 0.96, b.radiusUnit, 64),
      new THREE.MeshBasicMaterial({ color: COLORS.blockade, side: THREE.DoubleSide, transparent: true, opacity: 0.9 }));
    ring.position.copy(center.clone().multiplyScalar(1.002));
    ring.lookAt(center.clone().multiplyScalar(2));
    group.add(sphere, ring);
    this.world.add(group);
    return { group, sphere, ring, data: b };
  }

  #updateEmbargoArcs(relations) {
    if (!this.nationPos) return;
    const key = relations.filter((r) => r.embargo).map((r) => [r.from, r.to].sort().join('-'));
    const unique = [...new Set(key)].sort();
    const sig = unique.join('|');
    if (sig === this._embargoSig) return;
    this._embargoSig = sig;
    this.embargoGroup.clear();
    const mat = new THREE.LineDashedMaterial({ color: COLORS.blockade, dashSize: 0.03, gapSize: 0.02, transparent: true, opacity: 0.9 });
    for (const pair of unique) {
      const [a, b] = pair.split('-');
      const pts = arcPoints(this.nationPos.get(a), this.nationPos.get(b), 64, 0.25);
      const line = new THREE.Line(new THREE.BufferGeometry().setFromPoints(pts), mat);
      line.computeLineDistances();
      line.userData = { kind: 'embargo', data: { pair } };
      this.embargoGroup.add(line);
    }
  }

  setBlockMode(on) {
    this.blockMode = on;
    this.container.classList.toggle('blockmode', on);
  }

  // ------------------------------------------------------------------ loop
  #frame() {
    const now = performance.now();
    this.controls.update();

    // navios
    let i = 0;
    const d = this._dummy;
    for (const s of this.ships.values()) {
      if (i >= MAX_SHIPS) break;
      const a = Math.min(1, (now - s.t0) / Math.max(16, this.tickMs));
      s.current.copy(s.from).lerp(s.to, a).normalize();
      const pos = s.current.clone().multiplyScalar(1.006);
      const dir = s.to.clone().sub(s.from);
      if (dir.lengthSq() < 1e-12) {
        // parado: orienta pela rota (próximo ponto) se possível
        const r = this.routes.get(s.data.route);
        if (r) {
          const arc = r.data.arc, k = Math.min(arc.length - 1, Math.floor(s.data.progress * (arc.length - 1)) + 1);
          dir.copy(toVec(arc[k]).normalize().sub(s.current));
        }
      }
      d.position.copy(pos);
      d.up.copy(s.current);
      d.lookAt(pos.clone().add(dir.lengthSq() > 0 ? dir.normalize() : new THREE.Vector3(0, 1, 0)));
      const held = s.data.status === 'HELD';
      const pulse = held ? 1 + 0.35 * Math.sin(now / 120) : 1;
      d.scale.setScalar(pulse);
      d.updateMatrix();
      this.shipMesh.setMatrixAt(i, d.matrix);
      this.shipMesh.setColorAt(i, this._color.setHex(held ? COLORS.held : COLORS.ship));
      i++;
    }
    this.shipMesh.count = i;
    this.shipMesh.instanceMatrix.needsUpdate = true;
    if (this.shipMesh.instanceColor) this.shipMesh.instanceColor.needsUpdate = true;

    // bloqueios pulsantes
    for (const b of this.blockades.values()) {
      b.sphere.material.opacity = 0.14 + 0.08 * Math.sin(now / 400);
    }

    // rótulos só no hemisfério visível
    const camDir = this.camera.position.clone().normalize();
    for (const l of this.nationLabels.values()) l.el.style.opacity = l.normal.dot(camDir) > 0.15 ? '1' : '0';

    this.renderer.render(this.scene, this.camera);
    this.labelRenderer.render(this.scene, this.camera);
  }

  // ------------------------------------------------------------------ interação
  #bindEvents() {
    window.addEventListener('resize', () => {
      const w = this.container.clientWidth, h = this.container.clientHeight;
      this.camera.aspect = w / h;
      this.camera.updateProjectionMatrix();
      this.renderer.setSize(w, h);
      this.labelRenderer.setSize(w, h);
    });

    const el = this.renderer.domElement;
    el.addEventListener('pointermove', (e) => {
      this.#setPointer(e);
      this.#emit('hover', { hit: this.#pickObject(), x: e.clientX, y: e.clientY });
    });

    let downAt = null;
    el.addEventListener('pointerdown', (e) => { downAt = [e.clientX, e.clientY]; });
    el.addEventListener('pointerup', (e) => {
      if (!downAt || Math.hypot(e.clientX - downAt[0], e.clientY - downAt[1]) > 5) return; // foi arrasto
      this.#setPointer(e);
      if (this.blockMode) {
        this.raycaster.setFromCamera(this.pointer, this.camera);
        const hit = this.raycaster.intersectObject(this.earth)[0];
        if (hit) this.#emit('pickGlobe', toLatLon(hit.point));
      } else {
        const hit = this.#pickObject();
        if (hit) this.#emit('select', hit);
      }
    });
  }

  #setPointer(e) {
    const r = this.renderer.domElement.getBoundingClientRect();
    this.pointer.set(((e.clientX - r.left) / r.width) * 2 - 1, -((e.clientY - r.top) / r.height) * 2 + 1);
  }

  #pickObject() {
    this.raycaster.setFromCamera(this.pointer, this.camera);
    const candidates = [
      ...[...this.facilities.values()].map((f) => f.mesh),
      ...[...this.blockades.values()].map((b) => b.sphere),
      ...[...this.routes.values()].map((r) => r.line),
      this.earth,
    ];
    const hits = this.raycaster.intersectObjects(candidates, false);
    // ignora tudo que estiver atrás da Terra
    const earthHit = hits.find((h) => h.object === this.earth);
    const first = hits.find((h) => h.object !== this.earth && (!earthHit || h.distance <= earthHit.distance + 0.02));
    if (!first) return null;
    const ud = first.object.userData;
    if (ud.kind === 'facility') return { ...ud, state: this.facilities.get(ud.data.id).state };
    if (ud.kind === 'route') return { ...ud, state: this.routes.get(ud.data.id).state };
    return ud;
  }

  /** Captura o frame atual como PNG (útil para relatórios). */
  screenshot() { return this.renderer.domElement.toDataURL('image/png'); }
}
