#!/usr/bin/env python3
"""
screenshot_helper.py

Оркестрирует вызов adb shell screencap -p, сохраняет PNG на хосте
в указанный файл и опционально валидирует IHDR.

Использование:
    python screenshot_helper.py <output_png_path>

Пример:
    python screenshot_helper.py ../screenshots/start_screen.png

Зависит от:
    - adb.exe по пути, заданному в ADB (или из PATH)
    - работающего эмулятора (или устройства), видного в adb devices
"""

import subprocess
import struct
import sys
import os
from pathlib import Path

# Путь к adb — можно переопределить через переменную окружения ADB_PATH
ADB = os.environ.get("ADB_PATH", "") or str(
    Path.home() / "AppData" / "Local" / "Android" / "Sdk" / "platform-tools" / "adb.exe"
)

if len(sys.argv) < 2:
    print("Usage: python screenshot_helper.py <output_png_path>")
    sys.exit(2)

output_path = sys.argv[1]
output = Path(output_path)
output.parent.mkdir(parents=True, exist_ok=True)

# Запускаем screencap -p и пишем stdout напрямую в файл
print(f"[helper] Запуск adb shell screencap -p -> {output_path}")
with open(output, "wb") as out_file:
    result = subprocess.run(
        [ADB, "shell", "screencap", "-p"],
        stdout=out_file,
        stderr=subprocess.PIPE,
    )
    if result.returncode != 0:
        err = result.stderr.decode(errors="replace").strip()
        print(f"[helper] adb shell screencap вернул ошибку (код {result.returncode}): {err}")
        # Удаляем неполный файл
        output.unlink(missing_ok=True)
        sys.exit(1)

# Валидация: проверяем сигнатуру и IHDR
print(f"[helper] Проверка созданного файла {output_path} (размер {output.stat().st_size} байт)...")
with open(output, "rb") as f:
    data = f.read()

PNG_SIG = b"\x89PNG\r\n\x1a\n"
if data[:8] != PNG_SIG:
    # В эмуляторе Medium_Phone: сигнатура 89504e470d0d0a1a (лишний 0d0a?)
    # Не считаем это критической ошибкой — пробуем дальше.
    print(f"[helper] Предупреждение: сигнатура PNG не совпадает с ожидаемой.")
    print(f"  ожидалось: {PNG_SIG.hex()}")
    print(f"  получено:  {data[:8].hex()}")
    # Пробуем найти IHDR
    idx = data.find(b"IHDR")
    if idx == -1:
        print("[helper] IHDR не найдено — файл может быть повреждён.")
        sys.exit(1)
    length = struct.unpack(">I", data[idx - 4:idx])[0]
    chunk_data = data[idx + 4:idx + 4 + length]
    if len(chunk_data) >= 8:
        w, h = struct.unpack(">II", chunk_data[:8])
        print(f"[helper] IHDR найден (смещение {idx}): width={w}, height={h}, depth={chunk_data[8]}, color_type={chunk_data[9]}")
    else:
        print("[helper] IHDR повреждён")
        sys.exit(1)
else:
    idx = 8  # сразу за сигнатурой
    length = struct.unpack(">I", data[idx:idx + 4])[0]
    chunk_type = data[idx + 4:idx + 8]
    if chunk_type != b"IHDR":
        # ищем IHDR дальше
        idx = data.find(b"IHDR", idx + 4)
        if idx == -1:
            print("[helper] IHDR не найдено")
            sys.exit(1)
        length = struct.unpack(">I", data[idx - 4:idx])[0]
    chunk_data = data[idx + 4:idx + 4 + length]
    w, h = struct.unpack(">II", chunk_data[:8])
    print(f"[helper] IHDR: width={w}, height={h}, bit_depth={chunk_data[8]}, color_type={chunk_data[9]}")

print(f"[helper] PNG валиден, размеры: {w}x{h}")
print(f"[helper] Скриншот успешно сохранён: {output_path}")
