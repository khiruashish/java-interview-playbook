(() => {
  const calm = matchMedia("(prefers-reduced-motion: reduce)");

  function tilt(el) {
    const max = el.dataset.tilt === "scene" ? 14 : 9;
    el.addEventListener("pointermove", (e) => {
      if (calm.matches || e.pointerType === "touch") return;
      const r = el.getBoundingClientRect();
      el.style.setProperty("--ry", `${((e.clientX - r.left) / r.width - 0.5) * 2 * max}deg`);
      el.style.setProperty("--rx", `${(0.5 - (e.clientY - r.top) / r.height) * 2 * max}deg`);
    });
    el.addEventListener("pointerleave", () => {
      el.style.removeProperty("--rx");
      el.style.removeProperty("--ry");
    });
  }

  function homeCard(card) {
    card.addEventListener("click", () => {
      const on = card.classList.toggle("is-flipped");
      card.setAttribute("aria-pressed", on);
      card.querySelector(".pb-face--front").setAttribute("aria-hidden", on);
      card.querySelector(".pb-face--back").setAttribute("aria-hidden", !on);
    });
  }

  const KEY = "playbook-known";
  const load = () => { try { return new Set(JSON.parse(localStorage.getItem(KEY)) || []); } catch { return new Set(); } };
  const save = (set) => { try { localStorage.setItem(KEY, JSON.stringify([...set])); } catch { /* storage is off */ } };

  async function deck(root) {
    const $ = (id) => root.querySelector("#deck-" + id);
    const card = $("card"), front = card.querySelector(".pb-face--front"), back = card.querySelector(".pb-face--back");
    const known = load();
    let all = [], cards = [], at = 0;

    try {
      const res = await fetch(new URL("../../assets/cards.json", location.href));
      if (!res.ok) throw new Error(res.status);
      all = await res.json();
    } catch {
      $("status").textContent = "The cards did not load. Reload the page to try again.";
      return;
    }
    for (const t of new Set(all.map((c) => c.topic))) $("topic").add(new Option(t, t));
    for (let i = all.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [all[i], all[j]] = [all[j], all[i]];
    }

    function flip(on) {
      card.classList.toggle("is-flipped", on);
      front.inert = on;
      back.inert = !on;
      root.querySelector('[data-do="flip"]').textContent = on ? "Show question" : "Turn over";
      if (on) back.scrollTop = 0;
    }
    function show() {
      flip(false);
      const c = cards[at];
      for (const b of ["prev", "next", "flip", "known"]) root.querySelector(`[data-do="${b}"]`).disabled = !c;
      if (!c) {
        $("label").textContent = "";
        $("q").textContent = "You have marked every card here as known. Pick another topic, or bring the known cards back.";
        $("a").innerHTML = "";
        $("status").textContent = "No cards left";
        return;
      }
      $("label").textContent = c.topic;
      $("q").innerHTML = c.q;
      $("a").innerHTML = c.a;
      $("link").href = c.url;
      $("status").textContent = `Card ${at + 1} of ${cards.length}`;
    }
    function pick() {
      const topic = $("topic").value;
      cards = all.filter((c) => (!topic || c.topic === topic) && !known.has(c.url));
      at = 0;
      show();
    }
    const go = {
      flip: () => flip(!card.classList.contains("is-flipped")),
      next: () => { at = (at + 1) % cards.length; show(); },
      prev: () => { at = (at - 1 + cards.length) % cards.length; show(); },
      known: () => { known.add(cards[at].url); save(known); cards.splice(at, 1); at = at % (cards.length || 1); show(); },
      reset: () => { known.clear(); save(known); pick(); },
    };
    root.addEventListener("click", (e) => {
      const b = e.target.closest("[data-do]");
      if (b) go[b.dataset.do]();
      else if (e.target.closest(".pb-face--front") && cards.length) go.flip();
    });
    $("topic").addEventListener("change", pick);
    const keys = (e) => {
      if (!root.isConnected) return document.removeEventListener("keydown", keys);
      if (!cards.length || e.metaKey || e.ctrlKey || e.altKey || e.target.closest("input, select, textarea, a, button, label")) return;
      const action = { " ": "flip", ArrowLeft: "prev", ArrowRight: "next" }[e.key];
      if (action) { e.preventDefault(); go[action](); }
    };
    document.addEventListener("keydown", keys);
    pick();
  }

  // document$ fires on first load and after each instant navigation.
  document$.subscribe(() => {
    document.querySelectorAll("[data-tilt]").forEach(tilt);
    document.querySelectorAll("[data-flip]").forEach(homeCard);
    const root = document.getElementById("deck");
    if (root) deck(root);
  });
})();
