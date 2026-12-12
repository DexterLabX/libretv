#!/usr/bin/env python3
"""Generate LibreTV Android icon, banner, store, and preview assets."""

from pathlib import Path

from PIL import Image, ImageDraw, ImageFont


ROOT = Path(__file__).resolve().parents[1]
BRANDING = ROOT / "branding"
RES = ROOT / "app/src/main/res"
BACKGROUND = (255, 255, 255, 255)
FOREGROUND_FRACTION = 0.56
DENSITIES = (
    ("mdpi", 108, 48),
    ("hdpi", 162, 72),
    ("xhdpi", 216, 96),
    ("xxhdpi", 324, 144),
    ("xxxhdpi", 432, 192),
)


def load_source(name: str, min_width: int) -> Image.Image:
    path = BRANDING / name
    if not path.is_file():
        raise FileNotFoundError(f"Required branding source is missing: {path}")
    image = Image.open(path)
    if image.mode != "RGBA":
        raise ValueError(f"{path} must be RGBA, got {image.mode}")
    if image.width < min_width:
        raise ValueError(f"{path} must be at least {min_width}px wide, got {image.width}px")
    if image.getchannel("A").getbbox() is None:
        raise ValueError(f"{path} has no visible pixels")
    return image


def visible_content(image: Image.Image) -> Image.Image:
    bounds = image.getchannel("A").getbbox()
    if bounds is None:
        raise ValueError("Branding image has no visible pixels")
    return image.crop(bounds)


def contain(image: Image.Image, width: int, height: int) -> Image.Image:
    image = visible_content(image)
    scale = min(width / image.width, height / image.height)
    size = (max(1, round(image.width * scale)), max(1, round(image.height * scale)))
    return image.resize(size, Image.Resampling.LANCZOS)


