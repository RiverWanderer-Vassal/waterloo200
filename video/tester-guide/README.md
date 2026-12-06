# Tester guide video

A 4-minute video (v0.34.14) for testers: starting a game, the bar and beginner help, views, a rules-enforced Tactical Action
and Battle, taking moves back, the solitaire bot, game logs, and reporting with Help > Report an issue or request (logs attached) and the test report offered when a game closes.
Recorded from the real module (v0.34.14) in Vassal 3.8.4 on a virtual screen; narration by a synthetic British
voice (Kokoro, voice `bf_emma`); English captions as a subtitle track and as the `.srt` here.

The finished video is not in git (36 MB): it is in iCloud `Claude Vassal Development/Waterloo200/Video/`, with the
captions. Script and shot list: the Claude Doc "Waterloo 200 Vassal module: tester video script".

## Files
| File | What it does |
|---|---|
| `scenes.txt` | the narration, one line per scene (`sNN|text`) |
| `tts.py` | speaks each line to `/tmp/vid/nar/sNN.wav` (kokoro-onnx; model files from its GitHub release) |
| `Drive.java` | starts Vassal's Player in-process and takes commands on localhost:7777 (find and click Swing items by text, glide the mouse, drag, keys, map positions of pieces, Engine actions) |
| `d.py` | sends commands to the driver |
| `launch.sh`, `wizard.cmd` | start Vassal on the virtual screen `:99` with a throwaway home `/Users/Tester`; the start wizard |
| `shoot.sh` | records every take with ffmpeg (x11grab, 1920x1080, 30 fps) into `/tmp/vid/takes` |
| `help.js` | records the Help page scrolling (Playwright) |
| `edit.py` | cuts the takes to the narration (up to 1.5x speed), titles, captions, loudness; writes `final.mp4` |

## Remaking it
Copy these files to `/tmp/drv`, compile `Drive.java` against Vassal's lib, start `Xvfb :99`, then
`VMOD=<module.vmod> /tmp/drv/shoot.sh`, `node help.js`, `python3 tts.py bf_emma scenes.txt` and `python3 edit.py`.
Deployment is random, so a take may differ; check each take's frames before cutting. Never send a report from the
video: the reporting scenes end with Cancel and "Don't send".
