#!/usr/bin/env python3
"""Offline-render packaged crash/brake/traction/tyre FX (v1.9.18).

Original synthesis only, rendered beforehand into OGG assets so the
game does no on-the-fly FX synthesis: crash variants by severity
(impact, metal clatter, scrape, tumble, gravel spray), a brake
squeal loop, tyre slide + wheelspin loops, and distinct tyre
rolling loops for asphalt vs grass vs gravel. Loops are made
seamless by circular crossfade. A preview montage MP3 is written
to ~/workspace/your_files for Justin to judge.
"""
import json, math, os, subprocess
import numpy as np
from scipy import signal

SR = 44100
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "app/src/main/assets/fx")
PREVIEWS = os.path.expanduser("~/workspace/your_files")
rng = np.random.default_rng(20270118)


def tsec(n):
    return np.arange(n) / SR


def noise(n, seed):
    return np.random.default_rng(seed).standard_normal(n)


def filt(x, kind, freq, order=4):
    sos = signal.butter(order, freq, btype=kind, fs=SR, output="sos")
    return signal.sosfilt(sos, x)


def band(x, lo, hi, order=4):
    return filt(filt(x, "highpass", lo, order), "lowpass", hi, order)


def env_exp(n, tau, attack=0.002):
    t = tsec(n)
    return (1 - np.exp(-t / attack)) * np.exp(-t / tau)


def norm(x, peak=0.85):
    m = np.max(np.abs(x)) or 1.0
    return x * (peak / m)


def seamless(x, loop_s=2.0, fade_s=0.45):
    """Circular-crossfade a longer render into a seamless loop."""
    ln, fn = int(loop_s * SR), int(fade_s * SR)
    head, tail = x[:ln].copy(), x[ln:ln + fn]
    w = np.linspace(0, 1, fn)
    head[:fn] = head[:fn] * w + tail * (1 - w)
    # remove DC / click: tiny raised-cosine blend at the wrap point
    return head - np.mean(head)


def granular(n, seed, rate, burst_ms, lo, hi, amp=1.0):
    """Random short filtered-noise grains (gravel crunch / debris)."""
    r = np.random.default_rng(seed)
    out = np.zeros(n)
    bl = max(16, int(burst_ms * SR / 1000))
    win = np.hanning(bl)
    count = int(rate * n / SR)
    for _ in range(count):
        pos = r.integers(0, max(1, n - bl))
        g = r.standard_normal(bl) * win * (0.35 + 0.65 * r.random())
        out[pos:pos + bl] += g
    return band(out, lo, hi) * amp


# ---------------------------------------------------------------- loops
def tyre_asphalt():
    n = int(2.6 * SR)
    x = band(noise(n, 11), 350, 3800) * 0.55
    x += band(noise(n, 12), 90, 700) * 0.35
    t = tsec(n)
    hum = sum(np.sin(2 * np.pi * 88 * k * t + k) / k for k in (1, 2, 3, 4))
    x += hum * 0.10 * (0.8 + 0.2 * np.sin(2 * np.pi * 3.1 * t))
    return seamless(norm(x, 0.62))


def tyre_grass():
    n = int(2.6 * SR)
    x = filt(noise(n, 21), "lowpass", 950) * 0.85
    x += band(noise(n, 22), 900, 2600) * 0.16
    t = tsec(n)
    swish = 0.65 + 0.35 * np.sin(2 * np.pi * 1.7 * t + 1.3 * np.sin(2 * np.pi * 0.6 * t))
    x *= swish
    x += granular(n, 23, 26, 22, 300, 1600, 0.35)  # soft clumps
    return seamless(norm(x, 0.62))


def tyre_gravel():
    n = int(2.6 * SR)
    x = granular(n, 31, 340, 9, 700, 6500, 1.0)
    x += granular(n, 32, 90, 26, 250, 1800, 0.8)
    x += filt(noise(n, 33), "lowpass", 420) * 0.55  # rumble bed
    return seamless(norm(x, 0.68))


def brake_squeal():
    n = int(2.6 * SR)
    t = tsec(n)
    wob = 1 + 0.012 * np.sin(2 * np.pi * 5.3 * t) + 0.006 * np.sin(2 * np.pi * 13.7 * t)
    ph1 = np.cumsum(2 * np.pi * 3120 * wob / SR)
    ph2 = np.cumsum(2 * np.pi * 4280 * wob / SR)
    am = 0.72 + 0.28 * np.sin(2 * np.pi * 11.0 * t)
    x = (np.sin(ph1) * 0.62 + np.sin(ph2) * 0.34
         + np.sin(ph1 * 2) * 0.14) * am
    x += band(noise(n, 41), 1800, 7000) * 0.20  # pad hiss
    x += band(noise(n, 42), 300, 1200) * 0.10   # disc rumble
    return seamless(norm(x, 0.60))


