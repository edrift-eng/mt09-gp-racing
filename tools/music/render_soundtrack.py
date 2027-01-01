#!/usr/bin/env python3
"""Offline Eurobeat soundtrack renderer for MT-09 GP Racing (v1.9.13).

Renders four original Eurobeat tracks to packaged OGG assets (plus MP3
previews) so the game plays audio files instead of synthesising music
on the fly. Instruments are synthesised offline at full sample rate
(layered drums, octave synth bass, supersaw chords, arps, Karplus-Strong
guitar, strings/brass stabs, piano) with EQ, sidechain, ping-pong delay,
convolution reverb, bus compression and limiting.

Vocals: original Japanese lyrics about MT-09 racing, voiced with Japanese
text-to-speech (tools/music/vocals/*.mp3), segmented, pitch-processed onto
each track's chorus melody (WSOLA), with harmony/doubling/reverb. They are
synthesised voices, not human studio singers. No Initial D songs, melodies,
lyrics or samples are used.

Usage: python3 render_soundtrack.py [--preview-dir DIR]
Outputs: app/src/main/assets/music/track{0..3}.ogg (+ preview MP3s).
"""
import json, math, os, subprocess, sys
import numpy as np
from scipy import signal

SR = 44100
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
VOCAL_DIR = os.path.join(os.path.dirname(__file__), "vocals")
ASSET_DIR = os.path.join(ROOT, "app/src/main/assets/music")
rng = np.random.default_rng(0x6D743039)

# ---------------------------------------------------------------- tracks
# chordOff/chordMinor per 16-bar cycle (from MusicModel), rootMidi = bass root.
TRACKS = [
 dict(title="Midnight CP3 Heartbeat", bpm=158, root=42, style="classic",
      chords=[0,-4,3,5,0,-4,5,7,0,-4,3,5,-2,7,0,7],
      minor="m..mm.mm.m..m.m.", vox="f",
      melody=[(0,3,7),(3,2,10),(6,2,7),(8,3,5),(12,3,10),(16,3,12),
              (20,2,10),(22,2,7),(24,3,10),(28,2,5),(30,2,7)]),
 dict(title="Phillip Island Sunrise", bpm=146, root=47, style="sunrise",
      chords=[0,5,7,9,0,5,7,4,0,5,7,9,5,7,0,7],
      minor="................", vox="f",
      melody=[(0,3,3),(3,2,7),(6,2,5),(8,3,7),(12,3,10),(16,3,12),
              (20,2,10),(22,2,7),(24,3,7),(28,2,5),(30,2,3)]),
 dict(title="Dark Side Overdrive", bpm=166, root=38, style="dark",
      chords=[0,-2,-4,-5,0,-2,-4,-5,0,-2,-4,3,-7,-5,0,-5],
      minor="m...m...m...m.m.", vox="m",
      melody=[(0,3,12),(3,2,10),(6,2,12),(8,3,15),(12,3,12),(16,3,15),
              (20,2,12),(22,2,10),(24,3,12),(28,2,10),(30,2,12)]),
 dict(title="Three Cylinders, One Heart", bpm=140, root=43, style="triplet",
      chords=[0,-4,7,5,0,-4,5,7,0,-4,7,5,5,7,0,7],
      minor="m.m.m.m.m.m.m.m.", vox="m",
      melody=[(0,3,7),(4,2,10),(7,2,7),(10,3,5),(14,2,7),(16,3,10),
              (20,2,12),(23,2,10),(25,3,12),(29,3,7)]),
]
# Sections: (name, bars, intensity 0..1, vocal lines or None)
SECTIONS = [("intro",4,0.55,None), ("verse",8,0.8,[0,1,0,1]),
            ("build",4,0.9,None), ("chorus",8,1.0,[0,1,2,3]),
            ("break",4,0.45,None), ("chorus2",8,1.0,[2,3,0,1]),
            ("outro",4,0.7,None)]
TOTAL_BARS = sum(s[1] for s in SECTIONS)  # 40

def hz(midi): return 440.0 * 2.0 ** ((midi - 69) / 12.0)
def t_axis(n): return np.arange(n) / SR
def env_exp(n, tau, attack=0.002):
    t = t_axis(n); e = np.exp(-t / tau)
    a = int(attack * SR)
    if a > 0: e[:a] *= np.linspace(0, 1, a)
    return e
def stereo(x, pan=0.0):
    l = math.sqrt((1 - pan) / 2); r = math.sqrt((1 + pan) / 2)
    if x.ndim == 2: return x * np.array([l, r]) * math.sqrt(2)
    return np.stack([x * l, x * r], axis=1) * math.sqrt(2)
