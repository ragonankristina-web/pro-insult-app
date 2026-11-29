// ONNX Runtime Web — общий для захвата движений (RTMPose) и голоса Брэйни (Piper).
// Грузится один раз из комплекта приложения; на видеокарте (WebGPU), если есть, иначе на процессоре (WASM). Только для *.web.

import { runtimeUrl } from './runtimeAssets';

// import() по адресу CDN прячем от сборщика — модуль грузится только в браузере.
export const importUrl = new Function('u', 'return import(u)') as (u: string) => Promise<any>;

let loading: Promise<any> | null = null;

export function loadOrt() {
  loading ??= runtimeUrl("ort/ort.webgpu.min.mjs").then(importUrl)
    .then(async (ort) => {
      ort.env.wasm.wasmPaths = {
        mjs:await runtimeUrl('ort/ort-wasm-simd-threaded.jsep.mjs'),
        wasm:await runtimeUrl('ort/ort-wasm-simd-threaded.jsep.wasm'),
      };
      // Несколько потоков браузер даёт только изолированной странице; иначе — один.
      ort.env.wasm.numThreads = globalThis.crossOriginIsolated ? Math.min(4, navigator.hardwareConcurrency || 1) : 1;
      return ort;
    })
    .catch((e) => {
      loading = null;
      throw e;
    });
  return loading;
}
