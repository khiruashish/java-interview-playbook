"""Builds the home page topic grid and the flashcard deck from the topic pages."""
import json
import os
import re
from html import escape, unescape
from textwrap import indent
from urllib.parse import urljoin

from mkdocs.exceptions import PluginError

QUESTION = re.compile(r"^### .+\?$", re.M)
HEADING = re.compile(r'<h([1-6]) id="([^"]+)">(.*?)(?:<a class="headerlink".*?</a>)?</h\1>', re.S)

GRID = [
    ("Start here", ["java-basics", "core-java", "java8-streams", "collections-concurrency", "spring", "rest-apis",
                    "jpa-transactions", "microservices-kafka", "sql-oracle", "design-patterns"]),
    ("If the job asks for it", ["multithreading", "hibernate", "jdbc-networking", "angular", "frontend-devops",
                                "docker-git-cicd", "aws", "system-design", "data-structures", "servlets-jsp",
                                "behavioural-and-scenarios"]),
]
cards = []


def on_pre_build(config):
    cards.clear()


COMMENT = {**dict.fromkeys(("java", "ts", "js", "jsx", "groovy"), "//"), "sql": "--", **dict.fromkeys(("bash", "yaml", "dockerfile"), "#")}


def fit_code(body, width=78):
    """Puts the comment of a long line on a line of its own: results below the code, other notes above it."""
    out, mark = [], None
    for line in body.split("\n"):
        if line.startswith("```"):
            mark = COMMENT.get(line[3:].strip()) if mark is None else None
        elif mark and len(line) > width:
            found = re.match(rf"^(\s*)(\S.*?)\s+({mark} .*)$", line)
            if found and not found[2].startswith(mark):
                space, code, note = found.groups()
                pair = [space + code, space + note]
                out += pair if note.startswith(mark + " prints") else pair[::-1]
                continue
        out.append(line)
    return "\n".join(out)


def add_details(markdown, page, config):
    """Puts details/<topic>.md under the matching questions as sections that open on click."""
    name = os.path.basename(page.file.src_uri)
    path = os.path.join(os.path.dirname(config["config_file_path"]), "details", name)
    if not page.file.src_uri.startswith("topics/") or not os.path.exists(path):
        return markdown
    with open(path, encoding="utf-8") as f:
        parts = re.split(r"^### ", f.read(), flags=re.M)[1:]
    details = {}
    for part in parts:
        question, body = part.split("\n", 1)
        if question.strip() in details:
            raise PluginError(f"details/{name}: twice: {question}")
        details[question.strip()] = body.strip()
    out = []
    for section in re.split(r"^(?=#{2,3} )", markdown, flags=re.M):
        question = section.split("\n", 1)[0].removeprefix("### ").strip()
        body = details.pop(question, None) if section.startswith("### ") else None
        if body:
            section = section.rstrip() + '\n\n??? example "Example and explanation"\n\n' + indent(fit_code(body), "    ") + "\n\n"
        out.append(section)
    if details:
        raise PluginError(f"details/{name}: no such question: {list(details)}")
    return "".join(out)


def on_page_markdown(markdown, page, config, files):
    markdown = add_details(markdown, page, config)
    if "<!-- topic-grid -->" not in markdown:
        return markdown
    out = []
    for heading, slugs in GRID:
        out.append(f'<h2 id="{heading.lower().replace(" ", "-")}">{heading}</h2>\n<div class="pb-grid">')
        for slug in slugs:
            with open(os.path.join(config["docs_dir"], "topics", slug + ".md"), encoding="utf-8") as f:
                text = f.read()
            title = text.split("\n", 1)[0][2:]
            out.append(f'<a class="pb-tile" data-tilt href="topics/{slug}/"><strong>{escape(title)}</strong>'
                       f'<span>{len(QUESTION.findall(text))} questions</span></a>')
        out.append("</div>\n")
    return markdown.replace("<!-- topic-grid -->", "\n".join(out))


def on_page_content(html, page, config, files):
    if not page.file.src_uri.startswith("topics/"):
        return html
    found = list(HEADING.finditer(html))
    topic = re.sub(r"<[^>]+>", "", found[0][3]).strip()
    for i, h in enumerate(found):
        title = re.sub(r"<[^>]+>", "", h[3]).strip()
        if h[1] != "3" or not title.endswith("?"):
            continue
        end = found[i + 1].start() if i + 1 < len(found) else len(html)
        answer = html[h.end():end].strip()
        answer = re.sub(r'<details class="example">.*?</details>', "", answer, flags=re.S)  # cards keep the short answer
        # Links were relative to the topic page; the deck is shown two levels below the site root.
        answer = re.sub(r'href="(?!https?:)([^"]+)"', lambda m: f'href="../../{urljoin(page.url, m[1])}"', answer)
        answer = re.sub(r' id="[^"]*"', "", answer)
        cards.append({"topic": unescape(topic), "q": h[3].strip(), "a": answer, "url": f"../../{page.url}#{h[2]}"})
    return html


def on_post_build(config):
    path = os.path.join(config["site_dir"], "assets", "cards.json")
    with open(path, "w", encoding="utf-8") as f:
        json.dump(cards, f, ensure_ascii=False)
