"""Локальное распознавание одной реплики. Эталон в декодер не передаётся."""
import io
import json
import math
import os
import wave
from pathlib import Path

import numpy as np
from faster_whisper import WhisperModel
from pocketsphinx import Config, Decoder, NGramModel
from vosk import KaldiRecognizer, Model, SetLogLevel

from scoring import DEFAULT, edits, log_relative_likelihood, mbr, posterior, softmax, spoken_words, words

ROOT = Path(__file__).resolve().parent
MODELS = ROOT / "models"
RATE = 16000
MAX_SECONDS = 60


def read_wav(data):
    try:
        with wave.open(io.BytesIO(data)) as f:
            if (f.getframerate(), f.getnchannels(), f.getsampwidth()) != (RATE, 1, 2):
                raise ValueError("Нужен монофонический WAV PCM, 16 кГц, 16 бит.")
            frames = f.getnframes()
            if not 0 < frames <= MAX_SECONDS * RATE:
                raise ValueError("Длительность записи должна быть от одного отсчёта до минуты.")
            pcm = f.readframes(frames)
            if len(pcm) != frames * 2:
                raise ValueError("Запись обрывается. Попробуйте ещё раз.")
            return pcm
    except (wave.Error, EOFError) as error:
        raise ValueError("Не удалось прочитать аудиозапись.") from error


def vosk_candidates(model, pcm):
    rec = KaldiRecognizer(model, RATE)
    rec.SetMaxAlternatives(5)
    beams = [("", 0.0)]

    def append(result):
        nonlocal beams
        options = json.loads(result).get("alternatives", [])
        choices = [(v["text"].strip(), float(v["confidence"])) for v in options if v.get("text", "").strip()]
        if choices:
            # Оценки Vosk на одном участке находятся в логарифмической шкале.
            combined = [((a + " " + b).strip(), x + y) for a, x in beams for b, y in choices]
            beams = sorted(combined, key=lambda v: -v[1])[:5]

    for start in range(0, len(pcm), 8000):
        if rec.AcceptWaveform(pcm[start:start + 8000]):
            append(rec.Result())
    append(rec.FinalResult())
    return [(s, v - beams[0][1]) for s, v in beams if s]


def decode(decoder, pcm):
    decoder.start_utt()
    try:
        decoder.process_raw(pcm, False, True)
    finally:
        decoder.end_utt()


class Phonetics:
    def __init__(self, directory):
        base = directory / "model_parameters"
        common = dict(lm=None, samprate=RATE, loglevel="ERROR")
        self.mono = Decoder(hmm=str(base / "voxforge_ru.ci_cont"), dict=None,
                            allphone_ci=True, **common)
        self.mono.add_allphone_file("phones", None)
        self.mono.activate_search("phones")
        self.tri = Decoder(hmm=str(base / "voxforge_ru.cd_cont_3000"),
                           dict=str(directory / "voxforge_ru.dic"), **common)
        self.lm = NGramModel(Config(), self.tri.logmath, str(directory / "voxforge_ru.lm.bin"))

    def prior(self, tokens):
        history = ["<s>"]
        total = 0.0
        for word in [*tokens, "</s>"]:
            # PocketSphinx принимает сначала текущее слово, затем историю справа налево.
            prob = self.lm.prob([word, *reversed(history[-2:])])
            total += max(-22.0, self.tri.logmath.log_to_ln(prob))
            history.append(word)
        return total

    def align(self, tokens, pcm):
        # Для неизвестного слова оставляем нейронную гипотезу доступной.
        if not tokens or any(not self.tri.lookup_word(w) for w in tokens):
            return None
        text = " ".join(tokens)
        self.tri.set_align_text(text)
        decode(self.tri, pcm)
        hyp = self.tri.hyp()
        if not hyp or hyp.hypstr.strip() != text:
            return None
        try:
            self.tri.set_alignment()
            decode(self.tri, pcm)
            alignment = self.tri.get_alignment()
            if alignment is None:
                return None
            output = []
            sequence = []
            total = 0
            for word in alignment:
                phones = []
                for phone in word:
                    total += phone.score
                    phones.append({"звук": phone.name, "начало_мс": 10 * phone.start,
                                   "длительность_мс": 10 * phone.duration,
                                   "состояния": [{"начало_мс": 10 * s.start,
                                                  "длительность_мс": 10 * s.duration} for s in phone]})
                sequence.extend(phones)
                if word.name not in {"<sil>", "<s>", "</s>"}:
                    output.append({"слово": word.name, "звуки": phones})
            for i, phone in enumerate(sequence):
                left = sequence[i - 1]["звук"] if i else "SIL"
                right = sequence[i + 1]["звук"] if i + 1 < len(sequence) else "SIL"
                phone["трифон"] = [left, phone["звук"], right]
            return total / max(1, len(pcm) / 320), output
        except RuntimeError:
            return None

    def compare(self, pcm, rows):
        decode(self.mono, pcm)
        observed = [s.word for s in (self.mono.seg() or []) if s.word != "SIL"]
        for row in rows:
            tokens = row["text"].lower().split()
            aligned = self.align(tokens, pcm)
            row["alignment"] = aligned[1] if aligned else []
            row["phones"] = [p["звук"] for w in row["alignment"] for p in w["звуки"]]
            phones = row["phones"]
            row["mono"] = -edits(observed, phones).total / max(1, len(observed)) if phones else None
            row["tri"] = aligned[0] if aligned else None
            row["prior"] = self.prior(tokens)
        # Пропуск в словаре даёт нейтральную поправку. Разности ограничены
        # из-за разных шкал двух декодеров и приближённого N-best апостериора.
        priors = softmax([0.15 * r["prior"] for r in rows])
        # Приближение P(W|X) из лучевых оценок на объединённом N-best.
        # Внутренний prior сети заменяет русская n-граммная ЯМ.
        beam_posterior = softmax([r["features"][0] for r in rows])
        for row, p, prior in zip(rows, beam_posterior, priors):
            row["features"][0] = log_relative_likelihood(math.log(p), math.log(prior))
        for feature, scale in [("mono", 3.0), ("tri", 0.25)]:
            values = [r[feature] for r in rows if r[feature] is not None]
            center = sum(values) / len(values) if values else 0.0
            acoustics = [max(-5.0, min(5.0, scale * (r[feature] - center)))
                         if r[feature] is not None else 0.0 for r in rows]
            for row, value in zip(rows, acoustics):
                row["features"].append(value)
        for row, prior in zip(rows, priors):
            row["features"].append(math.log(prior))
        return observed


