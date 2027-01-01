#!/usr/bin/env python3
"""Offline-render packaged MT-09 CP3 engine/exhaust audio (v1.9.15).

Original synthesis only. Public MT-09 clips were used as character
reference (deep CP3 growl, uneven 270-180-270 firing, induction roar
on the Gen4, aftermarket bark/crackle); no audio was sampled or copied.

Outputs phase-locked periodic loops: 3 exhausts x 5 RPM layers x
3 load layers, decel-pop one-shots, starter and downshift blip,
as OGG assets, plus preview MP3 rev sweeps assembled from the loops.
Loops are exactly periodic in the sample domain (tonal/pulse parts are
functions of cycle phase; noise is FFT-periodic; shaping is circular),
so wrap discontinuity is ~zero and layers stay crank-phase aligned.
"""
import json, math, os, subprocess, sys
import numpy as np

SR = 44100
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "app/src/main/assets/engine")
PREVIEWS = os.path.expanduser("~/workspace/your_files")
CENTRES = [1200, 3500, 6000, 8500, 11000]
LOADS = [0.05, 0.50, 1.00]          # coast / part / full
EXHAUSTS = ["stock", "akra", "yoshi"]
# level, bass, bright, rasp, crackle, pipeHz, lowpassHz
VOICE = {
    "stock": dict(level=0.82, bass=0.70, bright=0.80, rasp=0.30,
                  crackle=0.45, pipe=58.0, lp=2100.0, drive=1.15),
    "akra":  dict(level=1.28, bass=1.45, bright=1.05, rasp=0.55,
                  crackle=1.50, pipe=46.0, lp=3600.0, drive=1.55),
    "yoshi": dict(level=1.34, bass=1.15, bright=1.35, rasp=1.50,
                  crackle=2.10, pipe=52.0, lp=5400.0, drive=2.05),
}
# v1.9.10 decel-pop voicing (level, thumpHz, thump, sub, crack, decay)
POP = {
    "stock": dict(level=0.45, hz=80.0, thump=0.55, sub=0.0, crack=0.85, decay=0.055),
    "akra":  dict(level=2.02, hz=36.0, thump=1.75, sub=1.05, crack=0.55, decay=0.280),
    "yoshi": dict(level=2.34, hz=42.0, thump=1.55, sub=0.85, crack=0.78, decay=0.230),
}
rng = np.random.default_rng(20270101)


def cycles_for(rpm):
    """720-degree cycles per loop (~2 s), shared with Java mixer."""
    return max(8, int(round(2.0 * rpm / 120.0)))


