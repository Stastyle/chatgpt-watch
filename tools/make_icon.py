"""Generate every icon asset of ChatGPT Watch from one drawing (Pillow only).

Run from the repository root:

    python -I tools/make_icon.py

Writes:
  app/src/main/res/mipmap-<dpi>/ic_launcher_foreground.png       adaptive foreground (108 dp canvas)
  app/src/main/res/mipmap-<dpi>/ic_launcher_stop_foreground.png  same, "stop" glyph
  app/src/main/res/mipmap-<dpi>/ic_launcher.png                  legacy round icon (48 dp)
  app/src/main/res/mipmap-<dpi>/ic_launcher_stop.png
  docs/logo.png, docs/logo-stop.png                               1024 px, for README and releases
"""

from __future__ import annotations

from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
DOCS = ROOT / "docs"

SS = 4  # supersampling factor for anti-aliased edges

NAVY = (14, 27, 42, 255)  # must match @color/ic_launcher_background
RING = (255, 255, 255, 22)
MINT = (47, 212, 164, 255)
CORAL = (255, 122, 107, 255)
TRANSPARENT = (0, 0, 0, 0)

DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
ADAPTIVE_DP = 108
LEGACY_DP = 48


def draw_mic(draw: ImageDraw.ImageDraw, cx: float, cy: float, size: float, color) -> None:
    """A microphone in a square box of `size` px centred on (cx, cy)."""

    def x(u: float) -> float:
        return cx + (u - 0.5) * size

    def y(v: float) -> float:
        return cy + (v - 0.5) * size

    stroke = max(2, int(size * 0.075))
    capsule_w = x(0.67) - x(0.33)
    draw.rounded_rectangle([x(0.33), y(0.04), x(0.67), y(0.58)], radius=capsule_w / 2, fill=color)
    draw.arc([x(0.19), y(0.22), x(0.81), y(0.76)], start=0, end=180, fill=color, width=stroke)
    draw.rounded_rectangle([x(0.5) - stroke / 2, y(0.72), x(0.5) + stroke / 2, y(0.90)], radius=stroke / 2, fill=color)
    draw.rounded_rectangle([x(0.34), y(0.89) - stroke / 2, x(0.66), y(0.89) + stroke / 2], radius=stroke / 2, fill=color)


def draw_stop(draw: ImageDraw.ImageDraw, cx: float, cy: float, size: float, color) -> None:
    """A rounded square (the universal "stop") in a box of `size` px centred on (cx, cy)."""
    half = size * 0.30
    draw.rounded_rectangle([cx - half, cy - half, cx + half, cy + half], radius=size * 0.12, fill=color)


GLYPHS = {"": (draw_mic, MINT), "_stop": (draw_stop, CORAL)}


def render(px: int, glyph_ratio: float, background: bool, glyph, color) -> Image.Image:
    big = px * SS
    img = Image.new("RGBA", (big, big), TRANSPARENT)
    draw = ImageDraw.Draw(img)
    if background:
        draw.ellipse([0, 0, big - 1, big - 1], fill=NAVY)
        inset = big * 0.06
        draw.ellipse([inset, inset, big - 1 - inset, big - 1 - inset], outline=RING, width=max(1, int(big * 0.012)))
    glyph(draw, big / 2, big / 2, big * glyph_ratio, color)
    return img.resize((px, px), Image.LANCZOS)


def main() -> None:
    for suffix, (glyph, color) in GLYPHS.items():
        for dpi, scale in DENSITIES.items():
            out = RES / f"mipmap-{dpi}"
            out.mkdir(parents=True, exist_ok=True)
            render(int(ADAPTIVE_DP * scale), 0.40, False, glyph, color).save(out / f"ic_launcher{suffix}_foreground.png")
            render(int(LEGACY_DP * scale), 0.56, True, glyph, color).save(out / f"ic_launcher{suffix}.png")
        DOCS.mkdir(parents=True, exist_ok=True)
        render(1024, 0.56, True, glyph, color).save(DOCS / f"logo{suffix}.png")
    print("icons written under", RES, "and", DOCS)


if __name__ == "__main__":
    main()
