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
LIBS = ROOT / "tools" / "libs"
WITH_LIBS = {"spring", "rest-apis", "jpa-transactions", "hibernate", "jdbc-networking", "servlets-jsp"}
LIB_IMPORTS = """
import static playbook.Helper.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import java.sql.*;
import javax.sql.DataSource;
import jakarta.annotation.*;
import jakarta.persistence.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.aspectj.lang.*;
import org.aspectj.lang.annotation.*;
import org.hibernate.Hibernate;
import org.hibernate.LazyInitializationException;
import org.hibernate.SessionFactory;
import org.hibernate.annotations.*;
import jakarta.persistence.Id;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Parameter;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.Cacheable;
import jakarta.persistence.CascadeType;
import jakarta.servlet.Filter;
import org.springframework.data.jpa.repository.Query;
import org.springframework.beans.factory.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.beans.factory.config.*;
import org.springframework.context.*;
import org.springframework.context.annotation.*;
import org.springframework.context.annotation.Scope;
import org.springframework.context.event.*;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.jdbc.*;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.core.simple.*;
import org.springframework.jdbc.datasource.*;
import org.springframework.mock.web.*;
import org.springframework.stereotype.*;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.*;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
"""
PRINTS = re.compile(r"// prints ?(.*)$", re.M)


def source(code):
    """Snippets are statements, or members with their own main. Statements placed before a method go into main."""
    if re.search(r"^\s*void main\(", code, re.M):
        return code
    return "void main() throws Throwable {\n" + code + "\n}\n"


def library_classpath():
    """Asks Maven for the jars in tools/libs/pom.xml and compiles the helper. Cached in target/."""
    target = LIBS / "target"
    cp_file = target / "cp.txt"
    if not cp_file.exists() or cp_file.stat().st_mtime < (LIBS / "pom.xml").stat().st_mtime:
        target.mkdir(exist_ok=True)
        subprocess.run(["mvn", "-B", "-q", "dependency:build-classpath", f"-Dmdep.outputFile={cp_file}"], cwd=LIBS, check=True)
    jars = cp_file.read_text().strip()
    subprocess.run(["javac", "-d", str(target), "-cp", jars, str(LIBS / "helper/playbook/Helper.java")], check=True)
    return os.pathsep.join([str(target), str(LIBS / "helper"), jars])


def run(job):
    topic, question, code = job
    libs = topic in WITH_LIBS
    with tempfile.TemporaryDirectory() as folder:
        file = Path(folder, "Example.java")
        file.write_text("import java.lang.annotation.*;\nimport java.lang.foreign.*;\nimport java.lang.invoke.*;\n"
                        "import java.lang.ref.*;\n" + (LIB_IMPORTS if libs else "import java.lang.reflect.*;\n") + source(code), encoding="utf-8")
        try:
            done = subprocess.run(["java", "-Xshare:auto", "-XX:TieredStopAtLevel=1", "-Dstdout.encoding=UTF-8"]
                                  + (["-cp", classpath, "-Dspring.main.banner-mode=off"] if libs else []) + [str(file)],
                                  capture_output=True, text=True, timeout=40, cwd=folder, encoding="utf-8")
        except subprocess.TimeoutExpired:
            return f"{topic}: {question}\n  timed out"
    want = [x.rstrip() for x in PRINTS.findall(code)]
    got = [x.rstrip() for x in done.stdout.splitlines()]
    if done.returncode or want != got:
        return f"{topic}: {question}\n  expected {want}\n  got      {got}\n  {done.stderr[:900]}"


def main():
    global classpath
    wanted = sys.argv[1:]
    jobs = []
    for file in sorted((ROOT / "details").glob("*.md")):
        if wanted and file.stem not in wanted:
            continue
        for part in re.split(r"^### ", file.read_text(encoding="utf-8"), flags=re.M)[1:]:
            for code in re.findall(r"```java\n(.*?)```", part, re.S):
                if not code.startswith("// not run"):
                    jobs.append((file.stem, part.split("\n", 1)[0], code))
    classpath = library_classpath() if any(j[0] in WITH_LIBS for j in jobs) else ""
    with ThreadPoolExecutor(max(2, (os.cpu_count() or 4) // 2)) as pool:
        failed = [x for x in pool.map(run, jobs) if x]
    print("\n".join(failed))
    print(f"{len(jobs) - len(failed)} of {len(jobs)} examples passed")
    sys.exit(bool(failed))


main()
