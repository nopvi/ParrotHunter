"""Generate original cyan/teal Parrot OS wordmark frames, or validate supplied PNGs."""
import argparse
import math
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont


def generate(dest, width, height):
    scale = min(width / 1080, height / 2400)
    font_path = Path('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf')
    font = ImageFont.truetype(str(font_path), max(12, int(70 * scale))) if font_path.exists() else ImageFont.load_default()
    small = ImageFont.truetype(str(font_path), max(10, int(25 * scale))) if font_path.exists() else ImageFont.load_default()
    for part, count in [('part0', 24), ('part1', 36)]:
        for index in range(count):
            brightness = (index + 1) / count if part == 'part0' else 1.0
            color = tuple(int(c * brightness) for c in (35, 224, 210))
            image = Image.new('RGB', (width, height), (6, 15, 22))
            draw = ImageDraw.Draw(image)
            cx, cy, r = width // 2, height // 2 - int(100 * scale), int(145 * scale)
            # Original geometric wing, not a copy of the distribution's logo.
            draw.line([(cx-r, cy+r//3), (cx+r//4, cy-r), (cx+r, cy-r//2), (cx, cy), (cx-r//3, cy+r)], fill=color, width=max(2, int(8 * scale)))
            draw.text((cx, cy + r + 55 * scale), 'PARROT OS', fill=color, font=font, anchor='mt')
            draw.text((cx, cy + r + 150 * scale), 'PARROTHUNTER', fill=(100, 150, 160), font=small, anchor='mt')
            phase = index / count * 2 * math.pi
            for dot in range(3):
                alpha = .35 + .65 * (1 + math.cos(phase - dot * 2 * math.pi / 3)) / 2
                x, y = cx + (dot - 1) * int(34 * scale), cy + r + int(230 * scale)
                radius = max(2, int(6 * scale))
                draw.ellipse((x-radius, y-radius, x+radius, y+radius), fill=tuple(int(c * alpha) for c in color))
            image.save(dest / part / f'{index:05}.png', optimize=True)


def import_frames(source, dest, width, height):
    for part in ('part0', 'part1'):
        frames = sorted((source / part).glob('*.png'))
        if not frames:
            raise ValueError(f'No PNG frames in {source / part}')
        for index, frame in enumerate(frames):
            with Image.open(frame) as image:
                image.load()
                if image.format != 'PNG' or image.size != (width, height):
                    raise ValueError(f'{frame}: expected PNG {width}x{height}')
                image.convert('RGB').save(dest / part / f'{index:05}.png', optimize=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--dest', type=Path, required=True)
    parser.add_argument('--width', type=int, required=True)
    parser.add_argument('--height', type=int, required=True)
    parser.add_argument('--import-dir', type=Path)
    args = parser.parse_args()
    if args.import_dir:
        import_frames(args.import_dir, args.dest, args.width, args.height)
    else:
        generate(args.dest, args.width, args.height)
