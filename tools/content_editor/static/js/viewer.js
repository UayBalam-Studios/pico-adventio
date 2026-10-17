// A prop model in 3D (three.js 0.170.0, vendored in static/vendor/three; MIT). The model stands on a grid at the
// app's convention (PRD §6.6): a line marks 1.0 unit, a dot the pivot, a ring the catalog's half-width, and the arrow
// points along +Z, where the viewer stands when a story's yaw is 0. Drag to orbit, scroll to zoom.
import * as THREE from "three";
import { GLTFLoader } from "three/addons/loaders/GLTFLoader.js";
import { DRACOLoader } from "three/addons/loaders/DRACOLoader.js";
import { KTX2Loader } from "three/addons/loaders/KTX2Loader.js";
import { MeshoptDecoder } from "three/addons/libs/meshopt_decoder.module.js";
import { OrbitControls } from "three/addons/controls/OrbitControls.js";
import { RoomEnvironment } from "three/addons/environments/RoomEnvironment.js";

const LIBS = "/static/vendor/three/addons/libs/";

function cssColor(name, fallback) {
  const value = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return new THREE.Color(value || fallback);
}

/** Puts a viewer in [container]; returns {load(url), setFacing(deg), setRing(halfWidthFrac), dispose()}. */
export function createViewer(container) {
  const renderer = new THREE.WebGLRenderer({ antialias: true });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  container.append(renderer.domElement);

  const scene = new THREE.Scene();
  scene.background = cssColor("--surface-2", "#23232d");
  const pmrem = new THREE.PMREMGenerator(renderer);
  const environment = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
  scene.environment = environment;
  scene.add(new THREE.HemisphereLight(0xffffff, 0x444455, 0.6));

  const camera = new THREE.PerspectiveCamera(35, 1, 0.01, 200);
  camera.position.set(1.9, 1.3, 2.6);
  const controls = new OrbitControls(camera, renderer.domElement);
  controls.target.set(0, 0.5, 0);
  controls.enableDamping = true;

  const muted = cssColor("--muted", "#9a99a8");
  const accent = cssColor("--accent", "#6bb9f8");
  const gold = cssColor("--gold", "#e4b750");
  const guides = new THREE.Group();
  const grid = new THREE.GridHelper(3, 12, muted, cssColor("--border", "#33333f"));
  guides.add(grid);
  const lineMaterial = new THREE.LineBasicMaterial({ color: gold });
  const heightLine = new THREE.Line(new THREE.BufferGeometry().setFromPoints([new THREE.Vector3(-0.7, 1, 0), new THREE.Vector3(0.7, 1, 0)]), lineMaterial);
  const axisLine = new THREE.Line(new THREE.BufferGeometry().setFromPoints([new THREE.Vector3(0, 0, 0), new THREE.Vector3(0, 1, 0)]), lineMaterial);
  guides.add(heightLine, axisLine);
  const pivot = new THREE.Mesh(new THREE.SphereGeometry(0.018, 16, 8), new THREE.MeshBasicMaterial({ color: gold }));
  guides.add(pivot);
  guides.add(new THREE.ArrowHelper(new THREE.Vector3(0, 0, 1), new THREE.Vector3(0, 0.003, 0), 0.9, accent, 0.12, 0.07));
  let ring = null;
  scene.add(guides);

  const draco = new DRACOLoader().setDecoderPath(`${LIBS}draco/gltf/`).setDecoderConfig({ type: "wasm" });
  const ktx2 = new KTX2Loader().setTranscoderPath(`${LIBS}basis/`).detectSupport(renderer);
  const loader = new GLTFLoader().setDRACOLoader(draco).setKTX2Loader(ktx2).setMeshoptDecoder(MeshoptDecoder);

  const holder = new THREE.Group();
  scene.add(holder);
  let model = null;

  const resize = () => {
    const width = Math.max(container.clientWidth, 1);
    const height = Math.max(container.clientHeight, 1);
    renderer.setSize(width, height, false);
    camera.aspect = width / height;
    camera.updateProjectionMatrix();
  };
  const observer = new ResizeObserver(resize);
  observer.observe(container);
  resize();
  renderer.setAnimationLoop(() => {
    controls.update();
    renderer.render(scene, camera);
  });

  function disposeModel() {
    if (!model) return;
    holder.remove(model);
    model.traverse((node) => {
      node.geometry?.dispose();
      for (const material of [].concat(node.material || [])) {
        for (const value of Object.values(material)) if (value?.isTexture) value.dispose();
        material.dispose();
      }
    });
    model = null;
  }

  return {
    /** Loads a .glb URL in place of the current model; resolves when it shows, rejects with a readable error. */
    async load(url) {
      const gltf = await loader.loadAsync(url);
      disposeModel();
      model = gltf.scene;
      holder.add(model);
      // Frame everything: the model as it stands and the 1.0-unit guides.
      const box = new THREE.Box3().setFromObject(holder).union(new THREE.Box3(new THREE.Vector3(-0.7, 0, -0.7), new THREE.Vector3(0.7, 1, 0.7)));
      const size = box.getSize(new THREE.Vector3()).length();
      const center = box.getCenter(new THREE.Vector3());
      controls.target.copy(center);
      camera.position.copy(center).add(new THREE.Vector3(0.55, 0.35, 0.75).multiplyScalar(size * 1.1));
      camera.near = size / 100;
      camera.far = size * 20;
      camera.updateProjectionMatrix();
    },
    /** Turns the model about +Y like the server's Facing does (counterclockwise seen from above). */
    setFacing(deg) {
      holder.rotation.y = THREE.MathUtils.degToRad(deg || 0);
    },
    /** The catalog's half-width as a ring on the ground (FR-24's fit rule uses it at any yaw). */
    setRing(halfWidthFrac) {
      if (ring) {
        guides.remove(ring);
        ring.geometry.dispose();
        ring = null;
      }
      if (!(halfWidthFrac > 0)) return;
      const points = [];
      for (let i = 0; i <= 64; i++) {
        const a = (i / 64) * Math.PI * 2;
        points.push(new THREE.Vector3(Math.cos(a) * halfWidthFrac, 0.002, Math.sin(a) * halfWidthFrac));
      }
      ring = new THREE.Line(new THREE.BufferGeometry().setFromPoints(points), new THREE.LineBasicMaterial({ color: accent }));
      guides.add(ring);
    },
    dispose() {
      renderer.setAnimationLoop(null);
      observer.disconnect();
      disposeModel();
      controls.dispose();
      draco.dispose();
      ktx2.dispose();
      environment.dispose();
      pmrem.dispose();
      renderer.dispose();
      renderer.forceContextLoss();
      renderer.domElement.remove();
    },
  };
}
