#!/usr/bin/env python3
"""Builds the 3-minute demo video from rendered app screens, Piper narration and ffmpeg.

    python3 scripts/demo-video/compose.py --frames <dir> --dash <dir> --piper <piper binary> \
        --voice <voice.onnx> --out demo.mp4
    python3 scripts/demo-video/compose.py --frames <dir> --dash <dir> --audio-dir <dir> --out demo.mp4
    python3 scripts/demo-video/compose.py --print-script   # the narration, one JSON entry per scene

With --audio-dir, the narration comes from say01.mp3 (or .wav) ... say13.mp3 in that folder,
for example recorded with another text-to-speech service, instead of Piper.

--frames holds the PNGs written by DemoFramesTest (s01-teacher.png, s01-a.png, ...).
--dash holds dashboard screenshots: before.png, after-en.png, after-bn.png.
Needs Pillow and ffmpeg. See scripts/demo-video/make-video.sh for the whole pipeline.
"""
import argparse
import json
import subprocess
import wave
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

W, H = 1920, 1080
BG = (241, 243, 246)
INK = (30, 35, 42)
MUTED = (96, 104, 116)
ACCENT = (26, 92, 150)
BANNER = (255, 224, 130)
FONT_DIR = Path("/usr/share/fonts/truetype/dejavu")


def font(size, bold=False, mono=False):
    name = "DejaVuSansMono-Bold.ttf" if mono else ("DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf")
    return ImageFont.truetype(str(FONT_DIR / name), size)


# Each scene: a headline for the caption strip, the narration, and the shots shown while it plays.
# A shot is (weight, layout). Layouts: ("three", teacher, a, b, focus) / ("dash", teacher, dashboard) / ("title", ...).
SCENES = [
    dict(
        head="Practice Pal · offline-first maths practice for Class IX",
        say="This is Practice Pal, an offline-first learning app for Class nine students on low-cost Android phones. "
            "These screens are rendered from the app's own code on a computer, following the three-minute demo script. "
            "Three phones: one teacher phone and two shared student phones, all in airplane mode with only Bluetooth and Wi-Fi on.",
        shots=[(1, ("title",)), (2, ("three", "s01-teacher", "s01-a", "s01-b", None))],
    ),
    dict(
        head="1 · The teacher starts a 5-question, 10-minute quiz",
        say="The teacher picks five questions and starts a ten-minute quiz. "
            "The quiz goes to both student phones over Nearby Connections. There is no internet.",
        shots=[(3, ("three", "s02-teacher", "s01-a", "s01-b", {"teacher"})), (2, ("three", "s03-teacher", "s01-a", "s01-b", {"teacher"}))],
    ),
    dict(
        head="2 · Students sign in by scanning their printed QR cards",
        say="Students sign in by scanning a printed QR card. The card holds a signed token. "
            "Each student's work is kept in their own encrypted database, so on a shared phone nobody sees anyone else's answers.",
        shots=[(1, ("three", "s03-teacher", "s03-a", "s03-b", {"a", "b"}))],
    ),
    dict(
        head="2 · Ananya works in Bengali, Rahul in English",
        say="Ananya uses the app in Bengali, and Rahul uses it in English. Both start the quiz.",
        shots=[(1, ("three", "s04-teacher", "s04-a", "s04-b", {"a", "b"}))],
    ),
    dict(
        head="2 · Every answer is saved the moment it is chosen",
        say="Every answer is written to the phone's database the moment it is chosen. Rahul is on question three.",
        shots=[(1, ("three", "s05-teacher", "s05-a", "s05-b", {"a", "b"}))],
    ),
    dict(
        head="3 · Rahul's app is force-closed mid-quiz, then reopened",
        say="Now Rahul's app is forcibly closed, so nothing in memory survives. "
            "He opens it again, and the quiz continues on question three. "
            "The timer kept running from the teacher's start time, so changing the phone's clock cannot buy extra minutes.",
        shots=[(1, ("three", "s05-teacher", "s05-a", "s05-b", {"b"})), (1, ("three", "s05-teacher", "s05-a", "killed", {"b"})),
               (2.4, ("three", "s05-teacher", "s06-a", "s06-b", {"b"}))],
    ),
    dict(
        head="4 · Results reach the teacher phone over Nearby, with no internet",
        say="Both students submit. The results travel back to the teacher phone over Nearby, still with no internet. "
            "Ananya scored five out of five, and Rahul three out of five.",
        shots=[(1, ("three", "s05-teacher", "s07-a", "s07-b", {"a", "b"})), (2, ("three", "s08-teacher", "s08-a", "s08-b", {"teacher"}))],
    ),
    dict(
        head="5 · Today's practice: the model picks her weakest topic",
        say="Ananya opens today's practice. The learner model on the phone picks her weakest topic, linear equations, "
            "and an item of middle difficulty. Her answer is wrong.",
        shots=[(1.2, ("three", "s08-teacher", "s09-a", "s09-b", {"a"})), (1, ("three", "s08-teacher", "s10-a", "s09-b", {"a"}))],
    ),
    dict(
        head="5 · The three-step hint ladder",
        say="So she gets the hint ladder, one step at a time: a prompt to rethink, a reminder of the idea, and then a worked step. "
            "The full solution is only offered after all three hints.",
        shots=[(1, ("three", "s08-teacher", "s11-a", "s09-b", {"a"})), (1, ("three", "s08-teacher", "s12-a", "s09-b", {"a"}))],
    ),
    dict(
        head="5 · Mastery 30% → 18%, so the next item is easier",
        say="Her mastery estimate for linear equations falls from thirty percent to eighteen, "
            "so the next item is easier: difficulty minus one, down from zero. There is no ranking, only her own progress.",
        shots=[(1, ("three", "s08-teacher", "s13-a", "s09-b", {"a"}))],
    ),
    dict(
        head="6 · The teacher phone syncs over a slow network (50 kbit/s)",
        say="Back in range of a network, the teacher phone joins a slow connection, throttled to fifty kilobits per second. "
            "Its outbox goes up in small compressed chunks that can resume if the connection drops.",
        shots=[(1, ("dash", "s14-teacher", "before")), (1, ("dash", "s15-teacher", "before")), (1.2, ("dash", "s16-teacher", "before"))],
    ),
    dict(
        head="6 · The class dashboard updates: mastery by topic and submissions",
        say="The web dashboard updates with class mastery by topic and submissions per quiz, "
            "computed on the server with the same learner model as the phones. It works in Bengali and English too.",
        shots=[(1.4, ("dash", "s16-teacher", "after-en")), (1, ("dash", "s16-teacher", "after-bn"))],
    ),
    dict(
        head="Practice Pal · sample content for a demo",
        say="Practice Pal: quizzes, practice and hints that work in the classroom with no internet, on the phones schools already have.",
        shots=[(1, ("end",))],
    ),
]

