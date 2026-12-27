#!/usr/bin/env bash
# verify_screenshot.sh — быстрая проверка PNG-скриншота:
#  - валидный заголовок PNG (8-байтовый сигнатур)
#  - чтение IHDR (ширина/высота, бит/цвет) через Python или вручную
#  - (опционально) вызов identify/ImageMagick или pngcheck, если доступны
set -euo pipefail

FILE="${1:-}"
if [ -z "$FILE" ]; then
    echo "Использование: $0 <png-file>"
    exit 2
fi

if [ ! -f "$FILE" ]; then
    echo "[ERR] Файл не найден: $FILE"
    exit 1
fi

echo "[verify] Файл: $FILE"
echo "[verify] Размер на диске: $(stat -c%s "$FILE" 2>/dev/null || stat -f%z "$FILE") байт"

# 1) Сигнатура PNG
sig=$(head -c 8 "$FILE" | xxd -p -c 8 | head -n 1 | tr -d ' ')
if [ "$sig" != "89504e470d0a1a0a" ]; then
    echo "[ERR] Некорректная сигнатура PNG (ожидается 89504e470d0a1a0a, получено $sig)."
    exit 1
fi
echo "[verify] Сигнатура PNG OK."

# 2) Попытка прочитать IHDR через Python (встроенный zlib + struct)
if command -v python3 &>/dev/null; then
    PYTHON=python3
elif command -v python &>/dev/null; then
    PYTHON=python
else
    PYTHON=""
fi

if [ -n "$PYTHON" ]; then
    echo "[verify] Попытка прочитать IHDR через $PYTHON..."
    "$PYTHON" - <<'PY' "$FILE"
import sys, struct

fn = sys.argv[1]
with open(fn, 'rb') as f:
    # пропустить 8-байтовую сигнатуру
    sig = f.read(8)
    if sig != b'\x89PNG\r\n\x1a\n':
        print("BAD SIG")
        sys.exit(2)

    # читаем первые несколько chunk'ов до IHDR
    while True:
        length_bytes = f.read(4)
        if len(length_bytes) < 4:
            print("EOF при чтении length")
            sys.exit(1)
        length = struct.unpack(">I", length_bytes)[0]
        chunk_type = f.read(4)
        if len(chunk_type) < 4:
            print("EOF при чтении type")
            sys.exit(1)
        if chunk_type == b'IHDR':
            data = f.read(length)
            width, height = struct.unpack(">II", data[:8])
            bit_depth = data[8]
            color_type = data[9]
            print(f"IHDR: width={width}, height={height}, bit_depth={bit_depth}, color_type={color_type}")
            # color_type: 0=grayscale, 2=RGB, 3=indexed, 4=grayscale+alpha, 6=RGBA
            break
        # пропуск данных и CRC
        f.read(length)
        f.read(4)
    else:
        print("IHDR не найден")
        sys.exit(1)
PY
    if [ $? -eq 0 ]; then
        echo "[verify] IHDR прочитан успешно."
    fi
else
    echo "[verify] Python не найден — пропуск ручного анализа IHDR."
fi

# 3) Если есть pngcheck — используем его для детальной верификации
if command -v pngcheck &>/dev/null; then
    echo "[verify] pngcheck:"
    pngcheck -v "$FILE" 2>&1 | head -n 20
elif command -v identify &>/dev/null; then
    echo "[verify] ImageMagick identify:"
    identify -verbose "$FILE" 2>/dev/null | head -n 20
else
    echo "[verify] pngcheck/identify не найдены — верификация по IHDR завершена."
fi

echo "[verify] Готово."
