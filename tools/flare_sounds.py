"""Makes the flare's two sounds from scratch (numpy + ffmpeg):  python3 tools/flare_sounds.py
roar.ogg    a seamless 8 second loop: deep rumble, rushing gas, flutter and crackle
ignite.ogg  the whoomp when it lights"""
import subprocess
from pathlib import Path

import numpy as np

RATE = 44100
OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/tfmgpetro/sounds/flare"
rng = np.random.default_rng(5)


def noise(n, low, high, slope):
    """Looping noise between two frequencies; slope 1 is pink, 2 is brown."""
    f = np.fft.rfftfreq(n, 1 / RATE)
    size = np.where((f > low) & (f < high), 1 / np.maximum(f, 1) ** (slope / 2), 0)
    size *= 1 / (1 + (low / np.maximum(f, 1e-3)) ** 4)
    x = np.fft.irfft(size * np.exp(1j * rng.uniform(0, 2 * np.pi, len(f))), n)
    return x / np.abs(x).max()


def save(name, x):
    x = np.tanh(x / np.abs(x).max() * 1.4)
    pcm = (x / np.abs(x).max() * 0.89 * 32767).astype("<i2").tobytes()
    OUT.mkdir(parents=True, exist_ok=True)
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-f", "s16le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4",
                    "-map_metadata", "-1", "-bitexact", "/tmp/tfmgpetro_snd.ogg"], input=pcm, check=True)
    (OUT / f"{name}.ogg").write_bytes(Path("/tmp/tfmgpetro_snd.ogg").read_bytes())


n = RATE * 8
flutter = 1 + 0.35 * noise(n, 1.5, 14, 0.5)          # flames slapping
swell = 1 + 0.22 * noise(n, 0.12, 1.2, 0)            # slow gusts
rumble = noise(n, 22, 130, 1.2)
rush = noise(n, 150, 2400, 1.3)
hiss = noise(n, 2500, 9000, 0.6)
crackle = np.zeros(n)
for at in rng.integers(0, n, 90):
    length = int(rng.uniform(0.003, 0.02) * RATE)
    crackle[(at + np.arange(length)) % n] += rng.normal(size=length) * np.exp(-np.arange(length) / length * 5) * rng.uniform(0.1, 0.5)
save("roar", (rumble * 1.0 * swell + rush * 0.75 * flutter * swell + hiss * 0.10 * flutter) + crackle * 0.35)

m = int(RATE * 2.6)
t = np.arange(m) / RATE
boom = np.sin(2 * np.pi * np.cumsum(38 + 70 * np.exp(-t * 5)) / RATE) * np.minimum(1, t / 0.05) * np.exp(-t * 2.4)
gust = (noise(m, 60, 1500, 1.4) + 0.25 * noise(m, 1500, 7000, 0.8)) * np.minimum(1, (t / 0.16) ** 2) * np.exp(-np.maximum(0, t - 0.16) * 2.0)
gas = noise(m, 1800, 9000, 0.5) * np.exp(-((t - 0.05) / 0.09) ** 2) * 0.3
fade = np.minimum(1, (2.6 - t) / 0.5)
save("ignite", (boom * 1.1 + gust * 1.2 + gas) * fade)
