import os, re, sys
p = os.path.join(os.environ.get("TEMP", "."), "kr2-ui.xml")
t = open(p, encoding="utf-8").read()
print("len", len(t))
for m in re.finditer(r'text="([^"]*)"[^>]*resource-id="([^"]*)"[^>]*bounds="([^"]*)"', t):
    text, rid, bounds = m.group(1), m.group(2), m.group(3)
    if text or "file_browser" in rid:
        print(text, "|", rid, "|", bounds)