def slide_squeal():
    n = int(2.6 * SR)
    t = tsec(n)
    vib = 1 + 0.03 * np.sin(2 * np.pi * 7.9 * t) + 0.015 * np.sin(2 * np.pi * 17.3 * t)
    ph = np.cumsum(2 * np.pi * 980 * vib / SR)
    saw = sum(np.sin(ph * k) / k for k in range(1, 7))
    x = band(saw, 650, 4200) * 1.15
    x += band(noise(n, 51), 900, 5200) * 0.30
    x *= 0.82 + 0.18 * np.sin(2 * np.pi * 4.7 * t)
    return seamless(norm(x, 0.66))


def wheelspin():
    n = int(2.6 * SR)
    t = tsec(n)
    chirp = 1350 + 650 * (0.5 + 0.5 * np.sin(2 * np.pi * 2.3 * t))
    ph = np.cumsum(2 * np.pi * chirp / SR)
    x = np.sin(ph) * 0.42 + np.sin(ph * 2) * 0.18
    x += band(noise(n, 61), 1100, 4600) * 0.55  # rubber tearing
    x += granular(n, 62, 150, 7, 900, 6000, 0.45)
    x *= 0.78 + 0.22 * np.sin(2 * np.pi * 9.1 * t)
    return seamless(norm(x, 0.66))


# ---------------------------------------------------------------- crashes
def impact(n, seed, sub_hz, level, crunch=0.5):
    t = tsec(n)
    f = sub_hz * np.exp(-t * 2.2) + 30
    ph = np.cumsum(2 * np.pi * f / SR)
    x = np.sin(ph) * env_exp(n, 0.30, 0.001) * level
    x += filt(noise(n, seed), "lowpass", 900) * env_exp(n, 0.16, 0.001) * level * 0.9
    x += band(noise(n, seed + 1), 1200, 8000) * env_exp(n, 0.05, 0.0005) * crunch
    return x


def metal_clatter(n, seed, count, t0, t1, level):
    r = np.random.default_rng(seed)
    x = np.zeros(n)
    base = [317, 523, 891, 1244, 1730, 2410]
    for _ in range(count):
        pos = int(r.uniform(t0, t1) * SR)
        dur = int(r.uniform(0.05, 0.28) * SR)
        if pos + dur > n:
            dur = n - pos
        if dur <= 0:
            continue
        tt = tsec(dur)
        f0 = base[r.integers(0, len(base))] * r.uniform(0.9, 1.12)
        tone = sum(np.sin(2 * np.pi * f0 * k * tt + k) / k for k in (1, 2, 3))
        x[pos:pos + dur] += tone * env_exp(dur, r.uniform(0.03, 0.10)) \
            * level * r.uniform(0.4, 1.0)
    return x


def scrape(n, seed, t0, dur_s, level, lo=700, hi=5200):
    x = np.zeros(n)
    pos, dur = int(t0 * SR), int(dur_s * SR)
    dur = min(dur, n - pos)
    if dur <= 0:
        return x
    seg = band(noise(dur, seed), lo, hi)
    # stick-slip chatter
    tt = tsec(dur)
    seg *= 0.65 + 0.35 * np.sign(np.sin(2 * np.pi * (23 + 9 * np.sin(2 * np.pi * 1.9 * tt)) * tt))
    env = np.hanning(dur) ** 0.6
    env *= np.exp(-tt / (dur_s * 0.75))
    x[pos:pos + dur] += seg * env * level
    return x


