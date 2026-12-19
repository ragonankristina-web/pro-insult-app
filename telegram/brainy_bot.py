"""Личный мост между готовыми файлами Брэйни и типами сообщений Telegram."""
import getpass
import json
import re
import secrets
import time
import urllib.error
import urllib.parse
import urllib.request

MAX_BYTES = 20_000_000


class Telegram:
    def __init__(self, token):
        self.api = "https://api.telegram.org/bot" + token + "/"
        self.files = "https://api.telegram.org/file/bot" + token + "/"

    def call(self, method, fields, upload=None):
        headers = {}
        if upload:
            name, filename, mime, content = upload
            boundary = secrets.token_hex(24)
            headers["Content-Type"] = "multipart/form-data; boundary=" + boundary
            parts = []
            for key, value in fields.items():
                parts.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n'.encode())
            parts.append((f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"; '
                          f'filename="{filename}"\r\nContent-Type: {mime}\r\n\r\n').encode())
            parts.extend([content, f"\r\n--{boundary}--\r\n".encode()])
            body = b"".join(parts)
        else:
            body = urllib.parse.urlencode(fields).encode()
        request = urllib.request.Request(self.api + method, data=body, headers=headers)
        with urllib.request.urlopen(request, timeout=60) as response:
            result = json.load(response)
        if not result.get("ok"):
            raise ValueError("Ошибка Telegram")
        return result["result"]

    def download(self, file_id):
        info = self.call("getFile", {"file_id": file_id})
        path = info["file_path"]
        if not re.fullmatch(r"[a-zA-Z0-9_./-]+", path) or ".." in path:
            raise ValueError("Некорректный путь")
        with urllib.request.urlopen(self.files + path, timeout=60) as response:
            data = response.read(MAX_BYTES + 1)
        if len(data) > MAX_BYTES or data[4:8] != b"ftyp":
            raise ValueError("Требуется исходный файл Брэйни")
        return data


def handle(api, message, owner):
    chat = message.get("chat", {})
    if not owner or chat.get("type") != "private" or chat.get("id") != owner or message.get("from", {}).get("id") != owner:
        return
    media = message.get("video") or message.get("audio") or message.get("document")
    if not media:
        return
    mime = media.get("mime_type", "")
    video = mime == "video/mp4"
    if not video and mime not in ("audio/mp4", "audio/x-m4a", "audio/m4a"):
        raise ValueError("Неизвестный формат")
    if media.get("file_size", 0) > MAX_BYTES:
        raise ValueError("Слишком большой файл")
    fields = {"chat_id": owner}
    if video:
        width, height = media.get("width", 480), media.get("height", 480)
        if width != height or width > 640 or media.get("duration", 0) > 60:
            raise ValueError("Нужен короткий квадратный ролик")
        fields["length"] = width
    # Telegram requires re-uploading the bytes when changing the media type.
    content = api.download(media["file_id"])
    if video:
        api.call("sendVideoNote", fields, ("video_note", "brainy.mp4", "video/mp4", content))
    else:
        api.call("sendVoice", fields, ("voice", "brainy.m4a", "audio/mp4", content))


def main():
    token = getpass.getpass("Токен отдельного бота из @BotFather (ввод скрыт) — ").strip()
    if not re.fullmatch(r"[0-9]+:[A-Za-z0-9_-]+", token):
        print("Проверьте токен.")
        return
    api = Telegram(token)
    bot = api.call("getMe", {})
    code = secrets.token_urlsafe(16)
    print("Откройте в Telegram @" + bot["username"] + " и отправьте ему команду")
    print("/start " + code)
    owner = None
    offset = 0
    while True:
        try:
            updates = api.call("getUpdates", {"offset": offset, "timeout": 25, "allowed_updates": '["message"]'})
        except urllib.error.HTTPError as error:
            if error.code in (401, 404, 409):
                print("Проверьте токен и убедитесь, что бот не используется другим приложением.")
                return
            time.sleep(5)
            continue
        except OSError:
            time.sleep(5)
            continue
        for update in updates:
            offset = update["update_id"] + 1
            message = update.get("message", {})
            chat = message.get("chat", {})
            if owner is None:
                if (chat.get("type") == "private" and chat.get("id") == message.get("from", {}).get("id")
                        and message.get("text") == "/start " + code):
                    owner = chat["id"]
                    print("Подключено. Отправьте готовый файл из Брэйни в этот чат. Для остановки нажмите Ctrl+C.")
                continue
            try:
                handle(api, message, owner)
            except (OSError, KeyError, ValueError):
                print("Не удалось обработать файл. Проверьте соединение и формат. Перед повтором загляните в чат.")


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        print("Бот остановлен.")
    except (OSError, KeyError, ValueError):
        print("Не удалось подключиться к Telegram. Проверьте сеть и токен.")
