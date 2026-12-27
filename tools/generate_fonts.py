#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Генерирует статические инстансы шрифтов для app/src/main/res/font.

Вход: вариативные TTF из Google Fonts в tools/fonts/:
    PlayfairDisplay-VF.ttf  (оси: wght 400..900)
    NunitoSans-VF.ttf       (оси: wght 200..1000, wdth 75..125, opsz 6..12, YTLC 440..540)

Выход: app/src/main/res/font/*.ttf — только статические файлы, потому что
minSdk 24 (вариативные шрифты в res/font поддерживаются с API 26).

Запуск:
    python tools/generate_fonts.py

Требуется fonttools: pip install fonttools
"""

from pathlib import Path

from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

TOOLS_DIR = Path(__file__).resolve().parent
FONTS_DIR = TOOLS_DIR / "fonts"
OUT_DIR = TOOLS_DIR.parent / "app" / "src" / "main" / "res" / "font"

# (исходный VF, имя выходного файла, лок осей)
# Имена файлов — только [a-z0-9_], это ограничение имён ресурсов Android.
JOBS = [
    ("PlayfairDisplay-VF.ttf", "playfair_display_regular", {"wght": 400}),
    ("NunitoSans-VF.ttf", "nunito_sans_regular", {"wght": 400, "wdth": 100, "opsz": 12, "YTLC": 500}),
    ("NunitoSans-VF.ttf", "nunito_sans_medium", {"wght": 500, "wdth": 100, "opsz": 12, "YTLC": 500}),
    ("NunitoSans-VF.ttf", "nunito_sans_semibold", {"wght": 600, "wdth": 100, "opsz": 12, "YTLC": 500}),
    ("NunitoSans-VF.ttf", "nunito_sans_bold", {"wght": 700, "wdth": 100, "opsz": 12, "YTLC": 500}),
]


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)

    for src_name, out_name, loc in JOBS:
        src = FONTS_DIR / src_name
        if not src.exists():
            raise SystemExit(
                f"Не найден {src}. Скачай вариативные шрифты (см. docstring)."
            )

        font = TTFont(str(src))
        instancer.instantiateVariableFont(
            font, loc, inplace=True, updateFontNames=True
        )
        out = OUT_DIR / f"{out_name}.ttf"
        font.save(str(out))
        font.close()
        print(f"{src_name} {loc} -> res/font/{out_name}.ttf")

    print("Готово.")


if __name__ == "__main__":
    main()
