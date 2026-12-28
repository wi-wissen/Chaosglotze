"""Builds docs/mockup.html (not committed, it contains preview images): python3 docs/build_mockup.py data.json"""
import base64
import json
import pathlib
import sys

here = pathlib.Path(__file__).parent
data = pathlib.Path(sys.argv[1]).read_text().replace("</", "<\\/")
logos = {
    x: "data:image/svg+xml;base64," + base64.b64encode((here / f"logo/variant-{x}.svg").read_bytes()).decode()
    for x in "abc"
}
html = (here / "mockup.src.html").read_text().replace("/*LOGOS*/", json.dumps(logos)).replace("/*DATA*/", data)
(here / "mockup.html").write_text(html)
