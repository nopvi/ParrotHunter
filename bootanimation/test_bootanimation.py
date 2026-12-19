import importlib.util
import tempfile
import unittest
import zipfile
from pathlib import Path
from PIL import Image

HERE = Path(__file__).parent
SPEC = importlib.util.spec_from_file_location('boot_frames', HERE / 'frames.py')
frames = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(frames)


class BootAnimationTest(unittest.TestCase):
    def test_original_frames_have_requested_resolution(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for part in ('part0', 'part1'):
                (root / part).mkdir()
            frames.generate(root, 96, 128)
            for part in ('part0', 'part1'):
                with Image.open(root / part / '00000.png') as image:
                    self.assertEqual(image.size, (96, 128))

    def test_custom_frames_are_checked(self):
        with tempfile.TemporaryDirectory() as tmp:
            source, output = Path(tmp) / 'source', Path(tmp) / 'out'
            for part in ('part0', 'part1'):
                (source / part).mkdir(parents=True)
                (output / part).mkdir(parents=True)
                Image.new('RGB', (40, 60), '#23e0d2').save(source / part / 'one.png')
            frames.import_frames(source, output, 40, 60)
            with self.assertRaises(ValueError):
                frames.import_frames(source, output, 41, 60)

    def test_descriptor_has_play_once_intro_and_forever_loop(self):
        descriptor = (HERE / 'desc.txt.template').read_text()
        self.assertIn('p 1 0 part0', descriptor)
        self.assertIn('p 0 0 part1', descriptor)

    def test_store_archive_contract(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for part in ('part0', 'part1'):
                (root / part).mkdir()
                Image.new('RGB', (8, 12), 'black').save(root / part / '00000.png')
            (root / 'desc.txt').write_text('8 12 30\np 1 0 part0\np 0 0 part1\n')
            archive_path = root / 'bootanimation.zip'
            with zipfile.ZipFile(archive_path, 'w', compression=zipfile.ZIP_STORED) as archive:
                for member in ('desc.txt', 'part0/00000.png', 'part1/00000.png'):
                    archive.write(root / member, member)
            with zipfile.ZipFile(archive_path) as archive:
                self.assertTrue(all(info.compress_type == zipfile.ZIP_STORED for info in archive.infolist()))
                self.assertIsNone(archive.testzip())


if __name__ == '__main__':
    unittest.main()
