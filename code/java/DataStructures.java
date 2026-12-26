import java.util.*;

/**
 * Data structure programs asked in interviews, each with a check.
 * Run: java DataStructures.java (Java 17+)
 */
public class DataStructures {

    // ---------- Linked list ----------

    static class ListNode {
        final int value; ListNode next;
        ListNode(int value, ListNode next) { this.value = value; this.next = next; }
        static ListNode of(int... values) {
            ListNode head = null;
            for (int i = values.length - 1; i >= 0; i--) head = new ListNode(values[i], head);
            return head;
        }
        static List<Integer> toList(ListNode n) {
            List<Integer> out = new ArrayList<>();
            for (; n != null; n = n.next) out.add(n.value);
            return out;
        }
    }

    /** O(n) time, O(1) space. */
    static ListNode reverse(ListNode head) {
        ListNode previous = null;
        while (head != null) { ListNode next = head.next; head.next = previous; previous = head; head = next; }
        return previous;
    }

    /** Floyd: the fast pointer meets the slow one only if there is a loop. */
    static boolean hasCycle(ListNode head) {
        for (ListNode slow = head, fast = head; fast != null && fast.next != null; ) {
            slow = slow.next; fast = fast.next.next;
            if (slow == fast) return true;
        }
        return false;
    }

    static ListNode middle(ListNode head) {
        ListNode slow = head;
        for (ListNode fast = head; fast != null && fast.next != null; fast = fast.next.next) slow = slow.next;
        return slow;
    }

    // ---------- Stack ----------

    static boolean balanced(String s) {
        Deque<Character> stack = new ArrayDeque<>();      // not java.util.Stack, which locks every call
        for (char c : s.toCharArray()) {
            switch (c) {
                case '(' -> stack.push(')');
                case '[' -> stack.push(']');
                case '{' -> stack.push('}');
                case ')', ']', '}' -> { if (stack.isEmpty() || stack.pop() != c) return false; }
                default -> { }
            }
        }
        return stack.isEmpty();
    }

    // ---------- Binary search tree ----------

    static class Tree {
        static class Node { int value; Node left, right; Node(int v) { value = v; } }
        Node root;

        Tree(int... values) { for (int v : values) insert(v); }

        void insert(int v) { root = insert(root, v); }
        private Node insert(Node n, int v) {
            if (n == null) return new Node(v);
            if (v < n.value) n.left = insert(n.left, v);
            else if (v > n.value) n.right = insert(n.right, v);
            return n;
        }

        boolean contains(int v) {
            Node n = root;
            while (n != null && n.value != v) n = v < n.value ? n.left : n.right;
            return n != null;
        }

        void delete(int v) { root = delete(root, v); }
        private Node delete(Node n, int v) {
            if (n == null) return null;
            if (v < n.value) n.left = delete(n.left, v);
            else if (v > n.value) n.right = delete(n.right, v);
            else {
                if (n.left == null) return n.right;
                if (n.right == null) return n.left;
                Node next = n.right;                        // two children: take the next larger value
                while (next.left != null) next = next.left;
                n.value = next.value;
                n.right = delete(n.right, next.value);
            }
            return n;
        }

        /** In-order gives sorted output for a BST. */
        List<Integer> inOrder() {
            List<Integer> out = new ArrayList<>();
            Deque<Node> stack = new ArrayDeque<>();
            for (Node n = root; n != null || !stack.isEmpty(); ) {
                while (n != null) { stack.push(n); n = n.left; }
                n = stack.pop(); out.add(n.value); n = n.right;
            }
            return out;
        }

        List<Integer> preOrder() { List<Integer> out = new ArrayList<>(); pre(root, out); return out; }
        private void pre(Node n, List<Integer> out) { if (n != null) { out.add(n.value); pre(n.left, out); pre(n.right, out); } }

        List<Integer> postOrder() { List<Integer> out = new ArrayList<>(); post(root, out); return out; }
        private void post(Node n, List<Integer> out) { if (n != null) { post(n.left, out); post(n.right, out); out.add(n.value); } }

        List<List<Integer>> byLevel() {
            List<List<Integer>> out = new ArrayList<>();
            Queue<Node> queue = new ArrayDeque<>();
            if (root != null) queue.add(root);
            while (!queue.isEmpty()) {
                List<Integer> level = new ArrayList<>();
                for (int i = queue.size(); i > 0; i--) {
                    Node n = queue.remove(); level.add(n.value);
                    if (n.left != null) queue.add(n.left);
                    if (n.right != null) queue.add(n.right);
                }
                out.add(level);
            }
            return out;
        }

        int height() { return height(root); }
        private int height(Node n) { return n == null ? 0 : 1 + Math.max(height(n.left), height(n.right)); }
    }

    /** Checking only the direct children is the usual mistake. Pass the allowed range down. */
    static boolean isBst(Tree.Node n, long low, long high) {
        return n == null || (n.value > low && n.value < high && isBst(n.left, low, n.value) && isBst(n.right, n.value, high));
    }

    // ---------- Heap ----------

    /** K largest with a min-heap of size k: O(n log k). */
    static List<Integer> kLargest(int[] a, int k) {
        PriorityQueue<Integer> heap = new PriorityQueue<>();
        for (int x : a) { heap.add(x); if (heap.size() > k) heap.remove(); }
        return heap.stream().sorted(Comparator.reverseOrder()).toList();
    }

    // ---------- LRU cache ----------

