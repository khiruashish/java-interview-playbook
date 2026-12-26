---
hide: [toc]
---
# Flashcards

Say your answer aloud, then turn the card over. Cards you mark as known are skipped, and this browser remembers them.

<div id="deck" class="pb-deck" markdown="0">
  <div class="pb-deck__bar">
    <label>Topic <select id="deck-topic"><option value="">All topics</option></select></label>
    <span id="deck-status" role="status">Loading cards…</span>
  </div>
  <div class="pb-deck__scene">
    <div class="pb-card pb-card--deck" id="deck-card">
      <div class="pb-face pb-face--front"><span class="pb-topic" id="deck-label"></span><div class="pb-q" id="deck-q"></div></div>
      <div class="pb-face pb-face--back" tabindex="-1"><div id="deck-a"></div><p><a id="deck-link" href="../../">Open in the topic page</a></p></div>
    </div>
  </div>
  <div class="pb-deck__bar">
    <button class="md-button" type="button" data-do="prev">Previous</button>
    <button class="md-button md-button--primary" type="button" data-do="flip">Turn over</button>
    <button class="md-button" type="button" data-do="known">I know this</button>
    <button class="md-button" type="button" data-do="next">Next</button>
    <button class="pb-link" type="button" data-do="reset">Bring back known cards</button>
  </div>
</div>

Keyboard: Space turns the card, and the left and right arrows move between cards.
