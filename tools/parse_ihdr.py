import subprocess
import struct
import sys
import os

ADB = "C:\\Users\\yuryp\\AppData\\Local\\Android\\Sdk\\platform-tools\\adb.exe"
OUTPUT = "/tmp/parsed_screenshot.bin"

# Снимаем скриншот
with open(OUTPUT, "wb") as out:
    result = subprocess.run([ADB, "shell", "screencap", "-p"], stdout=out, stderr=subprocess.PIPE)
    if result.returncode != 0:
        print("adb screencap вернул ошибку:", result.stderr.decode())
        sys.exit(1)

print("Скриншот сохранён в", OUTPUT, "размер:", os.path.getsize(OUTPUT), "байт")

# Парсим IHDR
with open(OUTPUT, "rb") as f:
    data = f.read()

print("Длина файла:", len(data))
print("Первые 30 байт:", data[:30].hex())

# Ищем IHDR
idx = data.find(b'IHDR')
if idx == -1:
    print("IHDR не найдено")
    sys.exit(1)

print("IHDR найдено в позиции:", idx)
length_bytes = data[idx - 4:idx]
print("length bytes:", length_bytes.hex())
length = struct.unpack(">I", length_bytes)[0]
print("length:", length)

chunk_data = data[idx + 4: idx + 4 + length]
print("chunk_data длина:", len(chunk_data), "ожидалось:", length)
if len(chunk_data) >= 8:
    width, height = struct.unpack(">II", chunk_data[:8])
    print(f"Width: {width}, Height: {height}, bit_depth: {chunk_data[8]}, color_type: {chunk_data[9]}")
else:
    print("Недостаточно данных в IHDR")
