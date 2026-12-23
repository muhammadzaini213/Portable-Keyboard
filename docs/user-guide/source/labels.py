"""On-screen labels, read from the app's and the plugins' own string files so the guide quotes them exactly."""

import re
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]


def load(lang, where="android"):
    """where: "android" or "plugins/<name>"."""
    out = {}
    for node in ET.parse(ROOT / where / "res" / ("values-in" if lang == "id" else "values") / "strings.xml").getroot():
        text = re.sub(r"\s+", " ", "".join(node.itertext())).strip().strip('"')
        out[node.get("name")] = text.replace("\\'", "'").replace('\\"', '"')
    return out