def add(buf, sig, start):
    if start >= len(buf): return
    end = min(len(buf), start + len(sig))
    if end > start: buf[start:end] += sig[:end - start]

# ---------------------------------------------------------------- filters
def biquad(kind, freq, q=0.707, gain_db=0.0):
    w = 2 * math.pi * freq / SR; cw, sw = math.cos(w), math.sin(w)
    alpha = sw / (2 * q)
    if kind == "lp": b = [(1-cw)/2, 1-cw, (1-cw)/2]; a = [1+alpha, -2*cw, 1-alpha]
    elif kind == "hp": b = [(1+cw)/2, -(1+cw), (1+cw)/2]; a = [1+alpha, -2*cw, 1-alpha]
    elif kind == "peak":
        A = 10 ** (gain_db / 40)
        b = [1+alpha*A, -2*cw, 1-alpha*A]; a = [1+alpha/A, -2*cw, 1-alpha/A]
    elif kind == "lshelf":
        A = 10 ** (gain_db / 40); sq = 2 * math.sqrt(A) * alpha
        b = [A*((A+1)-(A-1)*cw+sq), 2*A*((A-1)-(A+1)*cw), A*((A+1)-(A-1)*cw-sq)]
        a = [(A+1)+(A-1)*cw+sq, -2*((A-1)+(A+1)*cw), (A+1)+(A-1)*cw-sq]
    elif kind == "hshelf":
        A = 10 ** (gain_db / 40); sq = 2 * math.sqrt(A) * alpha
        b = [A*((A+1)+(A-1)*cw+sq), -2*A*((A-1)+(A+1)*cw), A*((A+1)+(A-1)*cw-sq)]
        a = [(A+1)-(A-1)*cw+sq, 2*((A-1)-(A+1)*cw), (A+1)-(A-1)*cw-sq]
    return np.array(b) / a[0], np.array(a) / a[0]
def filt(x, kind, freq, q=0.707, gain_db=0.0):
    b, a = biquad(kind, freq, q, gain_db)
    return signal.lfilter(b, a, x, axis=0)

def compressor(x, thresh=0.35, ratio=3.0, attack=0.003, release=0.12, makeup=1.0):
    mono = np.max(np.abs(x), axis=1)
    aa = math.exp(-1 / (SR * attack)); ar = math.exp(-1 / (SR * release))
    env = np.zeros_like(mono); e = 0.0
    # block-wise envelope for speed
    B = 64
    for i in range(0, len(mono), B):
        peak = mono[i:i+B].max() if i < len(mono) else 0
        coeff = aa ** B if peak > e else ar ** B
        e = coeff * e + (1 - coeff) * peak
        env[i:i+B] = e
    gain = np.where(env > thresh,
                    (thresh + (env - thresh) / ratio) / np.maximum(env, 1e-9), 1.0)
    gain = signal.lfilter([0.02], [1, -0.98], gain)
    return x * gain[:, None] * makeup

def reverb(x, decay=1.6, wet=0.22, predelay=0.02):
    n = int(decay * SR)
    t = t_axis(n)
    ir = rng.standard_normal((n, 2)) * np.exp(-t / (decay / 3.2))[:, None]
    ir = filt(ir, "lp", 5200); ir = filt(ir, "hp", 180)
    ir /= np.sqrt(np.sum(ir ** 2))
    wet_sig = np.stack([signal.fftconvolve(x[:, c], ir[:, c], mode="full")[:len(x)]
                        for c in range(2)], axis=1)
    d = int(predelay * SR)
    wet_sig = np.vstack([np.zeros((d, 2)), wet_sig])[:len(x)]
    return x + wet_sig * wet * 2.2

def pingpong(x, delay_s, feedback=0.38, wet=0.20):
    d = int(delay_s * SR); out = x.copy(); buf = np.zeros((d, 2)); pos = 0
    # block process in delay-length chunks, channels swapped each repeat
    src = x.copy(); gain = wet
    for _ in range(6):
        shifted = np.vstack([np.zeros((d, 2)), src])[:len(x)]
        shifted = shifted[:, ::-1] * gain
        out += shifted; src = shifted / max(gain, 1e-9) * feedback * gain / wet if wet else shifted
        src = np.vstack([np.zeros((d, 2)), src])[:len(x)][:, ::-1]
        gain *= feedback
    return out