def periodic_noise(n, seed, lp_hz, hp_hz=60.0):
    r = np.random.default_rng(seed)
    spec = np.zeros(n // 2 + 1, dtype=complex)
    freqs = np.fft.rfftfreq(n, 1.0 / SR)
    shape = 1.0 / (1.0 + (freqs / lp_hz) ** 2) ** 0.75
    shape *= (freqs / np.maximum(freqs, 1.0)) * (freqs > hp_hz)
    shape[0] = 0
    spec = shape * np.exp(1j * r.uniform(0, 2 * np.pi, len(spec)))
    x = np.fft.irfft(spec, n)
    return x / (np.std(x) + 1e-12)


def fft_shape(x, gains):
    """Circular spectral shaping: gains = list of (hz, width_oct, gain)."""
    n = len(x)
    spec = np.fft.rfft(x)
    f = np.fft.rfftfreq(n, 1.0 / SR)
    g = np.ones_like(f)
    for hz, width, gain in gains:
        g *= 1.0 + (gain - 1.0) * np.exp(
            -0.5 * (np.log2(np.maximum(f, 1.0) / hz) / width) ** 2)
    return np.fft.irfft(spec * g, n)


def render_loop(exh, rpm, load, seed):
    v = VOICE[exh]
    cyc = cycles_for(rpm)
    n = int(round(cyc * 120.0 / rpm * SR))
    u = cyc * np.arange(n) / n            # 720-cycle phase, periodic
    rev = 2.0 * u                          # crank revolutions
    fire_hz = rpm / 60.0 * 1.5
    # --- exhaust pulse train: CP3 270-180-270 firing over 720 deg ---
    pulse = np.zeros(n)
    env = np.zeros(n)
    tau = max(0.006, 0.020 - 0.0012 * rpm / 1000.0)  # seconds
    tau_c = tau * rpm / 120.0              # in 720-cycle units
    for off, amp in ((0.0, 1.00), (0.375, 0.92), (0.625, 1.06)):
        d = np.mod(u - off, 1.0)           # cycles since firing
        e = np.exp(-d / tau_c)
        env = np.maximum(env, e * amp)
        # pipe modes ringing after each firing
        tsec = d * 120.0 / rpm
        ring = (np.sin(2 * np.pi * v["pipe"] * tsec) * 0.9
                + np.sin(2 * np.pi * v["pipe"] * 2.02 * tsec) * 0.55
                + np.sin(2 * np.pi * v["pipe"] * 3.1 * tsec) * 0.30
                + np.sin(2 * np.pi * v["pipe"] * 4.7 * tsec) * 0.16)
        pulse += amp * e * ring
    # --- firing-order harmonics + half/first order growl ---
    bright = (0.35 + 0.65 * load) * (0.55 + 0.09 * CENTRES.index(rpm)) \
        * v["bright"] * (0.80 + 0.25 * v["rasp"])
    tone = np.zeros(n)
    base = [0.55, 0.38, 0.30, 0.20, 0.13, 0.10, 0.06, 0.045]
    for k in range(1, 9):
        tone += base[k - 1] * bright ** (k - 1) * np.sin(
            2 * np.pi * 1.5 * k * rev + 0.4 * k)
    rpm_f = min(1.0, max(0.0, (rpm - 1150) / 9000.0))
    tone += 0.20 * (1 - 0.55 * rpm_f) * v["bass"] * np.sin(2 * np.pi * 0.5 * rev)
    tone += (0.16 + 0.10 * load) * np.sin(2 * np.pi * rev)
    # --- noises: exhaust chuff (pulse-gated), induction, whine ---
    chuff = periodic_noise(n, seed + 1, v["lp"]) * (0.25 + 0.75 * env)
    ind_amp = (0.25 + 1.15 * load ** 2) * 0.22 * (0.35 + 0.65 * rpm_f)
    induction = periodic_noise(n, seed + 2, 2600, 350) * ind_amp \
        * (0.6 + 0.4 * env)
    whine_amp = (0.012 + 0.020 * rpm_f) * (0.15 + 0.85 * rpm_f)
    whine = whine_amp * (np.sin(2 * np.pi * 11.4 * rev)
                         + 0.4 * np.sin(2 * np.pi * 22.8 * rev))
    x = pulse * (0.55 + 0.65 * load) + tone * 0.50 + chuff * 0.30 \
        + induction + whine
    # coast burble: fixed-position soft pops inside the loop
    if load < 0.2 and rpm > 3000:
        r = np.random.default_rng(seed + 3)
        for _ in range(int(6 * v["crackle"])):
            pos = int(r.uniform(0, n))
            ln = int(0.03 * SR)
            idx = (pos + np.arange(ln)) % n
            x[idx] += r.uniform(0.15, 0.45) * v["crackle"] \
                * np.exp(-np.arange(ln) / (0.008 * SR)) \
                * np.sin(2 * np.pi * v["pipe"] * 1.7 * np.arange(ln) / SR)
    # rasp waveshape + exhaust formants (circular => still periodic)
    x = np.tanh(x * v["drive"] * (0.7 + 0.6 * load)) / v["drive"]
    x = fft_shape(x, [(v["pipe"] * 1.5, 0.7, 1.0 + 0.8 * v["bass"]),
                      (420, 0.8, 1.25), (1100, 0.7, 0.80),
                      (2600, 0.6, 0.7 + 0.7 * v["rasp"])])
    # gentle lowpass by spectral rolloff
    spec = np.fft.rfft(x)
    f = np.fft.rfftfreq(n, 1.0 / SR)
    spec *= 1.0 / (1.0 + (f / v["lp"]) ** 4) ** 0.5
    x = np.fft.irfft(spec, n)
    # level: load/rpm/exhaust, RMS-normalised then peak-limited
    target_rms = 0.16 * v["level"] * (0.55 + 0.45 * load) \
        * (0.85 + 0.30 * rpm_f)
    x *= target_rms / (np.sqrt(np.mean(x ** 2)) + 1e-12)
    peak = np.max(np.abs(x))
    if peak > 0.89:
        x *= 0.89 / peak
    # Wrap crossfade: morph last 23 ms into the loop head so the
    # wrap step is a normal sample step (burble pops/ring tails are
    # not perfectly periodic).
    nf = 2048
    d = x[0] - x[-1]
    x[:nf] -= d * 0.5 * (1 + np.cos(np.pi * np.arange(nf) / nf))
    return x, cyc


def render_pop(exh, variant):
    p = POP[exh]
    r = np.random.default_rng(9000 + variant * 17 + EXHAUSTS.index(exh))
    dur = 0.85
    n = int(dur * SR)
    t = np.arange(n) / SR
    hz = p["hz"] * (0.92 + 0.16 * variant / 2.0)
    env = np.exp(-t / p["decay"])
    thump = np.sin(2 * np.pi * hz * t * (1 - 0.18 * (1 - env))) * p["thump"]
    sub = np.sin(2 * np.pi * hz * 0.5 * t) * p["sub"]
    noise = r.standard_normal(n)
    hp = np.diff(np.concatenate([[0], noise]))
    crack = hp * p["crack"] * np.exp(-t / 0.012) * 2.2
    body = np.convolve(noise, np.exp(-np.arange(400) / 90.0), "same")
    body = body / (np.max(np.abs(body)) + 1e-12) * 0.5 * np.exp(-t / 0.09)
    x = (thump + sub) * env + crack + body
    x = np.tanh(x * 0.55) * 1.9 if exh != "stock" else x
    x *= 0.16 * p["level"]
    peak = np.max(np.abs(x))
    if peak > 0.92:
        x *= 0.92 / peak
    # fade tail to zero
    x[-2000:] *= np.linspace(1, 0, 2000)
    return x


def render_starter():
    dur = 0.9
    n = int(dur * SR)
    t = np.arange(n) / SR
    r = np.random.default_rng(4242)
    crank = np.sin(2 * np.pi * (38 + 55 * t) * t) \
        * (0.6 + 0.4 * np.sin(2 * np.pi * 9 * t))
    whir = np.convolve(r.standard_normal(n),
                       np.exp(-np.arange(200) / 40.0), "same")
    whir /= np.max(np.abs(whir)) + 1e-12
    x = crank * 0.35 + whir * 0.18 * np.sin(2 * np.pi * 620 * t)
    x *= np.minimum(1, t * 18) * np.minimum(1, (dur - t) * 6)
    # catch: brief flare at end
    idx = t > 0.72
    x[idx] += 0.3 * np.sin(2 * np.pi * 90 * t[idx]) * (t[idx] - 0.72) * 3
    return x * 0.8


def render_blip(exh):
    """Downshift auto-blip flare: short rev rise/fall, exhaust voiced."""
    dur = 0.45
    n = int(dur * SR)
    t = np.arange(n) / SR
    rpm = 5200 + 2600 * np.sin(np.pi * np.minimum(1, t / dur)) ** 1.5
    phase = np.cumsum(rpm / 60 * 1.5) / SR
    v = VOICE[exh]
    x = np.sin(2 * np.pi * phase) * 0.6 \
        + np.sin(4 * np.pi * phase) * 0.35 \
        + np.sin(6 * np.pi * phase) * 0.2 * v["bright"]
    x = np.tanh(x * v["drive"]) / v["drive"]
    x *= np.minimum(1, t * 30) * np.minimum(1, (dur - t) * 8)
    return x * 0.42 * v["level"]


def write_ogg(x, path, q=5):
    raw = (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "s16le",
                    "-ar", str(SR), "-ac", "1", "-i", "-",
                    "-c:a", "libvorbis", "-q:a", str(q), path],
                   input=raw, check=True)


