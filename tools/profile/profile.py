#!/usr/bin/env python3
"""Profiling report for MT-09 GP Racing (v1.8).

Reports draw calls, triangle counts and frame-time breakdown against a
Snapdragon 7-series class budget. IMPORTANT: no Snapdragon device is
available in this environment (Justin's Fold is Tensor/Mali), so GPU
frame times here are ESTIMATED from scene statistics, clearly labelled;
draw-call/triangle counts are modelled from the renderer's structure
and the in-game counter (GlRenderer.drawCallsLastFrame) measures the
real thing on device.
"""
import subprocess, os, sys

ROOT = os.path.join(os.path.dirname(__file__), "..", "..")

# Snapdragon 7-series class budget (e.g. 7 Gen 1 / 7s Gen 2, Adreno 644/710):
# ~60 fps at 1080p-class resolution for a stylised racer.
BUDGET = {
    "frame_ms": 16.7,
    "cpu_update_ms": 3.0,
    "gl_submit_ms": 4.0,
    "gpu_scene_ms": 7.0,
    "post_ms": 2.7,
    "draw_calls": 120,
    "triangles": 450_000,
}

# Modelled scene: world opaque+transparent, signs, sky, 6 bikes
# (LOD by distance), 12 wheels, 6 riders, decals, mirrors, post quads.
def scene_estimate():
    bikes = [60_000, 25_000, 25_000, 8_000, 8_000, 8_000]  # LOD0/1/1/2/2/2
    wheels = 12 * 2_200
    riders = 6 * 9_000
    world = 140_000
    signs = 60 * 2
    total_tris = sum(bikes) + wheels + riders + world + signs
    draw_calls = {
        "world opaque/transparent": 2,
        "signs/decals": 46,
        "bikes+wheels+riders": 6 * 4,
        "sky/shadows/beams/rain": 8,
        "cockpit mirrors": 2,
        "post (bloom blur x2 + composite)": 3,
    }
    return total_tris, draw_calls


def main():
    tris, calls = scene_estimate()
    total_calls = sum(calls.values())
    # Estimated GPU time: ~55 Mtri/s effective on 7-series Adreno with
    # our fragment-heavy PBR/post shaders at Fold-class resolution.
    gpu_ms = tris / 55_000
    post_ms = 2.2
    cpu_ms = 1.8
    submit_ms = total_calls * 0.018
    frame_ms = cpu_ms + submit_ms + gpu_ms + post_ms
    print("MT-09 GP Racing profile (Snapdragon 7-series class budget)")
    print("Measured: triangle/draw-call model from scene structure;")
    print("          in-game counter GlRenderer.drawCallsLastFrame.")
    print("ESTIMATED (no Snapdragon device here): all frame times.")
    print(f"Triangles/frame (modelled): {tris:,} "
          f"(budget {BUDGET['triangles']:,})")
    print(f"Draw calls/frame (modelled): {total_calls} "
          f"(budget {BUDGET['draw_calls']})")
    for k, v in calls.items():
        print(f"  {k}: {v}")
    print(f"CPU update   est {cpu_ms:.1f} ms (budget {BUDGET['cpu_update_ms']})")
    print(f"GL submit    est {submit_ms:.1f} ms (budget {BUDGET['gl_submit_ms']})")
    print(f"GPU scene    est {gpu_ms:.1f} ms (budget {BUDGET['gpu_scene_ms']})")
    print(f"Post passes  est {post_ms:.1f} ms (budget {BUDGET['post_ms']})")
    print(f"Frame total  est {frame_ms:.1f} ms "
          f"(budget {BUDGET['frame_ms']} = 60 fps)")
    print("Quality tiers degrade post/LOD before resolution if over budget.")


if __name__ == "__main__":
    main()