def chorus(x, depth=0.004, rate=0.35, wet=0.25):
    n = len(x); t = t_axis(n)
    out = x.copy()
    for ch, phase in enumerate([0.0, math.pi]):
        d = (0.012 + depth * np.sin(2 * math.pi * rate * t + phase)) * SR
        idx = np.arange(n) - d
        out[:, ch] += wet * np.interp(idx, np.arange(n), x[:, ch], left=0, right=0)
    return out

# ---------------------------------------------------------------- instruments
def kick(vel=1.0, dark=False):
    n = int(0.32 * SR); t = t_axis(n)
    f = 42 + 130 * np.exp(-t / 0.028)
    ph = np.cumsum(f) / SR
    body = np.sin(2 * np.pi * ph) * env_exp(n, 0.11, 0.001)
    click = rng.standard_normal(n) * env_exp(n, 0.004, 0.0005)
    click = filt(click, "hp", 1200)
    x = (body * 1.15 + click * 0.25) * vel
    return stereo(filt(x, "lp", 5200 if dark else 7000))
def snare(vel=1.0):
    n = int(0.22 * SR)
    noise = filt(rng.standard_normal(n), "hp", 1400) * env_exp(n, 0.075, 0.001)
    body = np.sin(2 * np.pi * 196 * t_axis(n)) * env_exp(n, 0.045, 0.001)
    return stereo((noise * 0.75 + body * 0.5) * vel)
def clap(vel=1.0):
    n = int(0.3 * SR); x = np.zeros(n)
    for off in [0, 0.011, 0.023, 0.038]:
        m = int(0.16 * SR)
        burst = filt(rng.standard_normal(m), "peak", 1500, 1.2) * env_exp(m, 0.05, 0.001)
        s = int(off * SR); x[s:s+m] += burst[:max(0, n - s)]
    return stereo(x * vel * 0.8)
def hat(open_=False, vel=1.0, pan=0.25):
    n = int((0.32 if open_ else 0.06) * SR)
    x = filt(rng.standard_normal(n), "hp", 7800) * env_exp(n, 0.11 if open_ else 0.022, 0.001)
    return stereo(x * vel * 0.5, pan)
def crash(vel=1.0):
    n = int(1.4 * SR)
    x = filt(rng.standard_normal(n), "hp", 5200) * env_exp(n, 0.42, 0.002)
    return stereo(x * vel * 0.42, -0.2)
def tom(freq, vel=1.0, pan=0.0):
    n = int(0.3 * SR); t = t_axis(n)
    f = freq * (1 + 0.5 * np.exp(-t / 0.03))
    x = np.sin(2 * np.pi * np.cumsum(f) / SR) * env_exp(n, 0.13, 0.001)
    return stereo(x * vel * 0.8, pan)
def shaker(vel=1.0):
    n = int(0.09 * SR)
    x = filt(rng.standard_normal(n), "hp", 6500) * env_exp(n, 0.03, 0.008)
    return stereo(x * vel * 0.28, -0.35)

def saw_wave(freq, n, detune_cents=0.0):
    f = freq * 2 ** (detune_cents / 1200)
    ph = (np.arange(n) * f / SR) % 1.0
    return 2 * ph - 1
def bass_note(midi, dur, vel=1.0, style="octave"):
    n = int(dur * SR)
    x = saw_wave(hz(midi), n) * 0.55 + np.sin(2 * np.pi * hz(midi) * t_axis(n)) * 0.75
    x += saw_wave(hz(midi), n, 6) * 0.25
    x = filt(x, "lp", 900 if style != "dark" else 650)
    e = env_exp(n, dur * 0.55, 0.004)
    e *= np.minimum(1, np.linspace(0, 1, n) * 8) * np.minimum(1, np.linspace(1, 0, n) * 10 + 0.15)
    return stereo(np.tanh(x * 1.25) * e * vel * 0.62)
def supersaw_chord(midis, dur, vel=1.0, stab=True):
    n = int(dur * SR); out = np.zeros((n, 2))
    for m in midis:
        for det in (-18, -11, -5, 0, 5, 11, 18):
            pan = det / 26.0
            out += stereo(saw_wave(hz(m), n, det), pan) / 7
    out = filt(out, "lp", 4200); out = filt(out, "hp", 160)
    if stab:
        e = env_exp(n, dur * 0.42, 0.005)
    else:
        e = np.minimum(1, t_axis(n) / 0.25) * np.minimum(1, (dur - t_axis(n)) / 0.3 + 0.2)
    return out * e[:, None] * vel * 0.34 / max(1, len(midis) - 1)
