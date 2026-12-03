"""The game's Discord picture (the asset `waterloo200` in the shared "Vassal" Discord application; DiscordStatus.ASSET).

Mark, 3 Dec 2026: "i will need a suitably sized icon (box covered derived) for the game (png)". Made from the box cover
(splash.jpg in the publisher's art, the same picture as the box on BoardGameGeek): the title band over the field with
Napoleon, square, in the cover's black frame, 1024 x 1024 (Discord: 1024 x 1024 recommended, 512 minimum). The pixels are
only cropped and resized, never redrawn. The art is the publisher's, so the PNG stays out of git (docs/copyright.md);
it is kept in the project's files (waterloo200/discord/) and in the delivery folder (Discord/).

Usage: python3 src/discord_icon.py [art dir, default art-private] [out file, default out/waterloo200.png]
"""
import sys
from PIL import Image


def icon(splash):
    s = Image.open(splash).convert("RGB")           # 525 x 371
    title = s.crop((18, 12, 505, 59))                # the yellow "WATERLOO 200" band
    w = title.width
    gap = 6
    fh = w - title.height - gap
    fw = round(282 * w / fh)
    field = s.crop((38, 68, 38 + fw, 350)).resize((w, fh), Image.LANCZOS)   # Napoleon to the sun
    c = Image.new("RGB", (w, w), (0, 0, 0))
    c.paste(title, (0, 0))
    c.paste(field, (0, title.height + gap))
    framed = Image.new("RGB", (w + 32, w + 32), (0, 0, 0))
    framed.paste(c, (16, 16))
    return framed.resize((1024, 1024), Image.LANCZOS)


if __name__ == "__main__":
    art = sys.argv[1] if len(sys.argv) > 1 else "art-private"
    out = sys.argv[2] if len(sys.argv) > 2 else "out/waterloo200.png"
    icon(art + "/splash.jpg").save(out, optimize=True)
    print("wrote", out)
