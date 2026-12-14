// Renderização 3D do globo, nós, rotas, navios e zonas de bloqueio (Three.js).
// Convenção de coordenadas idêntica ao backend: globo unitário, Y para cima,
// x = cos(lat)cos(lon), y = sin(lat), z = -cos(lat)sin(lon).

import * as THREE from 'three';
import { TrackballControls } from 'three/addons/controls/TrackballControls.js';
import { CSS2DRenderer, CSS2DObject } from 'three/addons/renderers/CSS2DRenderer.js';

const COLORS = {
  mine: 0xffb648, refinery: 0x7cf29a, open: 0x39d0ff, embargo: 0xff9f1c,
  blockade: 0xff3b5c, ship: 0xffffff, held: 0xff3b5c, chokepoint: 0x8aa0c0,
};
// Texturas: primeiro tenta a pasta local assets/textures/ (coloque ali uma Blue Marble da NASA,
// domínio público, para funcionar offline); se não existir, usa a cópia do repositório do three.js.
const TEXTURE_SOURCES = {
  day:   ['assets/textures/earth_day.jpg',   'https://cdn.jsdelivr.net/gh/mrdoob/three.js@r160/examples/textures/planets/earth_atmos_2048.jpg'],
  ocean: ['assets/textures/earth_ocean.jpg', 'https://cdn.jsdelivr.net/gh/mrdoob/three.js@r160/examples/textures/planets/earth_specular_2048.jpg'],
};