def arp_note(midi, dur, vel=1.0, pan=0.0):
    n = int(dur * SR)
    x = saw_wave(hz(midi), n) * 0.6 + np.sign(np.sin(2 * np.pi * hz(midi) * t_axis(n))) * 0.22
    x = filt(x, "lp", 3600)
    return stereo(x * env_exp(n, dur * 0.5, 0.003) * vel * 0.30, pan)
def ks_pluck(midi, dur, vel=1.0, bright=0.996):
    """Karplus-Strong plucked string (guitar-ish)."""
    f = hz(midi); n = int(dur * SR); period = max(2, int(SR / f))
    buf = rng.standard_normal(period)
    buf = filt(buf, "lp", 3200)
    out = np.zeros(n); idx = 0
    for i in range(n):
        cur = buf[idx]; nxt = buf[(idx + 1) % period]
        out[i] = cur
        buf[idx] = bright * 0.5 * (cur + nxt); idx = (idx + 1) % period
    return out * vel
def guitar_note(midi, dur, vel=1.0, pan=-0.3, lead=False):
    x = ks_pluck(midi, dur, vel, 0.997 if lead else 0.994)
    x = np.tanh(x * (3.2 if lead else 4.2)) * 0.5
    x = filt(x, "lp", 5200 if lead else 3800); x = filt(x, "hp", 110)
    e = np.minimum(1, t_axis(len(x)) / 0.006) * np.minimum(1, (dur - t_axis(len(x))) / 0.05 + 0.1)
    return stereo(x * e * (0.5 if lead else 0.42), pan)
def piano_note(midi, dur, vel=1.0, pan=0.0):
    n = int(dur * SR); t = t_axis(n); x = np.zeros(n)
    for k, amp in [(1, 1), (2, 0.55), (3, 0.28), (4, 0.14), (5, 0.06)]:
        x += amp * np.sin(2 * np.pi * hz(midi) * k * t) * np.exp(-t / (dur * 0.5 / k))
    return stereo(x * vel * 0.30, pan)
def strings_chord(midis, dur, vel=1.0):
    n = int(dur * SR); out = np.zeros((n, 2))
    for m in midis:
        for det in (-9, -4, 0, 4, 9):
            vib = 1 + 0.004 * np.sin(2 * np.pi * 5.2 * t_axis(n) + det)
            ph = np.cumsum(hz(m) * 2 ** (det / 1200) * vib) / SR % 1.0
            out += stereo(2 * ph - 1, det / 14) / 5
    out = filt(out, "lp", 2600)
    e = np.minimum(1, t_axis(n) / 0.35) * np.minimum(1, (dur - t_axis(n)) / 0.35 + 0.15)
    return out * e[:, None] * vel * 0.16
def brass_stab(midis, dur, vel=1.0):
    n = int(dur * SR); out = np.zeros((n, 2)); t = t_axis(n)
    for m in midis:
        x = np.zeros(n)
        for k in range(1, 9):
            x += np.sin(2 * np.pi * hz(m) * k * t) / k
        out += stereo(x, (m % 3 - 1) * 0.3)
    out = filt(out, "lp", 3400)
    e = np.minimum(1, t / 0.03) * env_exp(n, dur * 0.5, 0.01)
    return out * e[:, None] * vel * 0.20
def synth_lead(midi, dur, vel=1.0, pan=0.3):
    n = int(dur * SR); t = t_axis(n)
    vib = 1 + 0.006 * np.sin(2 * np.pi * 5.6 * t) * np.minimum(1, t / 0.18)
    ph = np.cumsum(hz(midi) * vib) / SR % 1.0
    x = (2 * ph - 1) * 0.6 + np.sin(2 * np.pi * ph) * 0.35
    x = filt(x, "lp", 4600)
    e = np.minimum(1, t / 0.015) * np.minimum(1, (dur - t) / 0.07 + 0.08)
    return stereo(x * e * vel * 0.34, pan)
def riser(dur, vel=1.0):
    n = int(dur * SR); t = t_axis(n)
    x = filt(rng.standard_normal(n), "hp", 900)
    x = filt(x, "peak", 2400, 0.8, 6.0)
    return stereo(x * (t / dur) ** 2 * vel * 0.35)
def impact(vel=1.0):
    n = int(0.7 * SR); t = t_axis(n)
    x = np.sin(2 * np.pi * np.cumsum(90 * np.exp(-t / 0.12) + 38) / SR) * env_exp(n, 0.22, 0.002)
    return stereo(x * vel * 0.8)

