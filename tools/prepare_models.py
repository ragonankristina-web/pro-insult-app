"""Подготовить локальные модели до сборки APK. Требуется Python 3.9+."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
import struct
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "app/src/main/assets/neural"
W = "https://huggingface.co/onnx-community/whisper-base/resolve/27a07b4b52b3a4c5886134bb4320e93e1a4bbc7c/"
G = "https://huggingface.co/istupakov/gigaam-v3-onnx/resolve/7f6d12bba540bd0b3bb1c198ad18d7e5b0f043c2/"
FILES = {
    "gigactc.onnx": (G+"v3_ctc.int8.onnx", "CEB61454E2E1A2DEC5872CBAC1DE0FE0A4271D1148F6B26B5BDA53FF30A12ACD"),
    "encoder.onnx": (W+"onnx/encoder_model_quantized.onnx", "5862993336BF33ACD23736071AAE2B32261D3B1B2F37780194460D4EF974DD46"),
    "merged.onnx": (W+"onnx/decoder_model_merged_quantized.onnx", "FA3EF9902734CE5AE6F9EF2BDB2BA9A6C4B5785B09F4F420CE036573DC9D090B"),
    "vocab.json": (W+"vocab.json", "50D6A919F0A0601D56A04EB583C780D18553AA388254BA3158EB6A00F13E2C1A"),
    "generation.json": (W+"generation_config.json", "61070CF8DE25B1E9256E8E102DED49D8D24A8369ED36EF84FDF21549E68125A0"),
}

def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1048576), b""):
            h.update(chunk)
    return h.hexdigest().upper()

def prepare(cache):
    cache.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    for name, (url, sha) in FILES.items():
        p = cache / name
        if not p.exists() or digest(p) != sha:
            tmp = p.with_suffix(".part")
            with urllib.request.urlopen(url, timeout=120) as src, tmp.open("wb") as dst:
                shutil.copyfileobj(src, dst)
            if digest(tmp) != sha:
                raise ValueError("Неверная контрольная сумма " + name)
            tmp.replace(p)
        if name.endswith(".onnx") and (not (OUT/name).exists() or digest(OUT/name)!=sha):
            shutil.copyfile(p, OUT / name)
    direct = [*range(33,127), *range(161,173), *range(174,256)]
    rev = {i:i for i in direct}
    rev.update({256+i:b for i,b in enumerate(x for x in range(256) if x not in direct)})
    tokens = json.loads((cache/"vocab.json").read_text("utf8"))
    banned = json.loads((cache/"generation.json").read_text("utf8"))["suppress_tokens"]
    vocab = {v:bytes(rev[ord(c)] for c in k) for k,v in tokens.items() if v<50257}
    with (OUT/"tokens.bin").open("wb") as dst:
        for i in range(50257):
            value = b"" if i in banned else vocab[i]
            dst.write(struct.pack(">H",len(value))+value)

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--cache",type=Path,default=ROOT/"build/models")
    prepare(parser.parse_args().cache)