PHONE_LABELS = {
    "teacher": ("Teacher phone", "Teacher mode"),
    "a": ("Student phone 1", "Ananya · Bengali"),
    "b": ("Student phone 2", "Rahul · English"),
}


def synth(piper, voice, text, out):
    subprocess.run([piper, "--model", voice, "--output_file", str(out), "--sentence_silence", "0.25"],
                   input=text.encode(), check=True, capture_output=True)
    with wave.open(str(out)) as w:
        return w.getnframes() / w.getframerate()


def duration(path):
    out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", str(path)],
                         check=True, capture_output=True, text=True).stdout
    return float(out.strip())


def recorded(audio_dir, n):
    for ext in ("mp3", "wav", "m4a"):
        p = Path(audio_dir) / f"say{n:02d}.{ext}"
        if p.exists():
            return p
    raise SystemExit(f"missing narration for scene {n}: say{n:02d}.mp3 in {audio_dir}")


def rounded(img, radius):
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, img.size[0] - 1, img.size[1] - 1], radius, fill=255)
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def killed_screen(size):
    img = Image.new("RGB", size, (18, 20, 24))
    d = ImageDraw.Draw(img)
    d.text((size[0] // 2, size[1] // 2 - 40), "App force-closed", font=font(44, True), fill=(235, 238, 242), anchor="mm")
    d.text((size[0] // 2, size[1] // 2 + 30), "swiped away from Recent apps", font=font(28), fill=(160, 168, 178), anchor="mm")
    d.text((size[0] // 2, size[1] // 2 + 120), "… reopened", font=font(32, True), fill=(255, 214, 102), anchor="mm")
    return img


class Composer:
    def __init__(self, frames, dash):
        self.frames, self.dash = Path(frames), Path(dash)

    def screen(self, name):
        if name == "killed":
            return killed_screen((720, 1440))
        return Image.open(self.frames / f"{name}.png").convert("RGB")

    def phone(self, canvas, cx, top, name, role, dim):
        sw, sh = 336, 672
        scr = self.screen(name).resize((sw, sh), Image.LANCZOS)
        bez = 14
        body = Image.new("RGB", (sw + 2 * bez, sh + 2 * bez + 24), (28, 30, 34))
        body.paste(scr, (bez, bez + 12))
        body = rounded(body, 38)
        shadow = Image.new("RGBA", (body.size[0] + 40, body.size[1] + 40), (0, 0, 0, 0))
        ImageDraw.Draw(shadow).rounded_rectangle([20, 26, body.size[0] + 20, body.size[1] + 22], 40, fill=(0, 0, 0, 70))
        shadow = shadow.filter(ImageFilter.GaussianBlur(10))
        x = cx - body.size[0] // 2
        canvas.alpha_composite(shadow, (x - 20, top - 20))
        canvas.alpha_composite(body, (x, top))
        if dim:
            veil = Image.new("RGBA", body.size, (241, 243, 246, 150))
            canvas.alpha_composite(Image.composite(veil, Image.new("RGBA", body.size, (0, 0, 0, 0)), body.split()[3]), (x, top))
        d = ImageDraw.Draw(canvas)
        title, sub = PHONE_LABELS[role]
        col = MUTED if dim else INK
        d.text((cx, top - 74), title, font=font(26, True), fill=col, anchor="mm")
        d.text((cx, top - 44), sub, font=font(21), fill=col, anchor="mm")
        d.text((cx, top - 16), "✈ Airplane mode · Bluetooth + Wi-Fi on", font=font(17), fill=(110, 118, 130) if dim else ACCENT, anchor="mm")

    def chrome(self, canvas, head, number, total):
        d = ImageDraw.Draw(canvas)
        d.rectangle([0, 0, W, 72], fill=(255, 255, 255))
        d.line([0, 72, W, 72], fill=(220, 224, 230), width=2)
        d.text((40, 36), "Practice Pal", font=font(30, True), fill=ACCENT, anchor="lm")
        d.text((262, 38), "3-minute demo", font=font(24), fill=MUTED, anchor="lm")
        d.rounded_rectangle([W - 260, 18, W - 40, 54], 18, fill=BANNER)
        d.text((W - 150, 36), "Sample content", font=font(20, True), fill=(92, 64, 0), anchor="mm")
        d.rectangle([0, H - 112, W, H], fill=(22, 27, 34))
        d.text((40, H - 70), head, font=font(34, True), fill=(255, 255, 255), anchor="lm")
        d.text((40, H - 28), "Phone screens are rendered from the app's code and data flow on a computer (Robolectric), "
               "not filmed on phones. Dashboard: live local server.", font=font(17), fill=(165, 173, 184), anchor="lm")
        d.text((W - 40, H - 70), f"{number}/{total}", font=font(22), fill=(165, 173, 184), anchor="rm")

    def render(self, layout, head, number, total):
        canvas = Image.new("RGBA", (W, H), BG + (255,))
        kind = layout[0]
        top = 190
        if kind == "three":
            _, t, a, b, focus = layout
            for cx, name, role in [(380, t, "teacher"), (960, a, "a"), (1540, b, "b")]:
                self.phone(canvas, cx, top, name, role, dim=focus is not None and role not in focus)
        elif kind == "dash":
            _, t, dash = layout
            self.phone(canvas, 330, top, t, "teacher", dim=False)
            img = Image.open(self.dash / f"{dash}.png").convert("RGB").crop((0, 0, 1000, 740))
            img = img.resize((990, 733), Image.LANCZOS)
            framed = Image.new("RGB", (1014, 781), (52, 56, 64))
            framed.paste(img, (12, 36))
            dd = ImageDraw.Draw(framed)
            for i, c in enumerate([(237, 106, 94), (245, 191, 79), (98, 197, 84)]):
                dd.ellipse([16 + i * 22, 12, 30 + i * 22, 26], fill=c)
            dd.text((507, 19), "lms-demo dashboard · laptop browser", font=font(16), fill=(200, 205, 212), anchor="mm")
            framed = rounded(framed, 14)
            d = ImageDraw.Draw(canvas)
            d.text((1250, top - 74), "Class dashboard (web)", font=font(26, True), fill=INK, anchor="mm")
            d.text((1250, top - 44), "Before and after the teacher phone syncs" if dash == "before" else "After the sync", font=font(21), fill=INK, anchor="mm")
            canvas.alpha_composite(framed, (743, top - 16))
        elif kind == "title":
            d = ImageDraw.Draw(canvas)
            d.text((W // 2, 400), "Practice Pal", font=font(110, True), fill=ACCENT, anchor="mm")
            d.text((W // 2, 520), "Offline-first maths practice for Class IX on low-cost Android phones", font=font(38), fill=INK, anchor="mm")
            d.text((W // 2, 600), "Teacher phone + two shared student phones · airplane mode · Bengali and English", font=font(28), fill=MUTED, anchor="mm")
        elif kind == "end":
            d = ImageDraw.Draw(canvas)
            d.text((W // 2, 360), "Practice Pal", font=font(96, True), fill=ACCENT, anchor="mm")
            lines = ["Quiz on three phones in airplane mode, over Nearby", "Force-close and resume on the same question",
                     "Practice that adapts, with a three-step hint ladder", "Slow-network sync to a class dashboard",
                     "Bengali and English on every screen"]
            for i, line in enumerate(lines):
                d.text((W // 2, 480 + i * 56), "✓  " + line, font=font(34), fill=INK, anchor="mm")
        self.chrome(canvas, head, number, total)
        return canvas.convert("RGB")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--frames")
    ap.add_argument("--dash")
    ap.add_argument("--piper")
    ap.add_argument("--voice")
    ap.add_argument("--audio-dir", help="use say01.mp3 ... from this folder instead of Piper")
    ap.add_argument("--print-script", action="store_true", help="print the narration as JSON and stop")
    ap.add_argument("--work", default="demo-video-work")
    ap.add_argument("--out", default="practice-pal-demo.mp4")
    ap.add_argument("--gap", type=float, default=1.4, help="seconds of quiet after each scene's narration")
    args = ap.parse_args()
    if args.print_script:
        print(json.dumps([{"scene": n, "file": f"say{n:02d}.mp3", "text": sc["say"]} for n, sc in enumerate(SCENES, 1)],
                         indent=2, ensure_ascii=False))
        return
    if not (args.frames and args.dash):
        ap.error("--frames and --dash are required")
    if not args.audio_dir and not (args.piper and args.voice):
        ap.error("give --audio-dir, or --piper and --voice")

    work = Path(args.work)
    work.mkdir(parents=True, exist_ok=True)
    comp = Composer(args.frames, args.dash)
    concat, audio_parts, timeline, t = [], [], [], 0.0
    for n, scene in enumerate(SCENES, 1):
        if args.audio_dir:
            wav = recorded(args.audio_dir, n)
            speech = duration(wav)
        else:
            wav = work / f"say{n:02d}.wav"
            speech = synth(args.piper, args.voice, scene["say"], wav)
        length = speech + args.gap + (0.4 if n == 1 else 0)
        audio_parts.append((wav, length))
        total_w = sum(w for w, _ in scene["shots"])
        for k, (w, layout) in enumerate(scene["shots"]):
            png = work / f"f{n:02d}{k}.png"
            comp.render(layout, scene["head"], n, len(SCENES)).save(png)
            concat.append((png, length * w / total_w))
        timeline.append({"scene": n, "start": round(t, 2), "seconds": round(length, 2), "head": scene["head"]})
        t += length

    with open(work / "video.txt", "w") as f:
        for png, dur in concat:
            f.write(f"file '{png.resolve()}'\nduration {dur:.3f}\n")
        f.write(f"file '{concat[-1][0].resolve()}'\n")
    # Pad each narration clip with silence to its scene length, then join.
    padded = []
    for i, (wav, length) in enumerate(audio_parts):
        p = work / f"pad{i:02d}.wav"
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(wav), "-af", f"apad=whole_dur={length:.3f}",
                        "-ar", "44100", "-ac", "1", str(p)], check=True)
        padded.append(p)
    with open(work / "audio.txt", "w") as f:
        for p in padded:
            f.write(f"file '{p.resolve()}'\n")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error",
                    "-f", "concat", "-safe", "0", "-i", str(work / "video.txt"),
                    "-f", "concat", "-safe", "0", "-i", str(work / "audio.txt"),
                    "-vf", "fps=25,format=yuv420p", "-c:v", "libx264", "-preset", "medium", "-crf", "22",
                    "-af", "loudnorm=I=-16:TP=-1.5:LRA=11", "-ar", "44100", "-c:a", "aac", "-b:a", "128k", "-shortest", "-movflags", "+faststart", args.out], check=True)
    (work / "timeline.json").write_text(json.dumps({"total_seconds": round(t, 2), "scenes": timeline}, indent=2))
    print(json.dumps({"total_seconds": round(t, 2)}))


if __name__ == "__main__":
    main()
