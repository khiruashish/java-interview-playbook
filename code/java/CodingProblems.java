import java.time.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;

/**
 * Coding questions from the interview question bank, solved and self-checking.
 * Run with Java 17 or newer:  java CodingProblems.java
 */
public class CodingProblems {

    record Employee(int id, String name, String dept, double salary, int age) {}
    record Student(String name, Double percentage) {}
    record Item(String name, int qty) {}
    record Order(int id, double amount, Instant placedAt) {}

    static final List<Employee> EMPS = List.of(
            new Employee(1, "Asha", "IT", 50_000, 45), new Employee(2, "Ravi", "IT", 40_000, 30),
            new Employee(3, "Meena", "HR", 35_000, 41), new Employee(4, "Tom", "HR", 10_000, 52),
            new Employee(5, "Li", "Ops", 60_000, 60));

    // ---------- Strings ----------

    /** Count each character, keeping first-seen order. O(n). */
    static Map<Character, Long> charCount(String s) {
        return s.chars().mapToObj(c -> (char) c)
                .collect(Collectors.groupingBy(Function.identity(), LinkedHashMap::new, Collectors.counting()));
    }

    /** First non-repeated character. LinkedHashMap matters: a HashMap would lose the order. */
    static Optional<Character> firstUnique(String s) {
        return charCount(s).entrySet().stream().filter(e -> e.getValue() == 1).map(Map.Entry::getKey).findFirst();
    }

    /** Anagram = permutation. Counting is O(n); sorting both strings is O(n log n). */
    static boolean isAnagram(String a, String b) {
        return a.length() == b.length() && charCount(a).equals(charCount(b));
    }

    static boolean isPalindrome(String s) {
        for (int i = 0, j = s.length() - 1; i < j; i++, j--) if (s.charAt(i) != s.charAt(j)) return false;
        return true;
    }

    /** Words that occur more than once, ignoring punctuation. */
    static Map<String, Long> repeatedWords(String s) {
        Map<String, Long> counts = Arrays.stream(s.split("\\W+")).filter(w -> !w.isEmpty())
                .collect(Collectors.groupingBy(Function.identity(), LinkedHashMap::new, Collectors.counting()));
        counts.values().removeIf(n -> n < 2);
        return counts;
    }

    static int romanToInt(String s) {
        Map<Character, Integer> v = Map.of('I', 1, 'V', 5, 'X', 10, 'L', 50, 'C', 100, 'D', 500, 'M', 1000);
        int sum = 0;
        for (int i = 0; i < s.length(); i++) {
            int cur = v.get(s.charAt(i));
            sum += (i + 1 < s.length() && cur < v.get(s.charAt(i + 1))) ? -cur : cur;
        }
        return sum;
    }

