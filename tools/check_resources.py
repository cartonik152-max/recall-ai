#!/usr/bin/env python3
"""Fails if code references a string/plural that is missing, or EN/PL resources diverge."""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent / "android" / "app" / "src" / "main"
res = root / "res"
def names(path, tag):
    return set(re.findall(rf'<{tag} name="(\w+)"', path.read_text(encoding="utf-8"))) if path.exists() else set()
en_s, pl_s = names(res/"values/strings.xml","string"), names(res/"values-pl/strings.xml","string")
en_p, pl_p = names(res/"values/plurals.xml","plurals"), names(res/"values-pl/plurals.xml","plurals")
code = "\n".join(p.read_text(encoding="utf-8") for p in (root/"java").rglob("*.kt"))
used_s = set(re.findall(r"R\.string\.(\w+)", code)); used_p = set(re.findall(r"R\.plurals\.(\w+)", code))
errors = []
errors += [f"missing string: {n}" for n in sorted(used_s - en_s)]
errors += [f"missing plural: {n}" for n in sorted(used_p - en_p)]
errors += [f"untranslated (pl): {n}" for n in sorted(en_s - pl_s - {"app_name"})]
errors += [f"plural untranslated (pl): {n}" for n in sorted(en_p - pl_p)]
errors += [f"pl-only string: {n}" for n in sorted(pl_s - en_s)]
unused = sorted(en_s - used_s - {"app_name"})
print(f"{len(used_s)} strings and {len(used_p)} plurals referenced; {len(unused)} defined but unused")
if unused: print("  unused:", ", ".join(unused))
for e in errors: print("ERROR", e)
sys.exit(1 if errors else 0)
