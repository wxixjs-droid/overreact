"""Build the client voice bank from locally downloaded Amitaro recordings.

Source and licensing details are in release/NOTICES.md. The original WAVs
remain in .work/voices and are not distributed as individual assets.
"""
import json
from pathlib import Path
import struct
import subprocess
import zlib

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
INPUT = ROOT / ".work/voices"
OUTPUT = ROOT / "src/main/resources"
SOUNDS = OUTPUT / "assets/overreact/sounds.json"
RATE = 44100
TSUNDERE = {
    "anger": ["urusai_02", "moushiranai_01", "nandedayo_01"],
    "awkwardness": ["etto_01", "ehe_01"],
    "surprise": ["ee_02", "ee_05"],
    "gloom": ["aaa_01", "doushite_01", "mouyadaa_01"],
    "confusion": ["are_02", "aree_01", "arere_01"],
    "baka": ["baka_01"],
    "affection": ["ufufu_01", "kawaii_01"],
    "joy": ["yattaa_05", "yattaa_01"],
    "panic": ["kya_01", "yabai_01"],
}

PRESETS = {
    "tsundere": TSUNDERE,
    "shy": {
        "anger": ["nmou_01", "okoruyo_01"],
        "awkwardness": ["eeto_01", "chochottoo_01"],
        "surprise": ["ee_03", "ee_04"],
        "gloom": ["shun_01", "kusun_01", "doushiyou_04"],
        "confusion": ["are_03", "aree_01"],
        "baka": ["baka_02"],
        "affection": ["ufufu_02", "ehehe_01"],
        "joy": ["yatta_01", "yattane_03"],
        "panic": ["hya_02", "yaba_02"],
    },
    "genki": {
        "anger": ["kora_03", "anonee_01"],
        "awkwardness": ["tahaha_01", "ehehe_02"],
        "surprise": ["uwaa_02", "sugoi_01"],
        "gloom": ["shonbori_02", "majikaa_02", "moudame_01"],
        "confusion": ["naninani_03", "nanikore_01"],
        "baka": ["baka_01"],
        "affection": ["suteki_02", "kawaii_01"],
        "joy": ["yattaa_02", "yattaa_05"],
        "panic": ["abunai_02", "yababababa_01"],
    },
    "cool": {
        "anger": ["kora_07", "fun_06"],
        "awkwardness": ["e_01", "etto_01"],
        "surprise": ["oo_05", "haa_11"],
        "gloom": ["zannen_01", "haa_05", "aaa_01"],
        "confusion": ["nn_06", "douiukoto_01"],
        "baka": ["baka_02"],
        "affection": ["fufu_03", "ufufu_01"],
        "joy": ["yoshi_01", "yattane_03"],
        "panic": ["abunai_01", "yabai_01"],
    },
}


def ffmpeg(args, data=None):
    return subprocess.check_output(["ffmpeg", "-v", "error", *args, "-"], input=data)


def encode(name):
    samples = ffmpeg(["-i", str(INPUT / (name + ".wav")), "-ac", "1", "-ar", str(RATE), "-f", "f32le"])
    y = np.frombuffer(samples, dtype="<f4").astype(float)
    y -= y.mean()
    # Leave space for consonants and soft breaths on both sides.
    voiced = np.flatnonzero(abs(y) > max(abs(y)) * .014)
    y = y[max(0, voiced[0]-int(.04*RATE)):voiced[-1]+int(.10*RATE)]
    y[:100] *= np.linspace(0, 1, 100)
    y[-660:] *= np.linspace(1, 0, 660)
    # Match the active portions without amplifying pauses between words.
    power = np.mean(y[:len(y)//441*441].reshape(-1, 441)**2, axis=1)
    rms = np.sqrt(np.mean(power[power > power.max()*.012]))
    y *= .125 / rms
    y = .83 * np.tanh(y/.83)
    ogg = ffmpeg(["-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-",
                  "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "6", "-f", "ogg"],
                 y.astype("<f4").tobytes())
    decoded = np.frombuffer(ffmpeg(["-i", "-", "-f", "f32le"], ogg), dtype="<f4")
    assert len(decoded) > RATE*.15 and .15 < max(abs(decoded)) < .98
    print(name, round(len(decoded)/RATE, 3), round(max(abs(decoded)), 3))
    return ogg


def main():
    sounds = json.loads(SOUNDS.read_text(encoding="utf-8"))
    sounds = {name: sounds[name] for name in TSUNDERE}
    cues = {}
    manifest = {}
    for preset, reactions in PRESETS.items():
        assert reactions.keys() == TSUNDERE.keys() and len(reactions["gloom"]) == 3
        manifest[preset] = {}
        for reaction, takes in reactions.items():
            bucket = manifest[preset][reaction] = []
            for name in takes:
                bucket.append(cues.setdefault(name, f"voice/{len(cues):02d}"))

    bank = bytearray(b"ORV1")
    bank += struct.pack(">H", len(cues))
    for name, path in cues.items():
        ogg = encode(name)
        bank += struct.pack(">H", len(path)) + path.encode("ascii")
        bank += struct.pack(">I", len(ogg)) + ogg
        sounds[path] = {"sounds": [{"name": "overreact:" + path, "attenuation_distance": 12}]}
    (OUTPUT / "overreact-voices.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    (OUTPUT / "overreact.vbank").write_bytes(zlib.compress(bank, level=9))
    SOUNDS.write_text(json.dumps(sounds, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
