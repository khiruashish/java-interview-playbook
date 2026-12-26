"""Runs the Java, SQL, JavaScript and Git examples in details/*.md and compares the output with their "prints" comments.

python3 tools/check_examples.py [topic ...]
Needs Java 25, Maven, Node and Git. A block that starts with "// not run" or "-- not run" is skipped.
SQL runs on H2 in Oracle mode with the sample tables in SqlRunner.java.
A bash block runs only if it has a "# prints" comment, in an empty folder with its own Git settings.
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
WITH_LIBS = {"spring", "rest-apis", "jpa-transactions", "hibernate", "jdbc-networking", "servlets-jsp", "sql-oracle"}
LIB_IMPORTS = """
import static playbook.Helper.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import java.sql.*;
import javax.sql.DataSource;
import jakarta.annotation.*;
import jakarta.persistence.*;
import jakarta.servlet.*;
import jakarta.servlet.annotation.*;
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
PRINTS = re.compile(r"(?://|--|#) prints ?(.*)$", re.M)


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
    subprocess.run(["javac", "-d", str(target), "-cp", jars, *map(str, (LIBS / "helper/playbook").glob("*.java"))], check=True)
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


def run_script(job):
    topic, question, code, language = job
    with tempfile.TemporaryDirectory() as folder:
        settings = Path(folder, "gitconfig")
        settings.write_text("[user]\n name = Demo\n email = demo@example.com\n[init]\n defaultBranch = main\n[advice]\n detachedHead = false\n")
        work = Path(folder, "work")
        work.mkdir()
        env = {**os.environ, "GIT_CONFIG_GLOBAL": str(settings), "GIT_CONFIG_NOSYSTEM": "1", "NO_COLOR": "1", "GIT_EDITOR": "true"}
        command = ["node", "--input-type=module", "-e", code] if language == "js" else ["bash", "-e", "-c", code]
        try:
            done = subprocess.run(command, capture_output=True, text=True, timeout=40, cwd=work, encoding="utf-8", env=env)
        except subprocess.TimeoutExpired:
            return f"{topic}: {question}\n  timed out"
    want = [x.rstrip() for x in PRINTS.findall(code)]
    got = [x.rstrip() for x in done.stdout.splitlines()]
    if done.returncode or want != got:
        return f"{topic}: {question}\n  expected {want}\n  got      {got}\n  {done.stderr[:900]}"


def run_sql(jobs):
    """All SQL blocks in one Java process, each on its own database."""
    with tempfile.TemporaryDirectory() as folder:
        files = [Path(folder, f"{i}.sql") for i in range(len(jobs))]
        for file, job in zip(files, jobs):
            file.write_text(job[2], encoding="utf-8")
        done = subprocess.run(["java", "-Dstdout.encoding=UTF-8", "-cp", classpath, "playbook.SqlRunner", *map(str, files)],
                              capture_output=True, text=True, timeout=60, encoding="utf-8")
    output = re.split(r"^=== .*\n", done.stdout, flags=re.M)[1:]
    for i, (topic, question, code) in enumerate(jobs):
        want = [x.rstrip() for x in PRINTS.findall(code)]
        got = [x.rstrip() for x in output[i].splitlines()] if i < len(output) else ["nothing"]
        if want != got:
            errors = [x.split(": ", 1)[1] for x in done.stderr.splitlines() if x.startswith(str(files[i]) + ": ")]
            yield f"{topic}: {question}\n  expected {want}\n  got      {got}\n  {errors}"


def main():
    global classpath
    wanted = sys.argv[1:]
    jobs, sql, scripts = [], [], []
    for file in sorted((ROOT / "details").glob("*.md")):
        if wanted and file.stem not in wanted:
            continue
        for part in re.split(r"^### ", file.read_text(encoding="utf-8"), flags=re.M)[1:]:
            for code in re.findall(r"```java\n(.*?)```", part, re.S):
                if not code.startswith("// not run"):
                    jobs.append((file.stem, part.split("\n", 1)[0], code))
            question = part.split("\n", 1)[0]
            for language, code in re.findall(r"```(js|bash)\n(.*?)```", part, re.S):
                if not code.startswith("// not run") and (language == "js" or "# prints" in code):
                    scripts.append((file.stem, question, code, language))
            if file.stem == "sql-oracle":
                for code in re.findall(r"```sql\n(.*?)```", part, re.S):
                    if not code.startswith("-- not run"):
                        sql.append((file.stem, part.split("\n", 1)[0], code))
    classpath = library_classpath() if sql or any(j[0] in WITH_LIBS for j in jobs) else ""
    with ThreadPoolExecutor(max(2, (os.cpu_count() or 4) // 2)) as pool:
        failed = [x for x in [*pool.map(run, jobs), *pool.map(run_script, scripts)] if x]
    failed += run_sql(sql) if sql else []
    jobs += sql + scripts
    print("\n".join(failed))
    print(f"{len(jobs) - len(failed)} of {len(jobs)} examples passed")
    sys.exit(bool(failed))


main()