def stats(x):
    return dict(peak=float(np.max(np.abs(x))),
                rms=float(np.sqrt(np.mean(x ** 2))),
                wrap=float(abs(x[0] - x[-1])))


def main():
    os.makedirs(ASSETS, exist_ok=True)
    report = {"centres": CENTRES, "loads": LOADS, "files": {}}
    loops = {}
    for ei, exh in enumerate(EXHAUSTS):
        for ri, rpm in enumerate(CENTRES):
            for li, load in enumerate(LOADS):
                x, cyc = render_loop(exh, rpm, load, seed=1000 * ei + 100 * ri + li)
                name = f"{exh}_r{ri}_l{li}.ogg"
                write_ogg(x, os.path.join(ASSETS, name))
                loops[(exh, ri, li)] = x
                s = stats(x)
                s.update(cycles=cyc, seconds=len(x) / SR,
                         bytes=os.path.getsize(os.path.join(ASSETS, name)))
                report["files"][name] = s
        for variant in range(3):
            x = render_pop(exh, variant)
            name = f"{exh}_pop{variant}.ogg"
            write_ogg(x, os.path.join(ASSETS, name), q=6)
            report["files"][name] = {**stats(x), "seconds": len(x) / SR,
                "bytes": os.path.getsize(os.path.join(ASSETS, name))}
        x = render_blip(exh)
        name = f"{exh}_blip.ogg"
        write_ogg(x, os.path.join(ASSETS, name), q=6)
        report["files"][name] = {**stats(x), "seconds": len(x) / SR,
            "bytes": os.path.getsize(os.path.join(ASSETS, name))}
    x = render_starter()
    write_ogg(x, os.path.join(ASSETS, "starter.ogg"), q=6)
    report["files"]["starter.ogg"] = {**stats(x), "seconds": len(x) / SR,
        "bytes": os.path.getsize(os.path.join(ASSETS, "starter.ogg"))}

    # --- preview rev sweeps assembled from the packaged loops ---
    def loop_at(exh, rpm, load, phase_cyc):
        # bilinear crossfade, phase-locked like the game mixer
        def bracket(vals, v):
            if v <= vals[0]:
                return 0, 0, 0.0
            if v >= vals[-1]:
                return len(vals) - 1, len(vals) - 1, 0.0
            for i in range(1, len(vals)):
                if v <= vals[i]:
                    t = (v - vals[i - 1]) / (vals[i] - vals[i - 1])
                    return i - 1, i, t * t * (3 - 2 * t)
        r0, r1, rt = bracket(CENTRES, rpm)
        l0, l1, lt = bracket(LOADS, load)
        out = 0.0
        for ri, rw in ((r0, 1 - rt), (r1, rt)):
            for li, lw in ((l0, 1 - lt), (l1, lt)):
                if rw * lw == 0:
                    continue
                x = loops[(exh, ri, li)]
                pos = (phase_cyc * cycles_for(CENTRES[ri]) / cycles_for(CENTRES[ri])
                       * (len(x) / cycles_for(CENTRES[ri]))) % len(x)
                i0 = int(pos) % len(x)
                frac = pos - int(pos)
                out += rw * lw * (x[i0] * (1 - frac) + x[(i0 + 1) % len(x)] * frac)
        return out

    for exh in EXHAUSTS:
        dur = 9.0
        n = int(dur * SR)
        t = np.arange(n) / SR
        # idle 1.2s, sweep to redline, hold, lift-off decel with pops, idle
        rpm = np.piecewise(t, [t < 1.2, (t >= 1.2) & (t < 4.2),
                               (t >= 4.2) & (t < 5.2), (t >= 5.2) & (t < 7.4),
                               t >= 7.4],
                           [1200, lambda s: 1200 + 9800 * ((s - 1.2) / 3.0) ** 1.35,
                            11000, lambda s: 11000 - 9800 * ((s - 5.2) / 2.2) ** 0.8,
                            1200])
        load = np.piecewise(t, [t < 1.2, (t >= 1.2) & (t < 5.2),
                                (t >= 5.2) & (t < 7.4), t >= 7.4],
                            [0.08, 1.0, 0.05, 0.08])
        phase = np.cumsum(rpm / 120.0) / SR
        mono = np.array([loop_at(exh, rpm[i], load[i], phase[i])
                         for i in range(0, n, 4)])
        mono = np.interp(np.arange(n), np.arange(0, n, 4), mono)
        # decel pops on lift-off
        for j, pt in enumerate([5.35, 5.62, 5.95, 6.35, 6.85]):
            pop = render_pop(exh, j % 3)
            s0 = int(pt * SR)
            seg = pop[:max(0, min(len(pop), n - s0))]
            mono[s0:s0 + len(seg)] += seg * (1.0 - 0.12 * j)
        mono *= 0.92 / max(0.92, np.max(np.abs(mono)))
        # simple stereo room
        delay = int(0.011 * SR)
        left = mono.copy()
        right = np.concatenate([np.zeros(delay), mono[:-delay]]) * 0.92
        stereo = np.stack([left, right], axis=1)
        name = f"MT09-Engine-{exh}-rev-sweep-v1.9.15.mp3"
        raw = (np.clip(stereo, -1, 1) * 32767).astype("<i2").tobytes()
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "s16le",
                        "-ar", str(SR), "-ac", "2", "-i", "-",
                        "-c:a", "libmp3lame", "-q:a", "2",
                        os.path.join(PREVIEWS, name)], input=raw, check=True)
        report["files"][name] = {**stats(mono), "seconds": dur,
            "bytes": os.path.getsize(os.path.join(PREVIEWS, name))}
    with open(os.path.join(os.path.dirname(__file__), "engine-report.json"), "w") as fh:
        json.dump(report, fh, indent=1)
    total = sum(v["bytes"] for k, v in report["files"].items()
                if k.endswith(".ogg"))
    print(f"loops+oneshots ogg total {total} bytes, "
          f"{len(report['files'])} files")
    for k, v in report["files"].items():
        print(k, f"peak={v['peak']:.3f} rms={v['rms']:.3f} "
              f"wrap={v.get('wrap', 0):.5f} {v['seconds']:.2f}s {v['bytes']}B")


if __name__ == "__main__":
    main()
