import pathlib
import subprocess
import sys
import tempfile
import unittest


SCRIPT = pathlib.Path(__file__).with_name("web-static-check.py")


class WebStaticCheckTest(unittest.TestCase):
    def test_real_references_are_checked_and_inactive_ones_are_ignored(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            page = root / "index.html"
            page.write_text(
                '<link HREF="style.css"><img data-src="later.png">'
                '<!-- <img src="old.png"> -->',
                encoding="utf-8",
            )
            css = root / "style.css"
            css.write_text(
                '/* a { background: url(old.png); */\n'
                'a { background: url(icon.png \n); }\n'
                r'a::before { content: "\"}"; }',
                encoding="utf-8",
            )
            (root / "icon.png").touch()
            command = [sys.executable, str(SCRIPT), "--root", directory, "--out-dir", str(root / "out")]
            result = subprocess.run(command, capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

            page.write_text(page.read_text(encoding="utf-8") + "<a href=missing.html>Link</a>", encoding="utf-8")
            css.write_text(css.read_text(encoding="utf-8") + "\nb { background: url(missing.png);", encoding="utf-8")
            result = subprocess.run(command, capture_output=True, text=True)
            self.assertEqual(result.returncode, 1, result.stdout + result.stderr)
            self.assertIn("index.html -> missing.html", result.stdout)
            self.assertIn("style.css -> missing.png", result.stdout)
            self.assertIn("a rule block is unbalanced", result.stdout)


if __name__ == "__main__":
    unittest.main()
