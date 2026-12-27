"""Генератор легаси-растров mipmap-* для иконки (API < 26).

Источник формы: tools/ic_launcher.svg (и vector-версии в res/drawable/).
Внимание: .svg нельзя держать в res/ — aapt не соберёт проект.
Запуск: python tools/generate_launcher_icons.py
"""
from pathlib import Path

from PIL import Image, ImageDraw

RES = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "res"

ROSE_TOP = (217, 126, 149)   # #D97E95
ROSE_BOTTOM = (185, 90, 116) # #B85A74
CHECK = (255, 255, 255, 255)
# Галочка в системе координат 108x108 (как в vector drawable).
CHECK_POINTS = ((37.0, 55.0), (48.5, 67.0), (72.0, 42.5))
CHECK_STROKE = 9.5

SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
SUPERSAMPLE = 4


def _gradient(size: int) -> Image.Image:
    small = Image.new("RGB", (2, 2))
    small.putpixel((0, 0), ROSE_TOP)
    small.putpixel((1, 0), ROSE_TOP)
    small.putpixel((0, 1), ROSE_BOTTOM)
    small.putpixel((1, 1), ROSE_BOTTOM)
    return small.resize((size, size), Image.BILINEAR).convert("RGBA")


def build_icon(size: int, round_icon: bool) -> Image.Image:
    s = size * SUPERSAMPLE
    mask = Image.new("L", (s, s), 0)
    draw = ImageDraw.Draw(mask)
    if round_icon:
        draw.ellipse((0, 0, s - 1, s - 1), fill=255)
    else:
        draw.rounded_rectangle((0, 0, s - 1, s - 1), radius=round(s * 113 / 512), fill=255)

    icon = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    icon.paste(_gradient(s), (0, 0), mask)

    draw = ImageDraw.Draw(icon)
    width = round(s * CHECK_STROKE / 108)
    points = [(x * s / 108, y * s / 108) for x, y in CHECK_POINTS]
    draw.line(points, fill=CHECK, width=width, joint="curve")
    radius = width / 2
    for x, y in (points[0], points[-1]):
        draw.ellipse((x - radius, y - radius, x + radius, y + radius), fill=CHECK)

    return icon.resize((size, size), Image.LANCZOS)


def main() -> None:
    for density, size in SIZES.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        for name, round_icon in (("ic_launcher", False), ("ic_launcher_round", True)):
            build_icon(size, round_icon).save(folder / f"{name}.png")
            stale = folder / f"{name}.webp"
            if stale.exists():
                stale.unlink()
        print(f"{density}: {size}x{size} -> {folder}")


if __name__ == "__main__":
    main()
