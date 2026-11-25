import io
import unittest
import wave

from engine import Engine, read_wav
from scoring import Errors, edits, log_relative_likelihood, mbr, words


class SpeechTests(unittest.TestCase):
    def test_edits(self):
        for ref, hyp, expected in [
            ("Ёлка, пять!", "ЕЛКА 5", Errors(0, 0, 0, 2)),
            ("я хочу пить", "я хочу петь", Errors(1, 0, 0, 3)),
            ("это дом", "это мой дом", Errors(0, 1, 0, 2)),
            ("я не хочу", "я хочу", Errors(0, 0, 1, 3)),
            ("", "да", Errors(0, 1, 0, 0)),
        ]:
            self.assertEqual(edits(words(ref), words(hyp)), expected)

    def test_unbounded_wer(self):
        self.assertEqual(edits(["да"], ["да", "да", "да"]).report()["точность"], -100)
        self.assertIsNone(edits([], ["да"]).report()["WER"])

    def test_bayes_and_risk(self):
        self.assertAlmostEqual(log_relative_likelihood(-1.2, -3.2), 2)
        rows = [{"text": t} for t in ["это мой дом", "это дом", "это ваш дом"]]
        self.assertEqual(mbr(rows, [0.35, 0.32, 0.33]), 1)

    def test_wav_and_silence(self):
        stream = io.BytesIO()
        with wave.open(stream, "wb") as w:
            w.setparams((1, 2, 16000, 0, "NONE", ""))
            w.writeframes(bytes(32000))
        pcm = read_wav(stream.getvalue())
        # При цифровой тишине нет обращения к декодерам.
        self.assertEqual(Engine.__new__(Engine).recognize(pcm)["text"], "")
        with self.assertRaises(ValueError):
            read_wav(stream.getvalue()[:-50])
        with self.assertRaises(ValueError):
            read_wav(b"")


if __name__ == "__main__":
    unittest.main()
