#!/usr/bin/env python3
"""Builds the Play Store graphics from the app's real screens.

    python3 play-store/tools/make_assets.py

Inputs:  play-store/raw-screens/*.png  (rendered by StoreScreenshotsTest, see play-store/README.md)
Outputs: play-store/graphics/app-icon-512.png, feature-graphic-1024x500.png,
         play-store/screenshots/phone/*.png (1080x1920 framed with a caption)
Needs Pillow (pip install pillow). Downloads the Roboto font (OFL) on first run.
"""
import os
import urllib.request
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RAW = os.path.join(ROOT, "raw-screens")
GFX = os.path.join(ROOT, "graphics")
SHOTS = os.path.join(ROOT, "screenshots", "phone")
FONT = os.path.join(ROOT, "tools", ".cache", "Roboto.ttf")
FONT_URL = "https://raw.githubusercontent.com/google/fonts/main/ofl/roboto/Roboto%5Bwdth,wght%5D.ttf"

DEEP = (0x0D, 0x2C, 0x6C)
BRIGHT = (0x2F, 0x6B, 0xFF)
WHITE = (255, 255, 255)

# Order and captions of the store screenshots (raw file -> caption). The Premium screen is
# rendered too but left out, because Play shows "Connecting to Google Play…" off-device.
SCREENS = [
    ("01_home", "Your daily 20-minute\nEnglish plan"),
    ("02_ai_tutor", "Speak, and get instant\ncorrections"),
    ("03_categories", "12 real-life topics:\njobs, office, travel & more"),
    ("04_plan", "Structured 30-day and\n45-day courses"),
    ("06_pronunciation", "Practise pronunciation\nword by word"),
    ("05_progress", "Track your streak\nand progress"),
    ("08_welcome", "Private AI tutor that\nruns on your phone"),
]


def font(size, weight="Bold"):
    if not os.path.exists(FONT):
        os.makedirs(os.path.dirname(FONT), exist_ok=True)
        urllib.request.urlretrieve(FONT_URL, FONT)
    f = ImageFont.truetype(FONT, size)
    f.set_variation_by_name(weight)
    return f


def gradient(w, h, top=DEEP, bottom=BRIGHT, horizontal=False):
    img = Image.new("RGB", (w, h))
    px = img.load()
    n = w if horizontal else h
    for i in range(n):
        t = i / max(1, n - 1)
        c = tuple(int(top[k] + (bottom[k] - top[k]) * t) for k in range(3))
        if horizontal:
            for y in range(h):
                px[i, y] = c
        else:
            for x in range(w):
                px[x, i] = c
    return img


def icon(size):
    """The launcher icon (res/drawable/ic_launcher_foreground.xml on #0D2C6C), drawn at any size."""
    s = 4  # supersample
    W = size * s
    k = W / 108.0
    img = Image.new("RGB", (W, W), DEEP)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([24 * k, 32 * k, 84 * k, 70 * k], radius=6 * k, fill=WHITE)
    d.polygon([(38 * k, 69 * k), (50 * k, 69 * k), (38 * k, 80 * k)], fill=WHITE)
    e = [(44, 40), (64, 40), (64, 45), (50, 45), (50, 50), (62, 50), (62, 55), (50, 55), (50, 60), (64, 60), (64, 65), (44, 65)]
    d.polygon([(x * k, y * k) for x, y in e], fill=BRIGHT)
    return img.resize((size, size), Image.LANCZOS)


def rounded(img, radius):
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, img.size[0] - 1, img.size[1] - 1], radius=radius, fill=255)
    out = img.convert("RGBA")
    out.putalpha(mask)
    return out


def phone(screen, width):
    """Screen inside a simple dark phone frame, with a soft shadow. Returns RGBA."""
    scr = screen.resize((width, int(screen.height * width / screen.width)), Image.LANCZOS)
    bezel = max(10, width // 40)
    fw, fh = width + 2 * bezel, scr.height + 2 * bezel
    frame = Image.new("RGBA", (fw, fh), (0, 0, 0, 0))
    ImageDraw.Draw(frame).rounded_rectangle([0, 0, fw - 1, fh - 1], radius=bezel * 4, fill=(18, 22, 33, 255))
    frame.alpha_composite(rounded(scr, bezel * 3), (bezel, bezel))
    pad = bezel * 4
    out = Image.new("RGBA", (fw + 2 * pad, fh + 2 * pad), (0, 0, 0, 0))
    shadow = Image.new("RGBA", out.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([pad, pad + bezel, pad + fw, pad + fh + bezel], radius=bezel * 4, fill=(0, 0, 0, 110))
    out.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(bezel * 1.5)))
    out.alpha_composite(frame, (pad, pad))
    return out


def centered_text(d, cx, y, text, f, fill=WHITE, spacing=14):
    for line in text.split("\n"):
        w = d.textlength(line, font=f)
        d.text((cx - w / 2, y), line, font=f, fill=fill)
        y += f.size + spacing
    return y


def screenshots():
    os.makedirs(SHOTS, exist_ok=True)
    for old in os.listdir(SHOTS):
        os.remove(os.path.join(SHOTS, old))
    W, H = 1080, 1920
    for i, (name, caption) in enumerate(SCREENS, 1):
        raw = Image.open(os.path.join(RAW, name + ".png")).convert("RGB")
        img = gradient(W, H)
        d = ImageDraw.Draw(img)
        y = centered_text(d, W / 2, 110, caption, font(70, "Bold"), spacing=18)
        ph = phone(raw, 760)
        top = max(y + 40, 400)
        if top + ph.height > H:  # scale down so the whole phone fits
            ph = phone(raw, int(760 * (H - top) / ph.height))
        canvas = img.convert("RGBA")
        canvas.alpha_composite(ph, ((W - ph.width) // 2, top))
        canvas.convert("RGB").save(os.path.join(SHOTS, f"{i:02d}_{name.split('_', 1)[1]}.png"), optimize=True)


def feature_graphic():
    W, H = 1024, 500
    img = gradient(W, H, DEEP, BRIGHT, horizontal=True).convert("RGBA")
    ic = rounded(icon(150), 34)
    img.alpha_composite(ic, (64, 70))
    d = ImageDraw.Draw(img)
    d.text((64, 250), "English Coach AI", font=font(58, "Bold"), fill=WHITE)
    y = 330
    for line in ["Speak English with confidence", "Private AI tutor · works offline"]:
        d.text((66, y), line, font=font(30, "Medium"), fill=(225, 233, 255))
        y += 44
    raw = Image.open(os.path.join(RAW, "02_ai_tutor.png")).convert("RGB")
    ph = phone(raw, 300)
    img.alpha_composite(ph, (W - ph.width + 10, 40))  # phone runs off the bottom edge
    img.convert("RGB").save(os.path.join(GFX, "feature-graphic-1024x500.png"), optimize=True)


def main():
    os.makedirs(GFX, exist_ok=True)
    icon(512).convert("RGBA").save(  # Play wants a 32-bit PNG
        os.path.join(GFX, "app-icon-512.png"), optimize=True)
    feature_graphic()
    screenshots()
    print("Wrote", GFX, "and", SHOTS)


if __name__ == "__main__":
    main()