    static String intToRoman(int n) {
        int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] symbols = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.length; i++) while (n >= values[i]) { sb.append(symbols[i]); n -= values[i]; }
        return sb.toString();
    }

    // ---------- Arrays and numbers ----------

    /** Second largest DISTINCT value. */
    static OptionalInt secondLargest(int[] a) {
        return Arrays.stream(a).boxed().distinct().sorted(Comparator.reverseOrder())
                .skip(1).mapToInt(Integer::intValue).findFirst();
    }

    static Set<Integer> duplicates(List<Integer> list) {
        Set<Integer> seen = new HashSet<>(), dup = new LinkedHashSet<>();
        for (Integer n : list) if (!seen.add(n)) dup.add(n);
        return dup;
    }

    /**
     * Leaders: greater than everything to their right. Scan from the right, O(n).
     * The version in Java_Asked_Questions printed 17,5,5,2 for this input; the answer is 17,5,2.
     */
    static List<Integer> leaders(int[] a) {
        Deque<Integer> out = new ArrayDeque<>();
        int max = Integer.MIN_VALUE;
        for (int i = a.length - 1; i >= 0; i--)
            if (i == a.length - 1 || a[i] > max) { max = a[i]; out.addFirst(a[i]); }
        return new ArrayList<>(out);
    }

    /** One missing and one repeated number in 1..n, no collections. Uses sum and sum of squares. */
    static int[] missingAndRepeated(int[] a) {
        long n = a.length, diff = 0, sqDiff = 0;                 // diff = missing - repeated
        for (int i = 0; i < n; i++) {
            diff += (i + 1) - a[i];
            sqDiff += (long) (i + 1) * (i + 1) - (long) a[i] * a[i];
        }
        long sum = sqDiff / diff;                                // missing + repeated
        return new int[]{(int) ((sum + diff) / 2), (int) ((sum - diff) / 2)};
    }

    /** Unique pairs that add up to k. O(n). */
    static List<List<Integer>> pairsWithSum(int[] a, int k) {
        Set<Integer> seen = new HashSet<>();
        Set<List<Integer>> out = new LinkedHashSet<>();
        for (int x : a) {
            if (seen.contains(k - x)) out.add(List.of(Math.min(x, k - x), Math.max(x, k - x)));
            seen.add(x);
        }
        return new ArrayList<>(out);
    }

    /** Unique triplets that add up to 0. Sort, then two pointers: O(n^2). */
    static List<List<Integer>> zeroTriplets(int[] input) {
        int[] a = input.clone();
        Arrays.sort(a);
        List<List<Integer>> out = new ArrayList<>();
        for (int i = 0; i < a.length - 2; i++) {
            if (i > 0 && a[i] == a[i - 1]) continue;
            for (int l = i + 1, r = a.length - 1; l < r; ) {
                int s = a[i] + a[l] + a[r];
                if (s < 0) l++;
                else if (s > 0) r--;
                else {
                    out.add(List.of(a[i], a[l], a[r]));
                    while (l < r && a[l] == a[l + 1]) l++;
                    while (l < r && a[r] == a[r - 1]) r--;
                    l++; r--;
                }
            }
        }
        return out;
    }

    /** Merge two sorted arrays. O(n + m). */
    static int[] mergeSorted(int[] a, int[] b) {
        int[] out = new int[a.length + b.length];
        for (int i = 0, j = 0, k = 0; k < out.length; k++)
            out[k] = j == b.length || (i < a.length && a[i] <= b[j]) ? a[i++] : b[j++];
        return out;
    }

    /** Evens left, odds right, in place. O(n) time, O(1) space, order not kept. */
    static void evensLeft(int[] a) {
        for (int l = 0, r = a.length - 1; l < r; ) {
            if (a[l] % 2 == 0) l++;
            else if (a[r] % 2 != 0) r--;
            else { int t = a[l]; a[l] = a[r]; a[r] = t; }
        }
    }

    static int binarySearch(int[] a, int key) {
        for (int lo = 0, hi = a.length - 1; lo <= hi; ) {
            int mid = (lo + hi) >>> 1;                           // (lo + hi) / 2 can overflow
            if (a[mid] == key) return mid;
            if (a[mid] < key) lo = mid + 1; else hi = mid - 1;
        }
        return -1;
    }

    static int nearest(int[] a, int target) {
        return Arrays.stream(a).boxed()
                .min(Comparator.comparingLong((Integer x) -> Math.abs((long) x - target))).orElseThrow();
    }

    // ---------- Streams on objects ----------

    /** Names per department, salary above 30,000. */
    static Map<String, List<String>> namesByDept(List<Employee> e) {
        return e.stream().filter(x -> x.salary() > 30_000).collect(Collectors.groupingBy(
                Employee::dept, TreeMap::new, Collectors.mapping(Employee::name, Collectors.toList())));
    }

    /** Highest-paid employee per department. toMap with a merge function avoids nested Optionals. */
    static Map<String, Employee> topPaid(List<Employee> e) {
        return e.stream().collect(Collectors.toMap(Employee::dept, Function.identity(),
                BinaryOperator.maxBy(Comparator.comparingDouble(Employee::salary)), TreeMap::new));
    }

    static Map<String, Integer> quantityByItem(List<Item> items) {
        return items.stream().collect(Collectors.groupingBy(Item::name, TreeMap::new, Collectors.summingInt(Item::qty)));
    }

    /** Students above 50%, name in upper case. Survives null students, names and percentages. */
    static List<String> passed(List<Student> s) {
        return s.stream().filter(Objects::nonNull)
                .filter(x -> x.name() != null && x.percentage() != null && x.percentage() > 50)
                .map(x -> x.name().toUpperCase(Locale.ROOT)).toList();
    }

    static <K, V extends Comparable<V>> LinkedHashMap<K, V> sortByValue(Map<K, V> m) {
        return m.entrySet().stream().sorted(Map.Entry.comparingByValue())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
    }

    /** Orders from the last 24 hours, largest first. Pass a Clock so the method can be tested. */
    static List<Order> recentOrders(List<Order> orders, Clock clock) {
        Instant from = clock.instant().minus(Duration.ofHours(24));
        return orders.stream().filter(o -> !o.placedAt().isBefore(from))
                .sorted(Comparator.comparingDouble(Order::amount).reversed()).toList();
    }

    // ---------- Class design ----------

    /** Lazy, thread-safe singleton (holder idiom). An enum also resists reflection and serialization. */
    static final class Config {
        private Config() {}
        private static final class Holder { static final Config INSTANCE = new Config(); }
        static Config get() { return Holder.INSTANCE; }
    }

    /** Immutable: final class, final fields, defensive copy in; List.copyOf is safe to hand out. */
    static final class Team {
        private final String name;
        private final List<String> members;
        Team(String name, List<String> members) { this.name = name; this.members = List.copyOf(members); }
        String name() { return name; }
        List<String> members() { return members; }
    }

    /** LRU cache: a LinkedHashMap in access order. Not thread-safe. */
    static final class Lru<K, V> extends LinkedHashMap<K, V> {
        private final int max;
        Lru(int max) { super(16, 0.75f, true); this.max = max; }
        @Override protected boolean removeEldestEntry(Map.Entry<K, V> e) { return size() > max; }
    }

    // ---------- Checks ----------

    static int checks = 0;

    static void check(String what, Object expected, Object actual) {
        if (!Objects.equals(expected, actual))
            throw new AssertionError(what + ": expected " + expected + " but got " + actual);
        checks++;
        System.out.printf("ok  %-34s %s%n", what, actual);
    }

    static List<Integer> list(int... a) { return Arrays.stream(a).boxed().toList(); }

    public static void main(String[] args) {
        check("char count", "{a=3, b=3, c=1, d=1, e=1, f=1}", charCount("ababcdefab").toString());
        check("first unique char", Optional.of('w'), firstUnique("swiss"));
        check("anagram", true, isAnagram("listen", "silent"));
        check("not an anagram", false, isAnagram("aab", "abb"));
        check("palindrome", true, isPalindrome("madam"));
        check("repeated words", "{How=2, are=2, you=2}", repeatedWords("How are you? How are you doing?").toString());
        check("reverse", "elppA", new StringBuilder("Apple").reverse().toString());
        check("roman to int", 1904, romanToInt("MCMIV"));
        check("int to roman", "MCMIV", intToRoman(1904));

        check("second largest", OptionalInt.of(8), secondLargest(new int[]{9, 9, 8, 1}));
        check("duplicates", Set.of(22, 11), duplicates(List.of(11, 22, 32, 9, 22, 8, 33, 11)));
        // The old removeDuplicate() used 0 as a "deleted" marker, so a real 0 vanished.
        check("distinct keeps zero", List.of(0, 1, 2), Stream.of(0, 1, 0, 2, 1).distinct().toList());
        check("leaders", List.of(17, 5, 2), leaders(new int[]{16, 17, 4, 3, 5, 2}));
        check("missing, repeated", List.of(4, 2), list(missingAndRepeated(new int[]{1, 2, 3, 2, 5})));
        check("pairs with sum 7", List.of(List.of(3, 4), List.of(2, 5)), pairsWithSum(new int[]{3, 4, 5, 2, 4}, 7));
        check("triplets with sum 0", 5, zeroTriplets(new int[]{-2, -1, 0, -3, 2, 1, 3}).size());
        check("merge sorted", List.of(1, 2, 3, 4, 5, 6, 9, 10), list(mergeSorted(new int[]{1, 4, 5, 6}, new int[]{2, 3, 9, 10})));
        int[] mixed = {1, 6, 8, 9, 2, 4, 5};
        evensLeft(mixed);
        check("evens left", List.of(true, true, true, true, false, false, false),
                Arrays.stream(mixed).mapToObj(x -> x % 2 == 0).toList());
        check("binary search", 3, binarySearch(new int[]{1, 3, 5, 7, 9}, 7));
        check("nearest to 6", 7, nearest(new int[]{1, 12, 7, 3}, 6));
        check("sum of squares over 100", 265, Stream.of(5, 11, 12, 10).mapToInt(x -> x * x).filter(x -> x > 100).sum());
        check("odd/even split", "{false=[1, 3], true=[2, 4]}",
                Stream.of(1, 2, 3, 4).collect(Collectors.partitioningBy(x -> x % 2 == 0)).toString());
        check("fibonacci", List.of(0, 1, 1, 2, 3, 5, 8, 13, 21, 34),
                Stream.iterate(new int[]{0, 1}, t -> new int[]{t[1], t[0] + t[1]}).limit(10).map(t -> t[0]).toList());

        check("names by department", "{HR=[Meena], IT=[Asha, Ravi], Ops=[Li]}", namesByDept(EMPS).toString());
        check("top paid in IT", "Asha", topPaid(EMPS).get("IT").name());
        check("headcount by department", Map.of("IT", 2L, "HR", 2L, "Ops", 1L),
                EMPS.stream().collect(Collectors.groupingBy(Employee::dept, Collectors.counting())));
        check("age > 40, name longer than 3", "{41=[Meena], 45=[Asha]}",
                EMPS.stream().filter(e -> e.age() > 40 && e.name().length() > 3).collect(Collectors.groupingBy(
                        Employee::age, TreeMap::new, Collectors.mapping(Employee::name, Collectors.toList()))).toString());
        check("quantity by item", "{apple=40, banana=30, orange=10}", quantityByItem(List.of(new Item("apple", 10),
                new Item("banana", 20), new Item("orange", 10), new Item("apple", 30), new Item("banana", 10))).toString());
        check("passed, null-safe", List.of("ASHA"),
                passed(Arrays.asList(new Student("Asha", 80.0), new Student("Tom", 40.0), new Student("X", null), null)));
        check("flatten", List.of(1, 2, 3, 4), Stream.of(List.of(1, 2), List.of(3, 4)).flatMap(List::stream).toList());
        check("longest string", Optional.of("banana"),
                Stream.of("fig", "banana", "kiwi").max(Comparator.comparingInt(String::length)));
        check("list to map, duplicate keys", Map.of(1, "a", 2, "c"),
                Stream.of(Map.entry(1, "a"), Map.entry(1, "b"), Map.entry(2, "c"))
                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (first, second) -> first)));
        check("sort map by value", "{b=1, c=2, a=3}", sortByValue(Map.of("a", 3, "b", 1, "c", 2)).toString());

        Clock clock = Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneOffset.UTC);
        check("orders in last 24h", List.of(3, 1), recentOrders(List.of(
                new Order(1, 50, Instant.parse("2026-01-15T09:00:00Z")),
                new Order(2, 99, Instant.parse("2026-01-13T09:00:00Z")),
                new Order(3, 70, Instant.parse("2026-01-14T12:00:00Z"))), clock).stream().map(Order::id).toList());
        check("two weeks back", LocalDate.of(2026, 1, 1), LocalDate.now(clock).minusWeeks(2));

        check("singleton", true, Config.get() == Config.get());
        List<String> source = new ArrayList<>(List.of("Asha"));
        Team team = new Team("Core", source);
        source.add("Mallory");
        check("immutable class", List.of("Asha"), team.members());
        Lru<String, Integer> lru = new Lru<>(2);
        lru.put("a", 1); lru.put("b", 2); lru.get("a"); lru.put("c", 3);
        check("LRU evicts b", Set.of("a", "c"), lru.keySet());

        System.out.println("\nAll " + checks + " checks passed.");
    }
}
