import unittest
from unittest.mock import Mock

from brainy_bot import handle


class RoutingTest(unittest.TestCase):
    def setUp(self):
        self.api = Mock()
        self.api.download.return_value = b"example"
        self.message = {"chat": {"type": "private", "id": 71}, "from": {"id": 71}}

    def test_round_video(self):
        self.message["video"] = {"file_id": "vid", "mime_type": "video/mp4", "width": 480, "height": 480, "duration": 12}
        handle(self.api, self.message, 71)
        self.api.call.assert_called_once_with("sendVideoNote", {"chat_id": 71, "length": 480},
                                              ("video_note", "brainy.mp4", "video/mp4", b"example"))

    def test_voice_from_document(self):
        self.message["document"] = {"file_id": "snd", "mime_type": "audio/mp4"}
        handle(self.api, self.message, 71)
        self.api.call.assert_called_once_with("sendVoice", {"chat_id": 71},
                                              ("voice", "brainy.m4a", "audio/mp4", b"example"))

    def test_ignore_unpaired_chat(self):
        self.message["video"] = {"file_id": "vid", "mime_type": "video/mp4"}
        handle(self.api, self.message, 72)
        self.message["chat"]["type"] = "group"
        handle(self.api, self.message, 71)
        self.api.download.assert_not_called()
        self.api.call.assert_not_called()

    def test_incompatible_media(self):
        for values in ({"width": 720}, {"duration": 61}, {"file_size": 30_000_000}):
            self.message["video"] = {"file_id": "vid", "mime_type": "video/mp4", **values}
            with self.assertRaises(ValueError):
                handle(self.api, self.message, 71)
        self.api.download.assert_not_called()


if __name__ == "__main__":
    unittest.main()
