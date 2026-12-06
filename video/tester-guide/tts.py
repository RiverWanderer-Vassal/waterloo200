import sys, soundfile as sf
from kokoro_onnx import Kokoro
k = Kokoro("/tmp/tts/kokoro.onnx", "/tmp/tts/voices.bin")
voice = sys.argv[1]
for line in open(sys.argv[2], encoding="utf-8"):
    if "|" not in line: continue
    sid, text = line.rstrip("\n").split("|", 1)
    s, sr = k.create(text, voice=voice, speed=0.97, lang="en-gb")
    sf.write(f"/tmp/vid/nar/{sid}.wav", s, sr)
    print(sid, round(len(s)/sr, 2))
