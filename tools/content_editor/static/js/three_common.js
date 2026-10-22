// What the editor's 3D views share (three.js 0.170.0, vendored in static/vendor/three; MIT): the theme's colours, a
// glTF loader for the formats the headset reads (Draco, KTX2/Basis, meshopt), a soft room light, and freeing a
// model's GPU data. The Props tab's viewer and the Stories and Lobby tabs' scene preview both use them.
import * as THREE from "three";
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
