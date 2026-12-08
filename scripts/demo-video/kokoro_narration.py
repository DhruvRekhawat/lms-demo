#!/usr/bin/env python3
"""Records the demo narration with Kokoro's Indian male voice (open-source, runs on CPU).

    pip install kokoro-onnx soundfile
    # model files: kokoro-v1.0.onnx and voices-v1.0.bin from the kokoro-onnx GitHub release "model-files-v1.0"
    python3 scripts/demo-video/kokoro_narration.py --model kokoro-v1.0.onnx --voices voices-v1.0.bin --out <dir>
    python3 scripts/demo-video/compose.py --frames ... --dash ... --audio-dir <dir>

hm_omega is one of Kokoro's Hindi male voices; reading English with British-English phonemes gives
an Indian English accent. Writes say01.wav ... say13.wav, one per scene of compose.py.
"""
import argparse
import json
import subprocess
import sys
from pathlib import Path

import soundfile as sf
from kokoro_onnx import Kokoro


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--voices", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--voice", default="hm_omega")
    ap.add_argument("--lang", default="en-gb")
    ap.add_argument("--speed", type=float, default=0.95)
    args = ap.parse_args()

    script = json.loads(subprocess.run([sys.executable, str(Path(__file__).with_name("compose.py")), "--print-script"],
                                       check=True, capture_output=True, text=True).stdout)
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    tts = Kokoro(args.model, args.voices)
    for scene in script:
        audio, rate = tts.create(scene["text"], voice=args.voice, speed=args.speed, lang=args.lang)
        path = out / f"say{scene['scene']:02d}.wav"
        sf.write(path, audio, rate)
        print(f"{path}: {len(audio) / rate:.1f}s")


if __name__ == "__main__":
    main()
