import { lessonBlocks, type Metric } from './demo';
import { speechExercises } from './exercises';

export type PlanExercise = { id: string; metric: Metric; title: string; about: string; path?: string };
export const exerciseLibrary: PlanExercise[] = [
  { id:'moto-raise',metric:'moto',title:'Подъём руки',about:'По параметрам врача',path:'/moto/capture'},
  { id:'moto-elbow',metric:'moto',title:'Сгибание локтя',about:'По параметрам врача',path:'/moto/capture'},
  { id:'moto-hand',metric:'moto',title:'Раскрытие кисти',about:'По параметрам врача',path:'/moto/capture'},
  { id: 'moto-capture', metric: 'moto', title: 'Захват движений', about: 'Плечи, локти и кисти · камера', path: '/moto/capture' },
  ...speechExercises.map(e => ({ id: `speech-${e.id}`, metric: 'speech' as Metric, title: e.title, about: e.about, path: `/speech/${e.id}` })),
  { id: 'think-fruit', metric: 'think', title: 'Фруктовый сад', about: 'Внимание и сортировка · 6 уровней', path: '/think/fruit' },
  ...lessonBlocks.flatMap(b => b.lessons.map((l, i) => ({ id: `${b.metric}-library-${i}`, metric: b.metric, title: l.title, about: l.about }))),
];