// Rótulos geográficos no estilo do Mapas da Apple
const OCEANS = [
  ['Pacífico Norte', 32, -155], ['Oceano Pacífico Sul', -28, -125], ['Atlântico Norte', 33, -42],
  ['Oceano Atlântico Sul', -24, -15], ['Oceano Índico', -18, 78], ['Oceano Ártico', 82, -20],
  ['Oceano Antártico', -62, 60],
];
const CONTINENTS = [
  ['AMÉRICA DO NORTE', 46, -102], ['AMÉRICA DO SUL', -14, -60], ['EUROPA', 53, 18], ['ÁFRICA', 6, 20],
  ['ÁSIA', 48, 92], ['OCEANIA', -24, 134], ['ANTÁRTIDA', -80, 30],
];
const CARDINALS = ['N', 'NE', 'L', 'SE', 'S', 'SO', 'O', 'NO'];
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
    this.#initGeoLabels();
    this.#initShips();
    this.#initCompass();
    this.#bindEvents();
    this.renderer.setAnimationLoop(() => this.#frame());
  }

  on(evt, fn) { (this.listeners[evt] ??= []).push(fn); }
  #emit(evt, payload) { (this.listeners[evt] ?? []).forEach((fn) => fn(payload)); }

  // ------------------------------------------------------------------ cena
  #initScene() {
    const w = this.container.clientWidth, h = this.container.clientHeight;
    this.scene = new THREE.Scene();
    this.scene.background = new THREE.Color(0x000000);
    this.camera = new THREE.PerspectiveCamera(40, w / h, 0.01, 200);
    this.camera.position.copy(latLonToVec(-12, -52, this.#fitDistance(w / h)));

    this.renderer = new THREE.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true });
    this.renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
    this.renderer.setSize(w, h);
    this.container.appendChild(this.renderer.domElement);

    this.labelRenderer = new CSS2DRenderer();
    this.labelRenderer.setSize(w, h);
    Object.assign(this.labelRenderer.domElement.style, { position: 'absolute', top: '0', pointerEvents: 'none' });
    this.container.appendChild(this.labelRenderer.domElement);

    // Rotação livre (como no Mapas): o norte não fica preso ao topo da tela
    this.controls = new TrackballControls(this.camera, this.renderer.domElement);
    this.controls.rotateSpeed = 2.4;
    this.controls.zoomSpeed = 0.9;
    this.controls.noPan = true;
    this.controls.staticMoving = false;
    this.controls.dynamicDampingFactor = 0.12;
    this.controls.minDistance = 1.25;
    this.controls.maxDistance = 9;

    // Estrelas: pontos pequenos e esparsos, brilho variado
    const n = 2200;
    const pos = new Float32Array(n * 3), col = new Float32Array(n * 3);
    for (let i = 0; i < n; i++) {
      const v = new THREE.Vector3().randomDirection().multiplyScalar(80 + Math.random() * 40);
      pos.set([v.x, v.y, v.z], i * 3);
      const b = 0.25 + Math.random() ** 3 * 0.75;
      col.set([b, b, b], i * 3);
    }
    const starGeo = new THREE.BufferGeometry();
    starGeo.setAttribute('position', new THREE.BufferAttribute(pos, 3));
    starGeo.setAttribute('color', new THREE.BufferAttribute(col, 3));
    this.scene.add(new THREE.Points(starGeo, new THREE.PointsMaterial({ size: 1.6, sizeAttenuation: false, vertexColors: true })));

    this.world = new THREE.Group();
    this.scene.add(this.world);
    this.world.add(this.embargoGroup);

    this.raycaster = new THREE.Raycaster();
    this.raycaster.params.Line.threshold = 0.01;
    this.pointer = new THREE.Vector2();
  }

  /** Distância em que o globo ocupa ~78% da menor dimensão da tela. */
  #fitDistance(aspect) {
    const halfV = THREE.MathUtils.degToRad(40) / 2;
    const half = Math.atan(Math.tan(halfV) * Math.min(1, aspect));
    return 1 / Math.sin(half * 0.78);
  }

  #initEarth() {
    const fallback = this.#fallbackTexture();
    this.earthUniforms = {
      dayMap: { value: fallback },
      oceanMask: { value: null },
      hasOcean: { value: 0 },
    };
    const mat = new THREE.ShaderMaterial({
      uniforms: this.earthUniforms,
      vertexShader: /* glsl */`
        varying vec2 vUv; varying vec3 vNormalV; varying vec3 vViewDir;
        void main() {
          vUv = uv;
          vec4 mv = modelViewMatrix * vec4(position, 1.0);
          vNormalV = normalize(normalMatrix * normal);
          vViewDir = normalize(-mv.xyz);
          gl_Position = projectionMatrix * mv;
        }`,
      fragmentShader: /* glsl */`
        uniform sampler2D dayMap; uniform sampler2D oceanMask; uniform float hasOcean;
        varying vec2 vUv; varying vec3 vNormalV; varying vec3 vViewDir;
        float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
        void main() {
          vec3 day = texture2D(dayMap, vUv).rgb;
          // máscara de oceano: mapa especular (água = branco); sem ele, estima pela cor azulada
          float ocean = hasOcean > 0.5 ? texture2D(oceanMask, vUv).r
                                       : smoothstep(0.02, 0.12, day.b - max(day.r, day.g));
          // Oceano: azul-marinho profundo, com plataforma continental um pouco mais clara
          float shelf = smoothstep(0.30, 0.52, luma(day));
          // (valores lineares; a saída é convertida para sRGB, ~#16244f e ~#2a4a7f)
          vec3 deep = vec3(0.008, 0.018, 0.078);
          vec3 shallow = vec3(0.024, 0.068, 0.215);
          vec3 sea = mix(deep, shallow, shelf);
          // Terra: satélite levemente esverdeado/azulado e menos saturado (visual do Mapas)
          vec3 land = mix(vec3(luma(day)), day, 0.8);
          land = pow(land, vec3(0.85)) * vec3(0.80, 1.0, 0.96) * 1.25;
          vec3 col = mix(land, sea, ocean);
          // Iluminação suave vinda da câmera (globo todo iluminado, sem noite)
          float ndv = max(dot(vNormalV, vViewDir), 0.0);
          col *= 0.72 + 0.28 * pow(ndv, 0.6);
          // Borda de atmosfera fina e clara
          float rim = pow(1.0 - ndv, 6.0);
          col = mix(col, vec3(0.16, 0.30, 0.78), rim * 0.7);
          gl_FragColor = vec4(col, 1.0);
          #include <colorspace_fragment>
        }`,
    });
    this.earth = new THREE.Mesh(new THREE.SphereGeometry(1, 160, 120), mat);
    this.world.add(this.earth);

    this.#loadFirst(TEXTURE_SOURCES.day, (tex) => { this.earthUniforms.dayMap.value = tex; });
    this.#loadFirst(TEXTURE_SOURCES.ocean, (tex) => {
      this.earthUniforms.oceanMask.value = tex;
      this.earthUniforms.hasOcean.value = 1;
    }, false);

    // Linha do Equador (contínua), trópicos e círculos polares (tracejados)
    const solid = new THREE.LineBasicMaterial({ color: 0xc8d6ee, transparent: true, opacity: 0.55 });
    const dashed = new THREE.LineDashedMaterial({ color: 0xc8d6ee, transparent: true, opacity: 0.45, dashSize: 0.012, gapSize: 0.01 });
    const parallel = (lat, material) => {
      const pts = [];
      for (let lon = -180; lon <= 180; lon += 1) pts.push(latLonToVec(lat, lon, 1.0015));
      const line = new THREE.Line(new THREE.BufferGeometry().setFromPoints(pts), material);
      line.computeLineDistances();
      this.world.add(line);
    };
    parallel(0, solid);
    for (const lat of [23.44, -23.44, 66.56, -66.56]) parallel(lat, dashed);

    // Halo externo bem fino
    const halo = new THREE.Mesh(
      new THREE.SphereGeometry(1.018, 96, 64),
      new THREE.ShaderMaterial({
        transparent: true, side: THREE.BackSide, blending: THREE.AdditiveBlending, depthWrite: false,
        vertexShader: `varying vec3 vN; void main(){ vN = normalize(normalMatrix*normal);
          gl_Position = projectionMatrix*modelViewMatrix*vec4(position,1.0); }`,
        fragmentShader: `varying vec3 vN; void main(){ float i = pow(clamp(0.45 - dot(vN, vec3(0,0,1.0)), 0.0, 1.0), 6.0) * 14.0;
          gl_FragColor = vec4(0.45,0.65,1.0,1.0)*i; }`,
      }));
    this.scene.add(halo);
  }

  /** Carrega a primeira URL que responder. */
  #loadFirst(urls, onLoad, srgb = true, i = 0) {
    if (i >= urls.length) return;
    new THREE.TextureLoader().load(urls[i], (tex) => {
      if (srgb) tex.colorSpace = THREE.SRGBColorSpace;
      tex.anisotropy = this.renderer.capabilities.getMaxAnisotropy();
      onLoad(tex);
    }, undefined, () => this.#loadFirst(urls, onLoad, srgb, i + 1));
  }

  /** Textura procedural usada enquanto (ou se) a textura da Terra não carregar. */
  #fallbackTexture() {
    const c = document.createElement('canvas');
    c.width = 64; c.height = 32;
    const g = c.getContext('2d');
    g.fillStyle = '#0a1f4a'; g.fillRect(0, 0, 64, 32);
    const tex = new THREE.CanvasTexture(c);
    tex.colorSpace = THREE.SRGBColorSpace;
    return tex;
  }

  #initGeoLabels() {
    this.geoLabels = [];
    const add = (text, lat, lon, cls) => {
      const el = document.createElement('div');
      el.className = `geo-label ${cls}`;
      // oceanos: uma palavra por linha ("Atlântico / Norte"); continentes: "AMÉRICA / DO NORTE"
      el.innerHTML = cls === 'ocean' ? text.split(' ').join('<br>') : text.replace(' ', '<br>');
      const obj = new CSS2DObject(el);
      const normal = latLonToVec(lat, lon);
      obj.position.copy(normal.clone().multiplyScalar(1.01));
      this.world.add(obj);
      this.geoLabels.push({ el, normal, cls });
    };
    OCEANS.forEach(([t, la, lo]) => add(t, la, lo, 'ocean'));
    CONTINENTS.forEach(([t, la, lo]) => add(t, la, lo, 'continent'));
  }

  #initCompass() {
    const el = document.createElement('button');
    el.id = 'compass';
    el.title = 'Bússola — toque para orientar o norte para cima';
    const ticks = Array.from({ length: 24 }, (_, i) =>
      `<i style="transform:rotate(${i * 15}deg) translateY(-24px)" class="${i % 6 === 0 ? 'major' : ''}"></i>`).join('');
    el.innerHTML = `<div class="dial">${ticks}<b class="north"></b></div><span class="dir">N</span>`;
    document.body.appendChild(el);
    this.compass = { el, dial: el.querySelector('.dial'), dir: el.querySelector('.dir'), heading: 0 };
    el.addEventListener('click', () => { this._alignNorth = true; });
  }

  /** Rumo (rad) do topo da tela em relação ao norte, no ponto do globo voltado para a câmera. */
  #heading() {
    const p = this.camera.position.clone().normalize();
    const north = new THREE.Vector3(0, 1, 0).sub(p.clone().multiplyScalar(p.y));
    if (north.lengthSq() < 1e-6) return this.compass.heading; // sobre um polo
    north.normalize();
    const east = new THREE.Vector3().crossVectors(new THREE.Vector3(0, 1, 0), p).normalize();
    const up = new THREE.Vector3(0, 1, 0).applyQuaternion(this.camera.quaternion);
    up.sub(p.clone().multiplyScalar(up.dot(p)));
    return Math.atan2(up.dot(east), up.dot(north));
  }

  #updateCompass() {
    let h = this.#heading();
    if (this._alignNorth) {
      // gira a câmera em torno do eixo de visão até o norte apontar para cima
      const axis = this.camera.position.clone().normalize();
      const step = Math.sign(h) * THREE.MathUtils.clamp(Math.abs(h) * 0.25, 0.003, 0.3);
      this.camera.up.applyAxisAngle(axis, step);
      this.camera.lookAt(0, 0, 0);
      const h2 = this.#heading();
      if (Math.abs(h2) > Math.abs(h)) { // sentido errado: desfaz e inverte
        this.camera.up.applyAxisAngle(axis, -2 * step);
        this.camera.lookAt(0, 0, 0);
      }
      h = this.#heading();
      if (Math.abs(h) < 0.004) this._alignNorth = false;
    }
    this.compass.heading = h;
    this.compass.dial.style.transform = `rotate(${-h}rad)`;
    const deg = (THREE.MathUtils.radToDeg(h) + 360) % 360;
    this.compass.dir.textContent = CARDINALS[Math.round(deg / 45) % 8];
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
      el.className = 'nation-label';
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

    // rótulos: só no hemisfério visível, com fade perto da borda; nível de detalhe pelo zoom
    const camDir = this.camera.position.clone().normalize();
    const dist = this.camera.position.length();
    const fade = (d) => THREE.MathUtils.smoothstep(d, 0.3, 0.55);
    for (const l of this.geoLabels) {
      const show = l.cls === 'ocean' ? 1 : THREE.MathUtils.smoothstep(dist, 1.8, 2.4);
      l.el.style.opacity = (fade(l.normal.dot(camDir)) * show).toFixed(2);
    }
    const nationShow = 1 - THREE.MathUtils.smoothstep(dist, 2.2, 3.0);
    for (const l of this.nationLabels.values()) l.el.style.opacity = (fade(l.normal.dot(camDir)) * nationShow).toFixed(2);
    this.#updateCompass();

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
      this.controls.handleResize();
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
