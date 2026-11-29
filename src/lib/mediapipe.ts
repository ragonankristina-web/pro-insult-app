// Модель MediaPipe для браузера: мимика (упражнения «Речь»). Поза тела — RTMPose (rtmposeWeb.ts).
// Считаются прямо на устройстве — видео никуда не отправляется, из сети один раз загружается модель.
// Вызывается только из *.web.tsx.

import { runtimeUrl } from './runtimeAssets';

export type FaceLandmarker = {
  detectForVideo: (v: HTMLVideoElement, t: number) => {
    faceBlendshapes?: { categories: { categoryName: string; score: number }[] }[];
  };
};

// import() по адресу CDN прячем от сборщика — модуль грузится только в браузере.
const importUrl = new Function('u', 'return import(u)') as (u: string) => Promise<any>;

function once<T>(make: () => Promise<T>) {
  let p: Promise<T> | null = null;
  return () => {
    p ??= make().catch((e) => {
      p = null;
      throw e;
    });
    return p;
  };
}

async function create<T>(kind: 'FaceLandmarker', model: string, options: object): Promise<T> {
  const vision = await importUrl(await runtimeUrl("vision/vision_bundle.mjs"));
  const selected = await vision.FilesetResolver.forVisionTasks('vision/wasm');
  const files = {wasmLoaderPath:await runtimeUrl(selected.wasmLoaderPath),wasmBinaryPath:await runtimeUrl(selected.wasmBinaryPath)};
  const modelAssetPath=await runtimeUrl(model);
  const make = (delegate: 'GPU' | 'CPU') =>
    vision[kind].createFromOptions(files, { baseOptions: { modelAssetPath, delegate }, runningMode: 'VIDEO', ...options });
  // Видеокарта быстрее, но доступна не во всех браузерах — тогда считаем на процессоре.
  return make('GPU').catch(() => make('CPU'));
}

export const loadFaceLandmarker = once(() =>
  create<FaceLandmarker>('FaceLandmarker', 'vision/face_landmarker.task', {
    outputFaceBlendshapes: true,
    numFaces: 1,
  }),
);