# ---------------------------------------------------------------- vocals
def load_mp3_mono(path):
    raw = subprocess.check_output(
        ["ffmpeg", "-v", "error", "-i", path, "-ac", "1", "-ar", str(SR),
         "-f", "f32le", "-"])
    x = np.frombuffer(raw, dtype=np.float32).astype(np.float64)
    # trim silence
    env = np.convolve(np.abs(x), np.ones(512) / 512, mode="same")
    idx = np.where(env > 0.02 * env.max())[0]
    if len(idx): x = x[max(0, idx[0] - 1024):idx[-1] + 2048]
    return x / (np.max(np.abs(x)) + 1e-9)

def median_f0(x):
    vals = []
    frame = 2048
    for i in range(0, max(1, len(x) - frame), 1024):
        seg = x[i:i+frame] * np.hanning(frame)
        if np.sqrt(np.mean(seg ** 2)) < 0.04: continue
        ac = np.correlate(seg, seg, mode="full")[frame-1:]
        lo, hi = int(SR / 420), int(SR / 80)
        if hi >= len(ac): continue
        lag = lo + int(np.argmax(ac[lo:hi]))
        if ac[lag] > 0.35 * ac[0]: vals.append(SR / lag)
    return float(np.median(vals)) if vals else 200.0

def wsola(x, stretch):
    """Time-stretch by factor ( >1 longer ) with WSOLA."""
    if abs(stretch - 1) < 0.02 or len(x) < 4096:
        return np.interp(np.arange(int(len(x) * stretch)),
                         np.arange(len(x)), x)
    win = 1024; hop_out = 256; hop_in = hop_out / stretch
    window = np.hanning(win)
    out_len = int(len(x) * stretch) + win
    out = np.zeros(out_len); norm = np.zeros(out_len)
    pos_in = 0.0; pos_out = 0
    while pos_out + win < out_len and pos_in + win < len(x):
        start = int(pos_in)
        if pos_out > 0:  # search best overlap correlation
            ref = out[pos_out:pos_out + 256]
            best, best_corr = start, -1e18
            for cand in range(max(0, start - 256), min(len(x) - win, start + 256), 16):
                seg = x[cand:cand + 256]
                c = float(np.dot(ref, seg))
                if c > best_corr: best_corr, best = c, cand
            start = best
        out[pos_out:pos_out+win] += x[start:start+win] * window
        norm[pos_out:pos_out+win] += window
        pos_in += hop_in; pos_out += hop_out
    norm[norm < 1e-6] = 1
    return (out / norm)[:int(len(x) * stretch)]

def pitch_shift(x, semitones):
    ratio = 2 ** (semitones / 12)
    resampled = np.interp(np.arange(int(len(x) / ratio)) * ratio,
                          np.arange(len(x)), x)
    return wsola(resampled, ratio)

