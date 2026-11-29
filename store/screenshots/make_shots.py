"""Builds Google Play phone screenshots (1080x1920, 9:16, PNG, no alpha) from raw 1080x2400 app captures.

Play rules: 2–8 screenshots, each side 320–3840 px, long side ≤ 2× short side (raw 20:9 captures are
too tall, hence this framing), 24-bit PNG/JPEG without transparency.

Usage: python3 make_shots.py <folder with raw captures> <output folder>
"""
import os
import random
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
FONTS = os.path.join(HERE, "..", "..", "android", "app", "src", "main", "res", "font")
W, H = 1080, 1920
CYAN, VIOLET, ROSE, TEXT, DIM = (61, 245, 255), (199, 125, 255), (255, 90, 122), (230, 246, 255), (143, 167, 199)

# (raw capture, headline, sub-line, accent) — order = order on the Play page
SHOTS = [
    ("80-globe-live.png", "EVERY SATELLITE, LIVE", "19,000+ satellites & debris on a 3-D globe · LEO · MEO · GEO", CYAN),
    ("20-passes.png", "WHAT PASSES OVER YOU", "Any place, any time · rise, set, max elevation, visibility", VIOLET),
    ("34-sat-profile-2.png", "PAYLOAD & MISSION", "What each satellite carries — orbit, TLE, owner, launch", VIOLET),
    ("92-hpop-result.png", "ORBIT FROM A STATE VECTOR", "High-precision HPOP: EGM96, Sun & Moon, drag, SRP", ROSE),
    ("95-hpop-globe.png", "YOUR ORBIT ON THE GLOBE", "Propagated path, ground track, time machine", ROSE),
    ("50-launches.png", "EVERY LAUNCH, EVERY DAY", "Countdowns, missions, rockets — Indian launches filter", CYAN),
    ("52-deep-space.png", "ASTEROIDS & DEEP SPACE", "Close approaches, impact-risk list, comets, fireballs", VIOLET),
    ("51-sky-events.png", "SKY EVENTS FOR YOUR PLACE", "Meteor showers, eclipses, Moon phase — with alerts", CYAN),
]


def font(name, size):
    try:
        return ImageFont.truetype(os.path.join(FONTS, name), size)
    except OSError:
        return ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", size)


def background():
    img = Image.new("RGB", (W, H), (1, 2, 10))
    d = ImageDraw.Draw(img)
    for y in range(H):  # deep-space vertical gradient
        t = y / H
        d.line([(0, y), (W, y)], fill=(int(4 + 8 * t), int(6 + 6 * (1 - t)), int(22 + 26 * t)))
    rnd = random.Random(7)
    for _ in range(420):  # stars
        x, y, r = rnd.randrange(W), rnd.randrange(H), rnd.choice([1, 1, 1, 2])
        c = rnd.randint(120, 255)
        d.ellipse([x, y, x + r, y + r], fill=(c, c, min(255, c + 20)))
    glow = Image.new("RGB", (W, H), (0, 0, 0))  # nebula glow behind the phone
    gd = ImageDraw.Draw(glow)
    gd.ellipse([-200, 700, 700, 1700], fill=(20, 50, 90))
    gd.ellipse([500, 900, 1400, 2000], fill=(50, 20, 80))
    glow = glow.filter(ImageFilter.GaussianBlur(160))
    return _add(img, glow)


def _add(a, b):
    from PIL import ImageChops
    return ImageChops.add(a, b)


def rounded(im, radius):
    mask = Image.new("L", im.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, im.size[0] - 1, im.size[1] - 1], radius, fill=255)
    return mask


def compose(raw_path, title, sub, accent, out_path):
    bg = background()
    d = ImageDraw.Draw(bg)
    # caption
    f1 = font("orbitron.ttf", 58 if len(title) <= 22 else 50)
    f2 = font("rajdhani_semibold.ttf", 40)
    tw = d.textlength(title, font=f1)
    d.text(((W - tw) / 2, 92), title, font=f1, fill=TEXT)
    d.line([(W / 2 - 90, 182), (W / 2 + 90, 182)], fill=accent, width=4)
    sw = d.textlength(sub, font=f2)
    if sw > W - 80:
        f2 = font("rajdhani_semibold.ttf", int(40 * (W - 80) / sw))
        sw = d.textlength(sub, font=f2)
    d.text(((W - sw) / 2, 205), sub, font=f2, fill=DIM)
    # app capture: drop the status bar & gesture bar, scale into a glowing frame
    raw = Image.open(raw_path).convert("RGB")
    rw, rh = raw.size
    top, bot = int(rh * 0.035), int(rh * 0.022)
    raw = raw.crop((0, top, rw, rh - bot))
    target_h = H - 300 - 70
    scale = target_h / raw.size[1]
    shot = raw.resize((int(raw.size[0] * scale), target_h), Image.LANCZOS)
    x, y = (W - shot.size[0]) // 2, 300
    radius = 38
    halo = Image.new("RGB", (W, H), (0, 0, 0))
    ImageDraw.Draw(halo).rounded_rectangle([x - 14, y - 14, x + shot.size[0] + 14, y + shot.size[1] + 14], radius + 14, fill=tuple(int(c * 0.55) for c in accent))
    bg = _add(bg, halo.filter(ImageFilter.GaussianBlur(28)))
    d = ImageDraw.Draw(bg)
    d.rounded_rectangle([x - 6, y - 6, x + shot.size[0] + 6, y + shot.size[1] + 6], radius + 6, fill=(8, 12, 30), outline=accent, width=3)
    bg.paste(shot, (x, y), rounded(shot, radius))
    bg.save(out_path, "PNG", optimize=True)


def main():
    src, dst = sys.argv[1], sys.argv[2]
    os.makedirs(dst, exist_ok=True)
    n = 0
    for fname, title, sub, accent in SHOTS:
        p = os.path.join(src, fname)
        if not os.path.exists(p):
            print("missing", fname)
            continue
        n += 1
        out = os.path.join(dst, f"phone-{n:02d}-{fname.split('-', 1)[1]}")
        compose(p, title, sub, accent, out)
        print("wrote", out)


if __name__ == "__main__":
    main()