def crash(sev):
    dur = (1.7, 2.3, 3.0)[sev]
    n = int(dur * SR)
    x = impact(n, 100 + sev, (95, 80, 64)[sev], (0.75, 1.0, 1.25)[sev],
               crunch=(0.35, 0.6, 0.9)[sev])
    x += metal_clatter(n, 200 + sev, (7, 13, 20)[sev], 0.0,
                       (0.7, 1.2, 1.9)[sev], (0.20, 0.30, 0.40)[sev])
    x += scrape(n, 300 + sev, 0.06, (0.8, 1.4, 2.1)[sev],
                (0.34, 0.48, 0.60)[sev])
    # tumble bounces: decaying secondary impacts
    for i, bt in enumerate((0.42, 0.78, 1.18, 1.62)[:sev + 2]):
        pos = int(bt * SR)
        seg_n = min(n - pos, int(0.5 * SR))
        if seg_n > 0:
            x[pos:pos + seg_n] += impact(seg_n, 400 + sev * 10 + i,
                                         70 - i * 8, 0.42 / (i + 1),
                                         crunch=0.3)
    if sev == 2:  # gravel spray on the big one
        x += granular(n, 500, 260, 8, 800, 7000, 0.55) \
            * env_exp(n, 0.9, 0.01)
    # gentle fade-out tail, no click
    fade = int(0.12 * SR)
    x[-fade:] *= np.linspace(1, 0, fade)
    return norm(x, (0.80, 0.86, 0.89)[sev])


ASSETS_MAP = {
    "crash_light": lambda: crash(0),
    "crash_medium": lambda: crash(1),
    "crash_heavy": lambda: crash(2),
    "brake_squeal": brake_squeal,
    "slide_squeal": slide_squeal,
    "wheelspin": wheelspin,
    "tyre_asphalt": tyre_asphalt,
    "tyre_grass": tyre_grass,
    "tyre_gravel": tyre_gravel,
}
LOOPS = {"brake_squeal", "slide_squeal", "wheelspin",
         "tyre_asphalt", "tyre_grass", "tyre_gravel"}


def write_ogg(x, path):
    p = subprocess.run(
        ["ffmpeg", "-y", "-v", "error", "-f", "f32le", "-ar", str(SR),
         "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "5", path],
        input=x.astype(np.float32).tobytes())
    if p.returncode != 0:
        raise SystemExit("ffmpeg ogg failed: " + path)


def main():
    os.makedirs(ASSETS, exist_ok=True)
    os.makedirs(PREVIEWS, exist_ok=True)
    report = {}
    rendered = {}
    for name, fn in ASSETS_MAP.items():
        x = fn()
        rendered[name] = x
        path = os.path.join(ASSETS, name + ".ogg")
        write_ogg(x, path)
        wrap = float(abs(x[0] - x[-1])) if name in LOOPS else 0.0
        report[name] = dict(seconds=round(len(x) / SR, 3),
                            bytes=os.path.getsize(path),
                            peak=round(float(np.max(np.abs(x))), 3),
                            rms=round(float(np.sqrt(np.mean(x ** 2))), 3),
                            wrap=wrap)
        print(name, report[name])
    # Preview montage: surfaces, brake, slide, spin, crashes.
    parts = []
    gap = np.zeros(int(0.35 * SR))
    for name, secs in (("tyre_asphalt", 2.0), ("tyre_grass", 2.0),
                       ("tyre_gravel", 2.0), ("brake_squeal", 2.0),
                       ("slide_squeal", 2.0), ("wheelspin", 2.0),
                       ("crash_light", 1.7), ("crash_medium", 2.3),
                       ("crash_heavy", 3.0)):
        seg = rendered[name][:int(secs * SR)]
        fade = int(0.03 * SR)
        seg = seg.copy()
        seg[:fade] *= np.linspace(0, 1, fade)
        seg[-fade:] *= np.linspace(1, 0, fade)
        parts += [seg, gap]
    mono = np.concatenate(parts)
    mono = norm(mono, 0.89)
    stereo = np.stack([mono, np.roll(mono, 180)], axis=1)
    preview = os.path.join(
        PREVIEWS, "MT09-FX-crash-brake-tyre-montage-v1.9.18.mp3")
    p = subprocess.run(
        ["ffmpeg", "-y", "-v", "error", "-f", "f32le", "-ar", str(SR),
         "-ac", "2", "-i", "-", "-c:a", "libmp3lame", "-q:a", "3", preview],
        input=stereo.astype(np.float32).tobytes())
    if p.returncode != 0:
        raise SystemExit("ffmpeg preview failed")
    report["preview"] = dict(path=preview, bytes=os.path.getsize(preview),
                             seconds=round(len(mono) / SR, 2))
    with open(os.path.join(os.path.dirname(__file__), "fx-report.json"),
              "w") as f:
        json.dump(report, f, indent=1)
    print("preview", report["preview"])


if __name__ == "__main__":
    main()
