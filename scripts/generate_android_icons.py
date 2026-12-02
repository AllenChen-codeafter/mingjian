#!/usr/bin/env python3
"""Generate Android launcher artwork from the supplied 鸣涧潮生 M logo."""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "android/app/src/main/res"
BRANDING = ROOT / "docs/branding"
SOURCE = BRANDING / "chaosheng-logo/M图标-透明.png"
ADAPTIVE_CANVAS_SIZE = 432
ADAPTIVE_INNER_SIZE = 304
LEGACY_CONTENT_SCALE = 0.88
TILE_SIZE = 1024
MARK_WIDTH_RATIO = 0.76


def rounded_mask(size, radius_ratio=0.20, circle=False):
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    box = (0, 0, size - 1, size - 1)
    if circle:
        draw.ellipse(box, fill=255)
    else:
        draw.rounded_rectangle(box, radius=size * radius_ratio, fill=255)
    return mask


def legacy_icon(tile, size, circle=False):
    """Centre the masked tile with a transparent launcher-safe margin."""
    content_size = max(1, round(size * LEGACY_CONTENT_SCALE))
    content = tile.resize((content_size, content_size), Image.Resampling.LANCZOS)
    content.putalpha(rounded_mask(content_size, circle=circle))
    icon = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    inset = (size - content_size) // 2
    icon.alpha_composite(content, (inset, inset))
    return icon


def main():
    source = Image.open(SOURCE).convert("RGBA")
    bbox = source.getchannel("A").getbbox()
    if not bbox:
        raise ValueError("Logo source has no visible pixels")
    mark = source.crop(bbox)
    mark_width = round(TILE_SIZE * MARK_WIDTH_RATIO)
    mark_height = round(mark.height * mark_width / mark.width)
    mark = mark.resize((mark_width, mark_height), Image.Resampling.LANCZOS)
    tile = Image.new("RGBA", (TILE_SIZE, TILE_SIZE), (13, 15, 15, 255))
    tile.alpha_composite(mark, ((TILE_SIZE - mark_width) // 2, (TILE_SIZE - mark_height) // 2))

    # Store artwork uses the same composition as the launcher, without a presentation margin.
    tile.resize((512, 512), Image.Resampling.LANCZOS).save(
        BRANDING / "mingjian-icon-512.png", optimize=True,
    )

    # Adaptive foreground keeps the M within the central safe zone. The complete
    # source tile is reduced from 360 to 304 px, so the M itself is smaller too.
    foreground = Image.new(
        "RGBA", (ADAPTIVE_CANVAS_SIZE, ADAPTIVE_CANVAS_SIZE), (0, 0, 0, 0),
    )
    inner = tile.resize(
        (ADAPTIVE_INNER_SIZE, ADAPTIVE_INNER_SIZE), Image.Resampling.LANCZOS,
    )
    inner.putalpha(rounded_mask(ADAPTIVE_INNER_SIZE))
    foreground_inset = (ADAPTIVE_CANVAS_SIZE - ADAPTIVE_INNER_SIZE) // 2
    foreground.alpha_composite(inner, (foreground_inset, foreground_inset))
    nodpi = RES / "drawable-nodpi"
    nodpi.mkdir(parents=True, exist_ok=True)
    foreground.save(nodpi / "ic_launcher_foreground.png", optimize=True)

    # Android 13 themed icon: a single-color M, without the black tile.
    mono = Image.new(
        "RGBA", (ADAPTIVE_CANVAS_SIZE, ADAPTIVE_CANVAS_SIZE), (0, 0, 0, 0),
    )
    mono_inner = Image.new(
        "RGBA", (ADAPTIVE_INNER_SIZE, ADAPTIVE_INNER_SIZE), (255, 255, 255, 0),
    )
    pixels = []
    shape = rounded_mask(ADAPTIVE_INNER_SIZE)
    for index, pixel in enumerate(inner.getdata()):
        brightness = max(pixel[:3])
        alpha = 0 if brightness < 45 else min(255, (brightness - 35) * 2)
        alpha = alpha * shape.getdata()[index] // 255
        pixels.append((255, 255, 255, alpha))
    mono_inner.putdata(pixels)
    mono.alpha_composite(mono_inner, (foreground_inset, foreground_inset))
    mono.save(nodpi / "ic_launcher_monochrome.png", optimize=True)

    densities = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for density, size in densities.items():
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        legacy_icon(tile, size).save(folder / "ic_launcher.png", optimize=True)
        legacy_icon(tile, size, circle=True).save(
            folder / "ic_launcher_round.png", optimize=True,
        )
        foreground.resize((size, size), Image.Resampling.LANCZOS).save(
            folder / "ic_launcher_foreground.png", optimize=True,
        )
    print("Generated Android icons from docs/branding/chaosheng-logo/M图标-透明.png")


if __name__ == "__main__":
    main()
