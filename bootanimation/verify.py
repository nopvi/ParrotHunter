import io
import sys
import zipfile
from PIL import Image


def verify(path):
    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        assert len(names) == len(set(names)), 'Duplicate entries'
        assert all(i.compress_type == zipfile.ZIP_STORED for i in archive.infolist()), 'Entries must use ZIP store (method 0)'
        assert archive.testzip() is None, 'CRC check failed'
        lines = archive.read('desc.txt').decode('ascii').splitlines()
        width, height, fps = map(int, lines[0].split())
        assert width > 0 and height > 0 and 1 <= fps <= 60
        assert lines[1:] == ['p 1 0 part0', 'p 0 0 part1']
        for part in ('part0', 'part1'):
            frames = [n for n in names if n.startswith(part + '/') and n.endswith('.png')]
            assert frames, f'Missing {part}'
            for name in frames:
                with Image.open(io.BytesIO(archive.read(name))) as image:
                    assert image.size == (width, height) and image.format == 'PNG'
        print(f'[verify] {path}: {width}x{height}, {fps} FPS, {len(names)-1} frames, all ZIP_STORED')


if __name__ == '__main__':
    verify(sys.argv[1])
