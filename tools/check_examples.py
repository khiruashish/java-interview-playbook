"""Runs the Java examples in details/*.md and compares the output with the "// prints" comments.

python3 tools/check_examples.py [topic ...]
Needs Java 25. A block that starts with "// not run" is skipped.
"""
import os
import re
import subprocess
import sys
import tempfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PRINTS = re.compile(r"// prints ?(.*)$", re.M)


def source(code):
    """Snippets are statements, or members with their own main. Statements placed before a method go into main."""
    if re.search(r"^\s*void main\(", code, re.M):
        return code
    return "void main() throws Throwable {\n" + code + "\n}\n"


def run(job):
    topic, question, code = job
    with tempfile.TemporaryDirectory() as folder:
        file = Path(folder, "Example.java")
        file.write_text("import java.lang.annotation.*;\nimport java.lang.foreign.*;\nimport java.lang.invoke.*;\n"
                        "import java.lang.ref.*;\nimport java.lang.reflect.*;\n" + source(code), encoding="utf-8")
        try:
            done = subprocess.run(["java", "-Xshare:auto", "-XX:TieredStopAtLevel=1", "-Dstdout.encoding=UTF-8", str(file)],
                                  capture_output=True, text=True, timeout=40, cwd=folder, encoding="utf-8")
        except subprocess.TimeoutExpired:
            return f"{topic}: {question}\n  timed out"
    want = [x.rstrip() for x in PRINTS.findall(code)]
    got = [x.rstrip() for x in done.stdout.splitlines()]
    if done.returncode or want != got:
        return f"{topic}: {question}\n  expected {want}\n  got      {got}\n  {done.stderr[:900]}"


def main():
    wanted = sys.argv[1:]
    jobs = []
    for file in sorted((ROOT / "details").glob("*.md")):
        if wanted and file.stem not in wanted:
            continue
        for part in re.split(r"^### ", file.read_text(encoding="utf-8"), flags=re.M)[1:]:
            for code in re.findall(r"```java\n(.*?)```", part, re.S):
                if not code.startswith("// not run"):
                    jobs.append((file.stem, part.split("\n", 1)[0], code))
    with ThreadPoolExecutor(max(2, (os.cpu_count() or 4) // 2)) as pool:
        failed = [x for x in pool.map(run, jobs) if x]
    print("\n".join(failed))
    print(f"{len(jobs) - len(failed)} of {len(jobs)} examples passed")
    sys.exit(bool(failed))


main()
