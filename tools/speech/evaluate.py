"""Оценка по дикторам и настройка повторного ранжирования на размеченных записях."""
import argparse
from collections import defaultdict
import hashlib
import json
import os
from pathlib import Path
from time import perf_counter

import numpy as np
from engine import Engine, ROOT, read_wav
from scoring import DEFAULT, Errors, edits, mbr, posterior, spoken_words, words


def speaker_key(name):
    return hashlib.sha256(name.encode()).hexdigest()


def corpus(path):
    records = []
    seen = set()
    for line in path.read_text("utf-8-sig").splitlines():
        if not line.strip():
            continue
        row = json.loads(line)
        if not all(isinstance(row.get(k), str) for k in ("audio", "speaker", "reference")) or not row["speaker"].strip():
            raise ValueError("Укажите файл, расшифровку и код диктора для каждой записи.")
        row["path"] = (path.parent / row["audio"]).resolve()
        if row["path"] in seen:
            raise ValueError("Одна запись указана в выборке дважды.")
        seen.add(row["path"])
        records.append(row)
    if not records:
        raise ValueError("Выборка пуста.")
    return records


def reference_phones(record, engine):
    if "phones" in record:
        return record["phones"].split()
    result = []
    for token in spoken_words(record["reference"]):
        pronunciation = engine.phones.tri.lookup_word(token)
        if not pronunciation:
            return None
        result.extend(pronunciation.split())
    return result


def fit(samples):
    # Линейный дискриминативный слой над неизменными акустическими сетями.
    # Градиент ожидаемой ошибки равен ковариации ошибки и признаков.
    train = []
    for record, result, ref_phones in samples:
        rows = result["rows"]
        if not rows:
            continue
        ref = words(record["reference"])
        word_loss = np.array([edits(ref, words(r["text"])).total / max(1, len(ref)) for r in rows])
        # Пропущенное выравнивание не должно получать нулевую фонемную ошибку.
        use_phones = bool(ref_phones) and all(r["phones"] for r in rows)
        phone_loss = np.array([edits(ref_phones, r["phones"]).total / len(ref_phones)
                               for r in rows]) if use_phones else 0
        features = np.array([r["features"] for r in rows])
        train.append((rows, features, word_loss, phone_loss))
    if not any(len(item[0]) > 1 for item in train):
        raise ValueError("Для настройки нужны записи с конкурирующими гипотезами.")
    weights = np.array(DEFAULT)
    for _ in range(120):
        grad = np.zeros_like(weights)
        for rows, features, word_loss, phone_loss in train:
            p = np.array(posterior(rows, weights))
            expectation = p @ features
            target = np.flatnonzero(word_loss == 0)
            if target.size:
                # N-best MMI: производная -log P(эталон | запись).
                grad += expectation - features[target[0]]
            loss = word_loss + 0.5 * phone_loss
            grad += (p * (loss - p @ loss)) @ features
        weights -= 0.06 * (grad / len(train) + 0.04 * (weights - DEFAULT))
        weights = np.clip(weights, 0, 8)
    return weights.tolist()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path, help="Список размеченных WAV в формате JSONL")
    parser.add_argument("--fit", type=Path, help="Сохранить веса, подобранные на этой выборке")
    parser.add_argument("--weights", type=Path, help="Проверить сохранённые веса на других дикторах")
    parser.add_argument("--details", type=Path, help="Записать пофразовые расшифровки и звуковое выравнивание в JSON")
    args = parser.parse_args()
    if args.fit and (args.weights or os.getenv("PRO_SPEECH_WEIGHTS")):
        parser.error("Для настройки используйте исходные веса.")
    records = corpus(args.manifest)
    keys = {speaker_key(r["speaker"]) for r in records}
    weight_path = args.weights or os.getenv("PRO_SPEECH_WEIGHTS") or (None if args.fit else ROOT / "weights-synthetic.json")
    if weight_path:
        config = json.loads(Path(weight_path).read_text("utf-8"))
        if keys.intersection(config["speakers"]):
            parser.error("В проверочной выборке есть дикторы, использованные при настройке.")
        os.environ["PRO_SPEECH_WEIGHTS"] = str(weight_path)
    engine = Engine(calibrating=bool(args.fit))
    groups = defaultdict(lambda: defaultdict(Errors))
    latency, first, samples = [], [], []
    details = []
    for row in records:
        pcm = read_wav(row["path"].read_bytes())
        start = perf_counter()
        result = engine.recognize(pcm, lambda _: first.append(perf_counter() - start))
        latency.append(perf_counter() - start)
        if args.details:
            details.append({"файл": row["audio"], "эталон": row["reference"], "ответ": result["text"],
                            "ошибки": edits(words(row["reference"]), words(result["text"])).report(),
                            "монофоны": result["monophones"], "выравнивание": result.get("alignment", [])})
        for name, field in (("компонент", "text"), ("MBR", "mbr"), ("Vosk", "vosk"), ("Whisper", "whisper")):
            count = edits(words(row["reference"]), words(result.get(field, "")))
            groups["все"][name] += count
            groups["группа · " + row.get("severity", "не указана")][name] += count
        if args.fit:
            samples.append((row, result, reference_phones(row, engine)))
    if args.fit:
        weights = fit(samples)
        errors = dict.fromkeys(("mbr", "vosk", "whisper"), 0)
        for record, result, _ in samples:
            rows = result["rows"]
            consensus = rows[mbr(rows, posterior(rows, weights))]["text"] if rows else ""
            for mode in errors:
                text = result.get(mode) if mode != "mbr" else consensus
                errors[mode] += edits(words(record["reference"]), words(text or consensus)).total
        config = {"weights": weights, "decision": min(errors, key=errors.get), "speakers": sorted(keys),
                  "development_errors": errors, "development_words": groups["все"]["компонент"].n}
        args.fit.write_text(json.dumps(config, indent=2), "utf-8")
    def timing(values):
        return dict(zip(("p50", "p95"), np.percentile(values, (50, 95)).round(3))) if values else {}
    report = {"записей": len(records), "дикторов": len(keys),
              "метрики": {k: {n: c.report() for n, c in v.items()} for k, v in groups.items()},
              "секунд_до_черновика": timing(first), "записей_с_черновиком": len(first),
              "секунд_до_ответа": timing(latency)}
    if args.details:
        args.details.write_text(json.dumps(details, ensure_ascii=False, indent=2), "utf-8")
    print(json.dumps(report, indent=2, ensure_ascii=False))


if __name__ == "__main__":
    main()
