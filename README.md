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
