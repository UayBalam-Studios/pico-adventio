// A prop model in 3D (three.js 0.170.0, vendored in static/vendor/three; MIT). The model stands on a grid at the
// app's convention (PRD §6.6): a line marks 1.0 unit, a dot the pivot, a ring the catalog's half-width, and the arrow
// points along +Z, where the viewer stands when a story's yaw is 0. A swinging part (2026-10-22) swings on its hinge,
// marked with a small dot. Drag to orbit, scroll to zoom.
import * as THREE from "three";
import { OrbitControls } from "three/addons/controls/OrbitControls.js";
import { swingAngle } from "./scene_math.js";
import { createEnvironment, createLoader, cssColor, disposeTree, hangOnHinge, releaseHinge } from "./three_common.js";

/** Puts a viewer in [container]; returns {load(url), setFacing(deg), setRing(halfWidthFrac), setSwing(swing), dispose()}. */
export function createViewer(container) {
  const renderer = new THREE.WebGLRenderer({ antialias: true });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  container.append(renderer.domElement);

  const scene = new THREE.Scene();
  scene.background = cssColor("--surface-2", "#23232d");
  const environment = createEnvironment(renderer);
  scene.environment = environment.texture;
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

  const loaders = createLoader(renderer);

  const holder = new THREE.Group();
  scene.add(holder);
  let model = null;
  let swing = null; // the wanted swing: {part, degrees, periodS}
  let rig = null; // the hung part, once the model has it
  const hingeDot = new THREE.Mesh(new THREE.SphereGeometry(0.012, 12, 6), new THREE.MeshBasicMaterial({ color: gold, depthTest: false }));
  hingeDot.renderOrder = 1;
  const startedAt = performance.now();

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
    if (rig) rig.hinge.rotation.x = THREE.MathUtils.degToRad(swingAngle((performance.now() - startedAt) / 1000, swing.degrees, swing.periodS));
    controls.update();
    renderer.render(scene, camera);
  });

  /** Hangs the wanted swing's part on its hinge, after taking down the one before. */
  function hang() {
    if (rig) {
      rig.hinge.remove(hingeDot);
      releaseHinge(rig);
      rig = null;
    }
    if (!model || !swing) return;
    rig = hangOnHinge(model, swing.part);
    rig?.hinge.add(hingeDot);
  }

  function disposeModel() {
    if (!model) return;
    if (rig) rig.hinge.remove(hingeDot);
    rig = null;
    holder.remove(model);
    disposeTree(model);
    model = null;
  }

  return {
    /** Loads a .glb URL in place of the current model; resolves when it shows, rejects with a readable error. */
    async load(url) {
      const gltf = await loaders.loader.loadAsync(url);
      disposeModel();
      model = gltf.scene;
      holder.add(model);
      hang();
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
    /**
     * Swings a part as the app will (2026-10-22): [swing] is {part, degrees, periodS}, or null for none. Returns
     * whether the model has that part (true while the model is still loading).
     */
    setSwing(next) {
      const valid = next?.part && next.degrees > 0 && next.periodS > 0;
      swing = valid ? { part: next.part, degrees: Number(next.degrees), periodS: Number(next.periodS) } : null;
      if (!rig || !swing || rig.part.name !== swing.part) hang();
      return !swing || !model || rig !== null;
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
      hingeDot.geometry.dispose();
      hingeDot.material.dispose();
      controls.dispose();
      loaders.dispose();
      environment.dispose();
      renderer.dispose();
      renderer.forceContextLoss();
      renderer.domElement.remove();
    },
  };
}
