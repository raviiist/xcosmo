#!/usr/bin/env python3
"""find.py <uiautomator.xml> <text> [nth] -> prints "x y" (centre) of the first node whose text or
content-desc equals (or, failing that, starts with) <text>."""
import re
import sys
import xml.etree.ElementTree as ET

path, want = sys.argv[1], sys.argv[2]
nth = int(sys.argv[3]) if len(sys.argv) > 3 else 0
root = ET.parse(path).getroot()
nodes = list(root.iter("node"))
for mode in ("eq", "start", "contains"):
    hits = []
    for n in nodes:
        for attr in ("text", "content-desc"):
            v = (n.get(attr) or "").strip()
            if (mode == "eq" and v == want) or (mode == "start" and v.startswith(want)) or (mode == "contains" and want in v):
                hits.append(n)
                break
    if len(hits) > nth:
        b = [int(x) for x in re.findall(r"\d+", hits[nth].get("bounds"))]
        print((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
        sys.exit(0)
sys.exit(1)
