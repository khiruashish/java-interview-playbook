# Java Interview Playbook

Short, checked answers for Java full-stack interviews, with runnable Java and Oracle programs.

**Read it here: https://khiruashish.github.io/java-interview-playbook/**

| Folder | What it holds |
|---|---|
| `docs/` | The site's pages, in Markdown |
| `code/java/` | Seven programs with 184 checks. Run one with `java CodingProblems.java` |
| `code/oracle/` | 16 SQL and PL/SQL topic scripts. See the [Oracle page](https://khiruashish.github.io/java-interview-playbook/oracle/) |
| `hooks/` | Builds the topic grid and the flashcards from the pages |

## Work on it locally

```bash
python3 -m venv .venv
.venv/bin/pip install -r requirements.txt
.venv/bin/mkdocs serve
```

To add a question, write `### Your question?` and then the answer in a file under `docs/topics/`. It becomes a flashcard by itself. For a trap, use `!!! warning "Trap"` with the text indented by four spaces.

Every push to `main` runs the Java checks, builds the site and publishes it to GitHub Pages.

## Examples and explanations

`docs/topics/` holds the short answers. `details/` holds the example and explanation for each question, matched by its heading, and the site build puts them together.

`python3 tools/check_examples.py [topic]` runs every Java example (Java 25) and compares its output with the `// prints` comments. Blocks that start with `// not run` are skipped.
