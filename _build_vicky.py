import os, subprocess, sys, shutil, hashlib
from pathlib import Path

ws = Path(r"C:\Users\galax\Desktop\aurora-launcher")
src_dir = ws / "server-patch" / "mod" / "src"
javac = r"C:\Program Files\Java\jdk-17\bin\javac.exe"
jar_tool = r"C:\Program Files\Java\jdk-17\bin\jar.exe"
libs_root = Path(r"C:\Users\galax\AppData\Roaming\.aurora_studios\aurora-studios\libraries")
out_dir = ws / "build_tmp" / "classes"
if out_dir.exists():
    shutil.rmtree(out_dir)
out_dir.mkdir(parents=True, exist_ok=True)

base_jar = ws / "server-patch" / "aurora_vicky-1.0.6.jar"
extra_classes = ws / "server-patch" / "mod" / "classes"

# Collect jars, excluding conflicting client mapping jars
exclude = {
    "client-1.20.1-20230612.114412-slim.jar",
    "client-1.20.1-20230612.114412-extra.jar",
}
jars = []
for p in libs_root.rglob("*.jar"):
    if p.name in exclude:
        continue
    jars.append(str(p))
# include existing mod jar + compiled classes so unchanged deps (e.g. ModParticles) resolve
jars.append(str(base_jar))
cp_parts = jars + [str(extra_classes)]
cp = ";".join(cp_parts)
print(f"Classpath entries: {len(cp_parts)} (libs={len(jars)-1} + base_jar + classes_dir)")

# Compile only changed/new sources (guard + AuroraVicky)
changed = [
    src_dir / "com/aurorastudios/vicky/AuroraVicky.java",
    src_dir / "com/aurorastudios/vicky/guard/LauncherGuardServer.java",
    src_dir / "com/aurorastudios/vicky/guard/LauncherGuardNetwork.java",
    src_dir / "com/aurorastudios/vicky/guard/LauncherGuardClient.java",
    src_dir / "com/aurorastudios/vicky/compat/ReviveQteBridge.java",
]
missing = [str(p) for p in changed if not p.exists()]
if missing:
    print("MISSING SOURCES:")
    for m in missing: print(" -", m)
    sys.exit(2)
sources = [str(p) for p in changed]
print(f"Sources (changed): {len(sources)}")
for s in sources: print(" -", s)

# write args files to avoid command line length limits
cp_file = ws / "build_tmp" / "cp.txt"
src_file = ws / "build_tmp" / "sources.txt"
cp_file.write_text("-cp\n" + cp + "\n", encoding="utf-8")
src_file.write_text("\n".join(sources) + "\n", encoding="utf-8")

cmd = [javac, "-source", "17", "-target", "17", "-d", str(out_dir), "@"+str(cp_file), "@"+str(src_file)]
print("Compiling...")
r = subprocess.run(cmd, capture_output=True, text=True)
print("EXIT", r.returncode)
if r.stdout:
    print("STDOUT:\n" + r.stdout[-4000:])
if r.stderr:
    print("STDERR:\n" + r.stderr[-4000:])
if r.returncode != 0:
    sys.exit(1)

# Count compiled classes
classes = list(out_dir.rglob("*.class"))
print(f"Compiled classes: {len(classes)}")

# Update the jar copies
base_jar = ws / "server-patch" / "aurora_vicky-1.0.6.jar"
targets = [
    ws / "server-patch" / "aurora_vicky-1.0.6.jar",
    ws / "release-assets" / "aurora_vicky-1.0.6.jar",
    ws / "modpack" / "mods" / "aurora_vicky-1.0.6.jar",
]

# Work on a temp copy
tmp_jar = ws / "build_tmp" / "aurora_vicky-1.0.6.jar"
shutil.copy2(base_jar, tmp_jar)

# Update jar with compiled classes (jar uf updates existing entries / adds new ones)
# We need to run from within classes dir so paths match
cmd_jar = [jar_tool, "uf", str(tmp_jar)]
# add all class files relative to out_dir
# jar uf supports -C
# easiest: iterate packages
rel_classes = [str(p.relative_to(out_dir)) for p in classes]
# Use @argfile
jar_args = ws / "build_tmp" / "jarargs.txt"
# jar doesn't support @args in the same way; use sequential -C per top-level or cd
# Simpler: run from classes dir
# But many files - pass as args via subprocess with cwd
# Windows cmdline limit can bite; use powershell/jar with listing? 
# Instead, use python's zipfile to update (jar is a zip).
import zipfile
with zipfile.ZipFile(tmp_jar, 'a') as z:
    for cls in classes:
        arcname = cls.relative_to(out_dir).as_posix()
        # Remove existing entry? ZipFile appends; but jar/zip readers take last. Better to rewrite cleanly.
        pass

# Clean rewrite: copy original entries except classes we replace, then add new ones
def build_updated_jar(src_jar, dst_jar, classes_dir):
    new_entries = {}
    for cls in Path(classes_dir).rglob("*.class"):
        arc = cls.relative_to(classes_dir).as_posix()
        new_entries[arc] = cls.read_bytes()
    with zipfile.ZipFile(src_jar, 'r') as zin:
        with zipfile.ZipFile(dst_jar, 'w', compression=zipfile.ZIP_DEFLATED) as zout:
            seen = set()
            for item in zin.infolist():
                data = new_entries.get(item.filename)
                if data is not None:
                    zout.writestr(item.filename, data)
                    seen.add(item.filename)
                else:
                    zout.writestr(item, zin.read(item.filename))
            for arc, data in new_entries.items():
                if arc not in seen:
                    zout.writestr(arc, data)

final_tmp = ws / "build_tmp" / "aurora_vicky-1.0.6.final.jar"
build_updated_jar(base_jar, final_tmp, out_dir)

sha = hashlib.sha1(final_tmp.read_bytes()).hexdigest()
size = final_tmp.stat().st_size
print(f"FINAL_JAR_SIZE={size}")
print(f"FINAL_JAR_SHA1={sha}")

for t in targets:
    t.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(final_tmp, t)
    print(f"COPIED -> {t} ({t.stat().st_size} bytes)")

# sanity: list guard classes inside
with zipfile.ZipFile(final_tmp, 'r') as z:
    names = [n for n in z.namelist() if 'guard/' in n or n.endswith('AuroraVicky.class')]
    for n in sorted(names):
        print("JAR_ENTRY:", n)