def sung_line(track_idx, line_idx, melody, root, bar_s, female):
    """Segment TTS line, pitch each segment onto the melody (2 bars)."""
    x = load_mp3_mono(os.path.join(VOCAL_DIR, f"t{track_idx}l{line_idx}.mp3"))
    step_s = bar_s / 4  # 16th
    total = int(32 * step_s * SR)
    out = np.zeros(total)
    notes = melody
    # segment boundaries at energy minima near equal divisions
    env = np.convolve(np.abs(x), np.ones(1024) / 1024, mode="same")
    bounds = [0]
    for i in range(1, len(notes)):
        centre = int(len(x) * i / len(notes))
        lo = max(bounds[-1] + 2048, centre - int(0.09 * SR))
        hi = min(len(x) - 2048, centre + int(0.09 * SR))
        bounds.append(lo + int(np.argmin(env[lo:hi])) if hi > lo else centre)
    bounds.append(len(x))
    base_midi = root + (24 if female else 24)
    for i, (step, dur_steps, semi) in enumerate(notes):
        seg = x[bounds[i]:bounds[i+1]]
        if len(seg) < 1024: continue
        target = hz(base_midi + semi - 12)  # sing an octave below synth lead
        f0 = median_f0(seg)
        semis = float(np.clip(12 * math.log2(target / f0), -7, 9))
        seg = pitch_shift(seg, semis)
        want = int(dur_steps * step_s * SR * 1.9)
        seg = wsola(seg, float(np.clip(want / max(1, len(seg)), 0.55, 1.9)))
        fade = min(1024, len(seg) // 4)
        if fade > 0:
            seg[:fade] *= np.linspace(0, 1, fade)
            seg[-fade:] *= np.linspace(1, 0, fade)
        start = int(step * step_s * SR)
        end = min(total, start + len(seg))
        out[start:end] += seg[:end - start]
    return out

# ---------------------------------------------------------------- arrangement
def chord_midis(root, off, minor, octave=24):
    base = root + octave + off
    return [base, base + (3 if minor else 4), base + 7, base + 12]

def render_track(ti, tr):
    bpm = tr["bpm"]; bar_s = 240.0 / bpm; step_s = bar_s / 16
    total_s = TOTAL_BARS * bar_s + 1.2
    n = int(total_s * SR)
    drums = np.zeros((n, 2)); bass = np.zeros((n, 2))
    chords = np.zeros((n, 2)); arp = np.zeros((n, 2))
    guitar = np.zeros((n, 2)); strings = np.zeros((n, 2))
    brass = np.zeros((n, 2)); lead = np.zeros((n, 2)); piano = np.zeros((n, 2))
    vocal = np.zeros((n, 2))
    style = tr["style"]; root = tr["root"]
    female = tr["vox"] == "f"
    kick_hit = kick(1.0, style == "dark"); snare_hit = snare()
    clap_hit = clap(); hat_c = hat(False, 0.9); hat_o = hat(True, 0.8)
    crash_hit = crash(); shaker_hit = shaker()
    sung_cache = {}
    bar = 0
    for sec_name, bars, inten, vox_lines in SECTIONS:
        for b in range(bars):
            ci = (bar % 16)
            off = tr["chords"][ci]; minor = tr["minor"][ci] == "m"
            cm = chord_midis(root, off, minor)
            t0 = bar * bar_s; s0 = int(t0 * SR)
            full = inten > 0.6; is_chorus = inten >= 0.99
            if b == 0 and sec_name in ("chorus", "chorus2", "verse"):
                add(drums, crash_hit * inten, s0)
                add(drums, impact(0.7 * inten), s0)
            # drums
            if inten > 0.5:
                for beat in range(4):
                    add(drums, kick_hit * inten, s0 + int(beat * bar_s / 4 * SR))
                    if style == "dark" and is_chorus:
                        add(drums, kick_hit * 0.55, s0 + int((beat + 0.75) * bar_s / 4 * SR))
                for beat in (1, 3):
                    add(drums, snare_hit * inten, s0 + int(beat * bar_s / 4 * SR))
                    if is_chorus: add(drums, clap_hit * 0.7, s0 + int(beat * bar_s / 4 * SR))
                for st in range(16):
                    if st % 2 == 0:
                        add(drums, hat_c * (0.5 + 0.5 * inten), s0 + int(st * step_s * SR))
                    elif is_chorus or style in ("dark", "classic"):
                        add(drums, hat_c * 0.45, s0 + int(st * step_s * SR))
                    if st % 4 == 2:
                        add(drums, hat_o * inten, s0 + int(st * step_s * SR))
                    if st % 2 == 1:
                        add(drums, shaker_hit * inten, s0 + int(st * step_s * SR))
                if b == bars - 1 and sec_name in ("build", "verse", "break"):
                    for i, f in enumerate([196, 165, 147, 123]):
                        add(drums, tom(f, inten, -0.4 + i * 0.27),
                            s0 + int((12 + i) * step_s * SR))
                    add(drums, riser(bar_s, 0.8), s0)
            elif sec_name == "break":
                for beat in (0, 2):
                    add(drums, kick_hit * 0.7, s0 + int(beat * bar_s / 4 * SR))
                add(drums, snare_hit * 0.6, s0 + int(bar_s / 2 * SR))
            # bass: octave / driving / triplet patterns
            if inten > 0.5:
                bass_root = root + off
                if style == "triplet":
                    steps = [(i * 4 // 3, 0) for i in range(12)]
                    for st, _ in steps:
                        add(bass, bass_note(bass_root + 12, step_s * 1.3, inten, style),
                            s0 + int(st * step_s * SR))
                elif style == "dark" and is_chorus:
                    for st in range(16):
                        add(bass, bass_note(bass_root + 12 + (12 if st % 8 == 6 else 0),
                                            step_s * 0.95, inten * 0.9, style),
                            s0 + int(st * step_s * SR))
                else:
                    for st in range(0, 16, 2):
                        octv = 12 if (st // 2) % 2 else 0
                        add(bass, bass_note(bass_root + 12 + octv, step_s * 1.8,
                                            inten, style),
                            s0 + int(st * step_s * SR))
            # chords / pad / strings / brass
            if sec_name in ("intro", "break") or style == "sunrise":
                add(chords, supersaw_chord(cm, bar_s, inten * 0.8, stab=False), s0)
                add(strings, strings_chord([m + 12 for m in cm[:3]], bar_s, inten), s0)
            if full:
                for st in ([0, 6, 8, 14] if style != "sunrise" else [0, 8]):
                    add(chords, supersaw_chord(cm, step_s * 3, inten, stab=True),
                        s0 + int(st * step_s * SR))
            if is_chorus:
                for st in (0, 8):
                    add(brass, brass_stab([m + 12 for m in cm[:3]], step_s * 2.5, 0.8),
                        s0 + int(st * step_s * SR))
            # arp
            if inten > 0.55:
                arp_notes = [cm[0] + 12, cm[1] + 12, cm[2] + 12, cm[3] + 12,
                             cm[2] + 12, cm[1] + 12]
                for st in range(16):
                    add(arp, arp_note(arp_notes[st % len(arp_notes)], step_s * 1.6,
                                      inten * (0.85 if is_chorus else 0.6),
                                      -0.45 if st % 2 else 0.45),
                        s0 + int(st * step_s * SR))
            # piano (sunrise / break)
            if style == "sunrise" or sec_name == "break":
                for st in (0, 4, 8, 12):
                    add(piano, piano_note(cm[st // 4 % 4] + 12, bar_s / 3,
                                          inten * 0.8, -0.2 + st * 0.03),
                        s0 + int(st * step_s * SR))
            # guitar riff (palm-muted root chug + chord hits in chorus)
            if full and style != "sunrise":
                for st in range(0, 16, 2):
                    add(guitar, guitar_note(root + off + 12, step_s * 1.7,
                                            inten * 0.75, -0.38),
                        s0 + int(st * step_s * SR))
            if is_chorus:
                for st in (0, 8):
                    for m in cm[:3]:
                        add(guitar, guitar_note(m + 12, step_s * 4, 0.55, 0.38),
                            s0 + int(st * step_s * SR))
            # lead synth/guitar hook in intro/build/outro (melody, no vocal)
            if sec_name in ("intro", "build", "outro") and b % 2 == 0:
                for step, dur, semi in tr["melody"]:
                    note = root + 24 + semi
                    sig = (guitar_note(note, dur * step_s * 1.8, inten, 0.3, lead=True)
                           if style in ("dark", "classic")
                           else synth_lead(note, dur * step_s * 1.8, inten, 0.3))
                    add(lead, sig, s0 + int(step * step_s * SR))
            bar += 1
        # vocals for the section (each line = 2 bars)
        if vox_lines:
            sec_start_bar = bar - bars
            for li, line_idx in enumerate(vox_lines):
                if line_idx not in sung_cache:
                    sung_cache[line_idx] = sung_line(
                        ti, line_idx, tr["melody"], root, bar_s, female)
                sig = sung_cache[line_idx]
                start = int((sec_start_bar + li * 2) * bar_s * SR)
                add(vocal, stereo(sig, 0.0), start)
    # shout at final chorus start
    shout = load_mp3_mono(os.path.join(VOCAL_DIR,
                                       "shout_f.mp3" if female else "shout_m.mp3"))
    shout = pitch_shift(shout, 2 if female else -2)
    chorus2_bar = sum(s[1] for s in SECTIONS[:5])
    add(vocal, stereo(shout * 0.9, 0.0), int(chorus2_bar * bar_s * SR))

    # ---- mix
    # sidechain bass/chords to kick grid
    duck = np.ones(n)
    beat_samp = int(bar_s / 4 * SR)
    for pos in range(0, n, beat_samp):
        seg = min(int(0.16 * SR), n - pos)
        duck[pos:pos+seg] *= 1 - 0.38 * np.exp(-t_axis(seg) / 0.055)
    bass *= duck[:, None]; chords *= (0.75 + 0.25 * duck)[:, None]
    arp_fx = pingpong(arp, step_s * 3, 0.36, 0.22)
    lead_fx = pingpong(lead, step_s * 3, 0.34, 0.20)
    # vocal chain: EQ, compression, harmony, double, delay, reverb
    vox = filt(vocal, "hp", 90); vox = filt(vox, "peak", 3200, 0.9, 3.5)
    vox = filt(vox, "hshelf", 7500, 0.7, 2.5)
    vox = compressor(vox, 0.22, 3.5, 0.004, 0.14, 1.35)
    harm = np.stack([pitch_shift(vox[:, 0], 4), pitch_shift(vox[:, 1], 4)], axis=1)
    harm = harm[:n] if len(harm) >= n else np.vstack([harm, np.zeros((n - len(harm), 2))])
    double = np.vstack([np.zeros((int(0.013 * SR), 2)), vox])[:n]
    vox_mix = vox * 1.25 + harm * 0.25 + double * 0.15  # v1.9.14: drier, upfront
    vox_mix = pingpong(vox_mix, step_s * 3, 0.12, 0.05)  # was fb 0.30 wet 0.16
    vox_mix = reverb(vox_mix, 0.7, 0.06, predelay=0.04)  # was 1.5s wet 0.20
    mix = (drums * 0.95 + bass * 0.95 + chords * 0.9 + arp_fx * 0.8
           + guitar * 0.85 + strings * 0.8 + brass * 0.8 + lead_fx * 0.9
           + piano * 0.8 + vox_mix * (0.0 if os.environ.get('INSTRUMENTAL') else 1.05))
    mix = chorus(mix, wet=0.06)
    mix = reverb(mix, 0.9, 0.06)  # master was 1.25s wet 0.10
    # master EQ + bus compression + limiter + loudness
    mix = filt(mix, "hp", 28)
    mix = filt(mix, "lshelf", 95, 0.7, 2.0)
    mix = filt(mix, "peak", 320, 1.0, -1.6)
    mix = filt(mix, "hshelf", 8200, 0.7, 2.2)
    mix = compressor(mix, 0.42, 2.6, 0.004, 0.16, 1.25)
    # fade in/out for clean rotation crossfade
    fi = int(0.35 * SR); fo = int(1.1 * SR)
    mix[:fi] *= np.linspace(0, 1, fi)[:, None]
    mix[-fo:] *= np.linspace(1, 0, fo)[:, None]
    peak = np.max(np.abs(mix))
    rms = float(np.sqrt(np.mean(mix ** 2)))
    target_rms = 0.185
    gain = min(target_rms / max(rms, 1e-9), 0.89 / max(peak, 1e-9))
    mix = np.tanh(mix * gain * 1.12) / np.tanh(1.12) * 0.92
    mix = np.tanh(mix * 1.30 / 0.70) * 0.70  # v1.9.14 ceiling for true-peak headroom
    peak = float(np.max(np.abs(mix)))
    if peak > 0.70: mix *= 0.70 / peak
    return mix, TOTAL_BARS * bar_s

def encode(mix, ogg_path, mp3_path):
    raw = (np.clip(mix, -1, 1) * 32767).astype(np.int16).tobytes()
    for path, codec in [(ogg_path, ["-c:a", "libvorbis", "-q:a", "6"]),
                        (mp3_path, ["-c:a", "libmp3lame", "-b:a", "192k"])]:
        if not path: continue
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "s16le",
                        "-ar", str(SR), "-ac", "2", "-i", "-"] + codec + [path],
                       input=raw, check=True)

def loudness(path):
    out = subprocess.run(["ffmpeg", "-i", path, "-af",
                          "loudnorm=print_format=json", "-f", "null", "-"],
                         capture_output=True, text=True).stderr
    try:
        j = json.loads(out[out.rindex("{"):out.rindex("}") + 1])
        return float(j["input_i"]), float(j["input_tp"])
    except Exception:
        return None, None

def main():
    preview_dir = None
    if "--preview-dir" in sys.argv:
        preview_dir = sys.argv[sys.argv.index("--preview-dir") + 1]
        os.makedirs(preview_dir, exist_ok=True)
    os.makedirs(ASSET_DIR, exist_ok=True)
    report = []
    for ti, tr in enumerate(TRACKS):
        mix, dur = render_track(ti, tr)
        suffix = "_inst" if os.environ.get("INSTRUMENTAL") else ""
        ogg = os.path.join(ASSET_DIR, f"track{ti}{suffix}.ogg")
        mp3 = os.path.join(preview_dir, f"MT09-Eurobeat-{ti+1}{suffix}-"
                           + tr["title"].replace(" ", "-").replace(",", "") + ".mp3") \
            if preview_dir else None
        encode(mix, ogg, mp3)
        lufs, tp = loudness(ogg)
        info = dict(track=ti, title=tr["title"], bpm=tr["bpm"],
                    duration_s=round(len(mix) / SR, 2),
                    ogg_bytes=os.path.getsize(ogg),
                    peak=round(float(np.max(np.abs(mix))), 3),
                    rms=round(float(np.sqrt(np.mean(mix ** 2))), 3),
                    lufs=lufs, true_peak=tp, preview=mp3)
        report.append(info); print(json.dumps(info))
    with open(os.path.join(os.path.dirname(__file__), "soundtrack-report.json"), "w") as f:
        json.dump(report, f, indent=1)

if __name__ == "__main__":
    main()