def wolf_layer(wolf: Image.Image, side: int) -> Image.Image:
    content = visible_content(wolf)
    max_side = max(1, round(side * FOREGROUND_FRACTION))
    fitted = contain(content, max_side, max_side)
    layer = Image.new("RGBA", (side, side), (0, 0, 0, 0))
    layer.alpha_composite(fitted, ((side - fitted.width) // 2, (side - fitted.height) // 2))
    return layer


def monochrome_layer(foreground: Image.Image, color: tuple[int, int, int]) -> Image.Image:
    layer = Image.new("RGBA", foreground.size, (*color, 0))
    layer.putalpha(foreground.getchannel("A"))
    return layer


def shape_mask(side: int, shape: str) -> Image.Image:
    scale = 4
    size = side * scale
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    if shape == "circle":
        draw.ellipse((0, 0, size - 1, size - 1), fill=255)
    elif shape == "squircle":
        draw.rounded_rectangle((0, 0, size - 1, size - 1), radius=round(size * 0.32), fill=255)
    elif shape == "rounded":
        draw.rounded_rectangle((0, 0, size - 1, size - 1), radius=round(size * 0.22), fill=255)
    elif shape == "teardrop":
        points = teardrop_points(size)
        draw.polygon(points, fill=255)
    else:
        raise ValueError(f"Unknown icon mask: {shape}")
    return mask.resize((side, side), Image.Resampling.LANCZOS)


def teardrop_points(size: int) -> list[tuple[int, int]]:
    def curve(p0, p1, p2, p3, count=48):
        points = []
        for index in range(count + 1):
            t = index / count
            u = 1 - t
            x = u**3 * p0[0] + 3 * u**2 * t * p1[0] + 3 * u * t**2 * p2[0] + t**3 * p3[0]
            y = u**3 * p0[1] + 3 * u**2 * t * p1[1] + 3 * u * t**2 * p2[1] + t**3 * p3[1]
            points.append((round(x * size), round(y * size)))
        return points

    segments = (
        ((0.50, 0.04), (0.76, 0.06), (0.96, 0.27), (0.96, 0.50)),
        ((0.96, 0.50), (0.96, 0.73), (0.73, 0.93), (0.50, 0.96)),
        ((0.50, 0.96), (0.27, 0.93), (0.04, 0.73), (0.04, 0.50)),
        ((0.04, 0.50), (0.04, 0.27), (0.24, 0.06), (0.50, 0.04)),
    )
    return [point for segment in segments for point in curve(*segment)]


def legacy_icon(wolf: Image.Image, side: int, shape: str = "rounded") -> Image.Image:
    icon = Image.new("RGBA", (side, side), BACKGROUND)
    icon.alpha_composite(wolf_layer(wolf, side))
    icon.putalpha(shape_mask(side, shape))
    return icon


def save_icon_resources(wolf: Image.Image) -> Image.Image:
    full_size_icon = legacy_icon(wolf, 512)
    for density, foreground_size, legacy_size in DENSITIES:
        folder = RES / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        foreground = wolf_layer(wolf, foreground_size)
        foreground.save(folder / "ic_launcher_foreground.png", optimize=True)
        monochrome_layer(foreground, (255, 255, 255)).save(
            folder / "ic_launcher_monochrome.png", optimize=True
        )
        legacy_icon(wolf, legacy_size).save(folder / "ic_launcher.png", optimize=True)
        legacy_icon(wolf, legacy_size, "circle").save(
            folder / "ic_launcher_round.png", optimize=True
        )
    for name in ("en-US", "pt-PT"):
        store_dir = ROOT / f"fastlane/metadata/android/{name}/images"
        store_dir.mkdir(parents=True, exist_ok=True)
        full_size_icon.save(store_dir / "icon.png", optimize=True)
    full_size_icon.save(RES / "drawable-nodpi/icon_preview_classic.png", optimize=True)
    return full_size_icon


def make_banner(wolf: Image.Image, wordmark: Image.Image, width: int, height: int) -> Image.Image:
    scale = width / 320
    margin = round(16 * scale)
    gap = round(16 * scale)
    wolf_height = round(110 * scale)
    wolf_image = contain(visible_content(wolf), wolf_height, wolf_height)
    wordmark_area_width = width - margin * 2 - wolf_image.width - gap
    wordmark_image = contain(
        wordmark,
        wordmark_area_width,
        height - margin * 2,
    )

    banner = Image.new("RGBA", (width, height), BACKGROUND)
    wolf_y = (height - wolf_image.height) // 2
    wordmark_x = margin + wolf_image.width + gap
    wordmark_y = (height - wordmark_image.height) // 2
    banner.alpha_composite(wolf_image, (margin, wolf_y))
    banner.alpha_composite(wordmark_image, (wordmark_x, wordmark_y))
    return banner


def preview_font(size: int) -> ImageFont.ImageFont:
    for path in (
        Path("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"),
        Path("/usr/share/fonts/truetype/liberation2/LiberationSans-Bold.ttf"),
    ):
        if path.is_file():
            return ImageFont.truetype(str(path), size)
    return ImageFont.load_default()


def build_contact_sheet(
    wolf: Image.Image,
    legacy: Image.Image,
    banner: Image.Image,
) -> None:
    sheet = Image.new("RGB", (1400, 1400), "#F1F4F8")
    draw = ImageDraw.Draw(sheet)
    title_font = preview_font(34)
    label_font = preview_font(22)
    draw.text((56, 32), "LibreTV icon and banner previews", fill="#0B2F55", font=title_font)

    masks = ("circle", "squircle", "rounded", "teardrop")
    for index, shape in enumerate(masks):
        x = 70 + index * 320
        y = 104
        card = Image.new("RGBA", (240, 240), "#0B2F55")
        icon = Image.new("RGBA", (240, 240), BACKGROUND)
        icon.alpha_composite(wolf_layer(wolf, 240))
        icon.putalpha(shape_mask(240, shape))
        card.alpha_composite(icon)
        sheet.paste(card.convert("RGB"), (x, y))
        label = "Rounded square" if shape == "rounded" else shape.title()
        draw.text((x, y + 252), label, fill="#0B2F55", font=label_font)

    mono_y = 414
    for x, background, tint, label in (
        (100, "#0B2F55", (255, 255, 255), "Monochrome on dark"),
        (730, "#FFFFFF", (11, 47, 85), "Monochrome on light"),
    ):
        panel = Image.new("RGBA", (560, 260), background)
        centered = monochrome_layer(wolf_layer(wolf, 190), tint)
        panel.alpha_composite(centered, ((560 - centered.width) // 2, 20))
        sheet.paste(panel.convert("RGB"), (x, mono_y))
        draw.text((x, mono_y + 270), label, fill="#0B2F55", font=label_font)

    banner_large = banner.resize((960, 540), Image.Resampling.LANCZOS)
    sheet.paste(banner_large.convert("RGB"), (56, 790))
    draw.text((56, 752), "Android TV banner", fill="#0B2F55", font=label_font)
    sheet.paste(legacy.convert("RGB").resize((300, 300), Image.Resampling.LANCZOS), (1040, 910))
    draw.text((1040, 1230), "Legacy icon", fill="#0B2F55", font=label_font)

    sheet.save(BRANDING / "preview.png", optimize=True)


def main() -> None:
    wolf = load_source("wolf.png", 1024)
    wordmark = load_source("wordmark.png", 2000)
    legacy = save_icon_resources(wolf)

    for width, height, density in ((320, 180, "xhdpi"), (480, 270, "xxhdpi")):
        folder = RES / f"drawable-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        make_banner(wolf, wordmark, width, height).save(folder / "banner.png", optimize=True)

    build_contact_sheet(
        wolf,
        legacy,
        make_banner(wolf, wordmark, 480, 270),
    )


if __name__ == "__main__":
    main()
