"""Получение моделей из первоисточников с проверкой SHA-256."""
import hashlib
from pathlib import Path
import shutil
from urllib.request import urlopen
from zipfile import ZipFile

BASE = Path(__file__).resolve().parent / "models"
WHISPER = "https://huggingface.co/Systran/faster-whisper-small/resolve/536b0662742c02347bc0e980a01041f333bce120/"


def download(url, target, expected):
    target.parent.mkdir(parents=True, exist_ok=True)
    def matches(path):
        with path.open("rb") as stream:
            return hashlib.file_digest(stream, "sha256").hexdigest() == expected.lower()
    if target.is_file() and matches(target):
        return
    print("Загрузка", target.name, flush=True)
    tmp = target.with_suffix(".part")
    try:
        with urlopen(url, timeout=120) as source, tmp.open("wb") as out:
            shutil.copyfileobj(source, out)
        if not matches(tmp):
            raise ValueError("Не совпала контрольная сумма файла " + target.name)
        tmp.replace(target)
    finally:
        tmp.unlink(missing_ok=True)


if __name__ == "__main__":
    for filename, url, digest in [
        ("vosk.zip", "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip",
         "961d5ff98a17f4aa6de69864d0aa71fa5bac682301d2b5d17a3f24c5c99a46d4"),
        ("voxforge.zip", "https://codeload.github.com/nsu-ai-team/voxforge_ru_sphinx/zip/refs/heads/master",
         "5babd6ee3d2e523ad36bfb97a0cbe3779911972245dc2c1465fa7888fb69cf29")]:
        archive = BASE / filename
        download(url, archive, digest)
        with ZipFile(archive) as model:
            model.extractall(BASE)
    for filename, digest in {
        "config.json":"b55496ac7940a7ae47d2c01eab40edfd8701feec1229d9cce3b40014383fb828",
        "model.bin":"3e305921506d8872816023e4c273e75d2419fb89b24da97b4fe7bce14170d671",
        "tokenizer.json":"fb7b63191e9bb045082c79fd742a3106a12c99513ab30df4a0d47fa6cb6fd0ab",
        "vocabulary.txt":"34ce3fe1c5041027b3f8d42912270993f986dbc4bb34cf27f951e34a1e453913"
    }.items():
        download(WHISPER + filename, BASE / "whisper-small" / filename, digest)
    print("Модели готовы.")
