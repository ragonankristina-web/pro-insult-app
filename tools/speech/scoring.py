"""Сравнение русских расшифровок и принятие решения по списку гипотез."""
from dataclasses import dataclass
import math
import re
import unicodedata


NUMBERS = {str(i): w for i, w in enumerate("ноль один два три четыре пять шесть семь восемь девять десять".split())}


def spoken_words(text):
    tokens = re.findall(r"[^\W_]+", unicodedata.normalize("NFC", text).casefold())
    return [NUMBERS.get(token, token) for token in tokens]


def words(text):
    return [token.replace("ё", "е") for token in spoken_words(text)]


@dataclass(frozen=True)
class Errors:
    sub: int = 0
    ins: int = 0
    delete: int = 0
    n: int = 0

    @property
    def total(self):
        return self.sub + self.ins + self.delete

    def __add__(self, other):
        return Errors(self.sub + other.sub, self.ins + other.ins,
                      self.delete + other.delete, self.n + other.n)

    def report(self):
        wer = 100 * self.total / self.n if self.n else None
        return {"замены": self.sub, "вставки": self.ins, "удаления": self.delete,
                "слов_в_эталоне": self.n, "WER": wer,
                "точность": 100 - wer if wer is not None else None}


def edits(reference, hypothesis):
    # Кортеж хранит стоимость пути и числа операций. Память O(длины гипотезы).
    row = [(j, 0, j, 0) for j in range(len(hypothesis) + 1)]
    for i, ref in enumerate(reference, 1):
        following = [(i, 0, 0, i)]
        for j, token in enumerate(hypothesis, 1):
            if ref == token:
                cell = row[j - 1]
            else:
                cost, s, a, d = row[j - 1]
                substitution = (cost + 1, s + 1, a, d)
                cost, s, a, d = following[-1]
                insertion = (cost + 1, s, a + 1, d)
                cost, s, a, d = row[j]
                deletion = (cost + 1, s, a, d + 1)
                cell = min((substitution, insertion, deletion), key=lambda x: x[0])
            following.append(cell)
        row = following
    return Errors(*row[-1][1:], len(reference))


def softmax(scores):
    peak = max(scores)
    weights = [math.exp(score - peak) for score in scores]
    return [weight / sum(weights) for weight in weights]


# Относительные веса лучевого поиска, сквозной модели, монофонов, трифонов и ЯМ.
DEFAULT = [1.0, 2.2, 0.7, 1.0, 1.15]


def posterior(rows, weights):
    return softmax([sum(x * w for x, w in zip(r["features"], weights, strict=True))
                    for r in rows])


def mbr(rows, probs):
    # Условный байесовский риск на конечном списке, функция потерь — WER.
    tokens = [words(r["text"]) for r in rows]
    risks = [sum(p * edits(ref, candidate).total / max(1, len(ref))
                 for p, ref in zip(probs, tokens)) for candidate in tokens]
    return min(range(len(rows)), key=lambda i: (risks[i], -probs[i]))


def log_relative_likelihood(log_posterior, log_prior):
    """log p(X|W) с точностью до общей для текущей записи log p(X)."""
    return log_posterior - log_prior