    static class LruCache<K, V> extends LinkedHashMap<K, V> {
        private static final long serialVersionUID = 1L;
        private final int capacity;
        LruCache(int capacity) { super(16, 0.75f, true); this.capacity = capacity; }   // true = order by access
        @Override protected boolean removeEldestEntry(Map.Entry<K, V> eldest) { return size() > capacity; }
    }

    // ---------- Graphs ----------

    /** Fewest hops in an unweighted graph. Returns an empty list if there is no route. */
    static List<String> shortestPath(Map<String, List<String>> graph, String from, String to) {
        Map<String, String> cameFrom = new HashMap<>();
        cameFrom.put(from, null);
        Queue<String> queue = new ArrayDeque<>(List.of(from));
        while (!queue.isEmpty()) {
            String at = queue.remove();
            if (at.equals(to)) {
                LinkedList<String> path = new LinkedList<>();
                for (String s = to; s != null; s = cameFrom.get(s)) path.addFirst(s);
                return path;
            }
            for (String next : graph.getOrDefault(at, List.of()))
                if (!cameFrom.containsKey(next)) { cameFrom.put(next, at); queue.add(next); }
        }
        return List.of();
    }

    /** Build order from task to its dependencies. Throws if there is a cycle. */
    static List<String> buildOrder(Map<String, List<String>> dependsOn) {
        List<String> order = new ArrayList<>();
        Set<String> done = new HashSet<>(), inProgress = new HashSet<>();
        for (String task : new TreeSet<>(dependsOn.keySet())) visit(task, dependsOn, done, inProgress, order);
        return order;
    }
    private static void visit(String t, Map<String, List<String>> deps, Set<String> done, Set<String> inProgress, List<String> order) {
        if (done.contains(t)) return;
        if (!inProgress.add(t)) throw new IllegalArgumentException("cycle at " + t);
        for (String d : deps.getOrDefault(t, List.of())) visit(d, deps, done, inProgress, order);
        done.add(t); order.add(t);
    }

    // ---------- Sliding window ----------

    static int longestUnique(String s) {
        Map<Character, Integer> lastSeen = new HashMap<>();
        int best = 0, start = 0;
        for (int i = 0; i < s.length(); i++) {
            Integer seen = lastSeen.put(s.charAt(i), i);
            if (seen != null && seen >= start) start = seen + 1;
            best = Math.max(best, i - start + 1);
        }
        return best;
    }

    static int checks;
    static void check(String name, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(name + ": expected " + expected + " but got " + actual);
        checks++;
    }

    public static void main(String[] args) {
        check("reverse", List.of(3, 2, 1), ListNode.toList(reverse(ListNode.of(1, 2, 3))));
        check("reverse empty", List.of(), ListNode.toList(reverse(null)));
        check("middle", 3, middle(ListNode.of(1, 2, 3, 4, 5)).value);
        ListNode loop = ListNode.of(1, 2, 3); loop.next.next.next = loop.next;
        check("cycle", true, hasCycle(loop));
        check("no cycle", false, hasCycle(ListNode.of(1, 2)));

        check("balanced", true, balanced("{[()]}"));
        check("wrong order", false, balanced("([)]"));
        check("left open", false, balanced("(("));

        Tree t = new Tree(50, 30, 20, 40, 70, 60, 80);
        check("in-order", List.of(20, 30, 40, 50, 60, 70, 80), t.inOrder());
        check("pre-order", List.of(50, 30, 20, 40, 70, 60, 80), t.preOrder());
        check("post-order", List.of(20, 40, 30, 60, 80, 70, 50), t.postOrder());
        check("by level", List.of(List.of(50), List.of(30, 70), List.of(20, 40, 60, 80)), t.byLevel());
        check("height", 3, t.height());
        check("contains", true, t.contains(60));
        t.delete(50);
        check("delete root with two children", List.of(20, 30, 40, 60, 70, 80), t.inOrder());
        check("still a BST", true, isBst(t.root, Long.MIN_VALUE, Long.MAX_VALUE));
        t.root.left.right.value = 99;     // valid against its parent, wrong for the tree
        check("broken deep in the tree", false, isBst(t.root, Long.MIN_VALUE, Long.MAX_VALUE));

        check("k largest", List.of(9, 8, 7), kLargest(new int[]{4, 9, 1, 7, 8, 3}, 3));

        LruCache<String, Integer> lru = new LruCache<>(2);
        lru.put("a", 1); lru.put("b", 2); lru.get("a"); lru.put("c", 3);
        check("LRU drops the least recently used", Set.of("a", "c"), lru.keySet());

        Map<String, List<String>> graph = Map.of("A", List.of("B", "C"), "B", List.of("D"), "C", List.of("D"), "D", List.of("E"));
        check("shortest path", List.of("A", "B", "D", "E"), shortestPath(graph, "A", "E"));
        check("no path", List.of(), shortestPath(graph, "E", "A"));

        check("build order", List.of("db", "repo", "service", "web"),
                buildOrder(Map.of("web", List.of("service"), "service", List.of("repo"), "repo", List.of("db"))));
        boolean cycle = false;
        try { buildOrder(Map.of("a", List.of("b"), "b", List.of("a"))); } catch (IllegalArgumentException e) { cycle = true; }
        check("cycle found", true, cycle);

        check("longest unique substring", 3, longestUnique("abcabcbb"));
        check("longest unique, abba", 2, longestUnique("abba"));

        System.out.println("All " + checks + " checks passed.");
    }
}
