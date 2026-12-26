### Array vs linked list?
```java
static class Node { int value; Node next; Node(int v, Node n) { value = v; next = n; } }
static Node reverse(Node head) {
    Node before = null;
    while (head != null) { Node next = head.next; head.next = before; before = head; head = next; }
    return before;
}
void main() {
    Node list = new Node(1, new Node(2, new Node(3, null)));
    for (Node n = reverse(list); n != null; n = n.next) System.out.println(n.value);
    // prints 3
    // prints 2
    // prints 1
}
```
Reversing needs only three pointers and no extra memory: save the next node, turn the arrow round, move on. It is the most common linked list question. Two others use a slow and a fast pointer: finding the middle, and detecting a loop.

### BFS vs DFS?
```java
static final Map<String, List<String>> ROADS = Map.of("A", List.of("B", "C"), "B", List.of("D"), "C", List.of("D"), "D", List.of("E"), "E", List.of());
static int fewestSteps(String from, String to) {
    var queue = new ArrayDeque<>(List.of(from)); var steps = new HashMap<>(Map.of(from, 0));
    while (!queue.isEmpty()) {
        String city = queue.poll();
        if (city.equals(to)) return steps.get(city);
        for (String next : ROADS.get(city))
            if (steps.putIfAbsent(next, steps.get(city) + 1) == null) queue.add(next);   // new city
    }
    return -1;
}
void main() { System.out.println(fewestSteps("A", "E") + " " + fewestSteps("E", "A")); } // prints 3 -1
```
The queue works through all cities one step away, then two, so the first arrival is the shortest. The `steps` map also marks what was visited. Replace the queue with a stack and you get DFS, which goes deep first and is good for "is there a way at all?" or for finding cycles. If roads have different lengths, use Dijkstra with a `PriorityQueue`.

### Which traversal gives sorted output from a BST?
```java
record Tree(Tree left, int value, Tree right) {}
static void inOrder(Tree t, List<Integer> out) {
    if (t == null) return;
    inOrder(t.left(), out); out.add(t.value()); inOrder(t.right(), out);
}
void main() {
    var t = new Tree(new Tree(null, 2, new Tree(null, 3, null)), 5, new Tree(null, 8, null));
    var out = new ArrayList<Integer>(); inOrder(t, out);
    System.out.println(out); // prints [2, 3, 5, 8]
}
```
Everything smaller is on the left, so "left, me, right" is sorted. Pre-order (me first) is used to copy a tree, and post-order (me last) to delete one or to add up sizes. For the K-th smallest value, stop the in-order walk after K items.

### How do you check that a tree is a BST?
```java
record Tree(Tree left, int value, Tree right) {}
static boolean valid(Tree t, long low, long high) {
    return t == null || t.value() > low && t.value() < high
            && valid(t.left(), low, t.value()) && valid(t.right(), t.value(), high);
}
void main() {
    var wrong = new Tree(new Tree(null, 2, new Tree(null, 9, null)), 5, null);   // 9 is left of 5
    System.out.println(valid(wrong, Long.MIN_VALUE, Long.MAX_VALUE)); // prints false
}
```
9 is a proper right child of 2, so a check of parent and child alone would accept this tree. The range catches it: everything left of 5 must stay below 5. The limits are `long`, so that a node holding `Integer.MIN_VALUE` still works.

### What if the data does not fit in memory?
```java
static List<Integer> merge(List<List<Integer>> sortedParts) {                  // in reality: sorted files
    record Head(int value, Iterator<Integer> rest) {}
    var heap = new PriorityQueue<Head>(Comparator.comparingInt(Head::value));
    for (var p : sortedParts) { var it = p.iterator(); if (it.hasNext()) heap.add(new Head(it.next(), it)); }
    var out = new ArrayList<Integer>();
    while (!heap.isEmpty()) {
        var h = heap.poll(); out.add(h.value());
        if (h.rest().hasNext()) heap.add(new Head(h.rest().next(), h.rest()));
    }
    return out;
}
void main() { System.out.println(merge(List.of(List.of(1, 7), List.of(2, 3, 9), List.of()))); } // prints [1, 2, 3, 7, 9]
```
The heap holds only one value from each file, so 100 GB in 100 files needs very little memory. "Find the 10 most frequent addresses in a huge log" uses the other idea: split the lines by `hash % 100` into files, so that equal addresses land in the same file, count each file alone, and keep the best 10.