class Engine:
    def __init__(self, *, calibrating=False):
        SetLogLevel(-1)
        models = Path(os.path.relpath(MODELS))
        self.vosk = Model(str(Path(os.environ.get("PRO_VOSK_MODEL", models / "vosk-model-small-ru-0.22"))))
        self.whisper = WhisperModel(str(os.environ.get("PRO_WHISPER_MODEL", models / "whisper-small")),
                                    device="cpu", compute_type="int8", cpu_threads=4,
                                    local_files_only=True)
        self.phones = Phonetics(models / "voxforge_ru_sphinx-master")
        self.weights = DEFAULT
        self.decision = "mbr"
        profile = Path(os.environ.get("PRO_SPEECH_WEIGHTS", ROOT / "weights-synthetic.json"))
        if not calibrating:
            config = json.loads(profile.read_text("utf-8"))
            self.weights = config["weights"]
            self.decision = config["decision"]
            if self.decision not in ("vosk", "whisper", "mbr"):
                raise ValueError("Неизвестный режим выбора ответа.")
            if len(self.weights) != len(DEFAULT) or not all(math.isfinite(w) for w in self.weights):
                raise ValueError("Неверный файл весов декодера.")

    def recognize(self, pcm, partial=lambda text: None):
        audio = np.frombuffer(pcm, dtype="<i2").astype(np.float32) / 32768
        if not len(audio) or np.max(np.abs(audio)) < 0.0005:
            return {"text": "", "rows": [], "monophones": []}
        beam = vosk_candidates(self.vosk, pcm)
        if beam:
            partial(beam[0][0])
        segments, _ = self.whisper.transcribe(audio, language="ru", beam_size=5, temperature=0,
                                              condition_on_previous_text=False, vad_filter=False)
        segments = [s for s in segments if s.no_speech_prob < 0.65 and s.avg_logprob > -1.2]
        whisper = " ".join(s.text.strip() for s in segments)
        def key(t):
            return " ".join(words(t))
        def spoken(t):
            return " ".join(spoken_words(t))
        entries = {}
        for text, score in beam:
            entries.setdefault(key(text), {"text": spoken(text), "features": [max(-4, score / 3), 0]})
        if key(whisper):
            row = entries.setdefault(key(whisper), {"text": spoken(whisper), "features": [-1.5, 0]})
            row["features"][1] = math.exp(sum(s.avg_logprob for s in segments) / len(segments))
        rows = list(entries.values())
        if not rows:
            return {"text": "", "rows": [], "monophones": []}
        observed = self.phones.compare(pcm, rows)
        probabilities = posterior(rows, self.weights)
        winner = mbr(rows, probabilities)
        consensus = rows[winner]["text"]
        preferred = {"vosk": beam[0][0] if beam else "", "whisper": whisper, "mbr": consensus}[self.decision]
        winner = next((i for i, row in enumerate(rows) if key(row["text"]) == key(preferred)), winner)
        return {"text": rows[winner]["text"], "mbr": consensus, "rows": rows, "monophones": observed,
                "vosk": beam[0][0] if beam else "", "whisper": whisper.strip(),
                "alignment": rows[winner]["alignment"]}
