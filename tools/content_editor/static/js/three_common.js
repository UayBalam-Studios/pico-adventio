// What the editor's 3D views share (three.js 0.170.0, vendored in static/vendor/three; MIT): the theme's colours, a
// glTF loader for the formats the headset reads (Draco, KTX2/Basis, meshopt), a soft room light, freeing a model's
// GPU data, and hanging a swinging part on its hinge. The Props tab's viewer and the Stories and Lobby tabs' scene
// preview both use them.
import * as THREE from "three";
import { swingPivot } from "./scene_math.js";
import { GLTFLoader } from "three/addons/loaders/GLTFLoader.js";
import { DRACOLoader } from "three/addons/loaders/DRACOLoader.js";
import { KTX2Loader } from "three/addons/loaders/KTX2Loader.js";
import { MeshoptDecoder } from "three/addons/libs/meshopt_decoder.module.js";
import { RoomEnvironment } from "three/addons/environments/RoomEnvironment.js";

const LIBS = "/static/vendor/three/addons/libs/";

/** A colour from the page's CSS variables, so the views follow the editor's theme. */
export function cssColor(name, fallback) {
  const value = getComputedStyle(document.documentElement).getPropertyValue(name).trim();
  return new THREE.Color(value || fallback);
}

/** A glTF loader for [renderer] that reads Draco, KTX2 (Basis) and meshopt models; dispose() frees its decoders. */
export function createLoader(renderer) {
  const draco = new DRACOLoader().setDecoderPath(`${LIBS}draco/gltf/`).setDecoderConfig({ type: "wasm" });
  const ktx2 = new KTX2Loader().setTranscoderPath(`${LIBS}basis/`).detectSupport(renderer);
  const loader = new GLTFLoader().setDRACOLoader(draco).setKTX2Loader(ktx2).setMeshoptDecoder(MeshoptDecoder);
  return {
    loader,
    dispose() {
      draco.dispose();
      ktx2.dispose();
    },
  };
}

/** A soft room light as an environment map (three.js's RoomEnvironment); dispose() frees it. */
export function createEnvironment(renderer) {
  const pmrem = new THREE.PMREMGenerator(renderer);
  const texture = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
  return {
    texture,
    dispose() {
      texture.dispose();
      pmrem.dispose();
    },
  };
}

/**
 * Hangs the part named [name] of [model] on a hinge, as the app's PropRenderer does (2026-10-22): a group at the top
 * centre of the part's bounds in its parent's frame, with the part under it shifted back so it stays where it was.
 * Turning the hinge about x swings the part. Returns {hinge, part, parent, pivot}, or null when there's no such part.
 */
export function hangOnHinge(model, name) {
  const part = name ? model.getObjectByName(name) : null;
  const parent = part?.parent;
  if (!part || !parent) return null;
  model.updateMatrixWorld(true);
  const toParent = parent.matrixWorld.clone().invert();
  const box = new THREE.Box3();
  part.traverse((node) => {
    if (!node.isMesh) return;
    if (!node.geometry.boundingBox) node.geometry.computeBoundingBox();
    box.union(node.geometry.boundingBox.clone().applyMatrix4(new THREE.Matrix4().multiplyMatrices(toParent, node.matrixWorld)));
  });
  if (box.isEmpty()) return null;
  const pivot = swingPivot(box.min, box.max);
  const hinge = new THREE.Group();
  hinge.name = "swing_hinge";
  hinge.position.set(pivot.x, pivot.y, pivot.z);
  parent.add(hinge);
  // add() takes the part from its parent and keeps its local transform, as PICO's setParent does.
  hinge.add(part);
  part.position.sub(hinge.position);
  model.updateMatrixWorld(true);
  return { hinge, part, parent, pivot };
}

/** Puts a part hung by hangOnHinge back on its parent, where it was. */
export function releaseHinge(rig) {
  rig.part.position.add(rig.hinge.position);
  rig.parent.add(rig.part);
  rig.parent.remove(rig.hinge);
}

/** Frees the geometries, materials and textures under [object]. */
export function disposeTree(object) {
  object.traverse((node) => {
    node.geometry?.dispose();
    for (const material of [].concat(node.material || [])) {
      for (const value of Object.values(material)) if (value?.isTexture) value.dispose();
      material.dispose();
    }
  });
}
