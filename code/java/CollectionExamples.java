import java.math.BigDecimal;
import java.util.*;
import java.util.stream.*;

/**
 * Checks behind the "tested" answers about collections.
 * Run: java CollectionExamples.java (Java 21+)
 */
public class CollectionExamples {

    static final class Key {                       // mutable on purpose: a bad map key
        int id;
        Key(int id) { this.id = id; }
        @Override public boolean equals(Object o) { return o instanceof Key k && k.id == id; }
        @Override public int hashCode() { return id; }
    }
    record Person(String name, String dept, int salary) { }

    interface Job { void run() throws Exception; }
    static String thrown(Job j) {
        try { j.run(); return "nothing"; } catch (Exception e) { return e.getClass().getSimpleName(); }
    }

    static <T> List<T> common(List<T> a, List<T> b) {
        Set<T> inB = new HashSet<>(b);
        return a.stream().filter(inB::contains).distinct().toList();
    }

    static int checks;
    static void check(String name, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(name + ": expected " + expected + " but got " + actual);
        checks++;
    }

    public static void main(String[] args) {
        Map<Key, String> map = new HashMap<>();
        Key key = new Key(1); map.put(key, "x"); key.id = 2;
        check("changed key is lost", null, map.get(key));
        check("but still inside", 1, map.size());

        check("TreeMap null key", "NullPointerException", thrown(() -> new TreeMap<String, String>().put(null, "x")));
        check("ConcurrentHashMap null value", "NullPointerException",
                thrown(() -> new java.util.concurrent.ConcurrentHashMap<String, String>().put("k", null)));
        check("List.of null", "NullPointerException", thrown(() -> List.of("a", null)));

        Map<String, Integer> count = new TreeMap<>();
        for (String w : "to be or not to be".split(" ")) count.merge(w, 1, Integer::sum);
        check("merge counts words", "{be=2, not=1, or=1, to=2}", count.toString());
        Map<String, List<String>> byDept = new HashMap<>();
        byDept.computeIfAbsent("IT", k -> new ArrayList<>()).add("Ann");
        byDept.computeIfAbsent("IT", k -> new ArrayList<>()).add("Bob");
        check("computeIfAbsent", List.of("Ann", "Bob"), byDept.get("IT"));

        check("remove first in a loop", "ConcurrentModificationException", thrown(() -> {
            List<String> l = new ArrayList<>(List.of("a", "b", "c")); for (String s : l) if (s.equals("a")) l.remove(s); }));
        List<String> seen = new ArrayList<>(), l = new ArrayList<>(List.of("a", "b", "c"));
        for (String s : l) { seen.add(s); if (s.equals("b")) l.remove(s); }
        check("second-to-last: no exception, but c was skipped", List.of("a", "b"), seen);

        List<Integer> nums = new ArrayList<>(List.of(3, 1, 2));
        nums.remove(1); check("remove by index", List.of(3, 2), nums);
        nums.remove(Integer.valueOf(3)); check("remove by value", List.of(2), nums);

        String[] arr = {"a", "b"}; List<String> view = Arrays.asList(arr);
        view.set(0, "z"); check("asList writes through", "z", arr[0]);
        check("asList cannot grow", "UnsupportedOperationException", thrown(() -> view.add("c")));
        check("List.of cannot change", "UnsupportedOperationException", thrown(() -> List.of(1).set(0, 2)));
        check("asList(int[]) has one item", 1, Arrays.asList(new int[]{1, 2, 3}).size());

        List<Person> people = new ArrayList<>(List.of(new Person("Bob", "IT", 5), new Person("Ann", "IT", 9), new Person("Cy", "HR", 1)));
        people.sort(Comparator.comparing(Person::dept).thenComparing(Person::salary, Comparator.reverseOrder())
                .thenComparing(Person::name, Comparator.nullsLast(Comparator.naturalOrder())));
        check("sort by two fields", List.of("Cy", "Ann", "Bob"), people.stream().map(Person::name).toList());
        check("subtraction overflows", true, Integer.MIN_VALUE - 1 > 0);

        List<BigDecimal> same = List.of(new BigDecimal("1.0"), new BigDecimal("1.00"));
        check("TreeSet uses compareTo", 1, new TreeSet<>(same).size());
        check("HashSet uses equals", 2, new HashSet<>(same).size());

        PriorityQueue<Integer> pq = new PriorityQueue<>(List.of(5, 1, 4, 2));
        check("poll is sorted", List.of(1, 2, 4, 5), Stream.generate(pq::poll).limit(4).toList());

        List<Integer> full = new ArrayList<>(List.of(1, 2, 3, 4)); full.subList(0, 2).clear();
        check("subList is a view", List.of(3, 4), full);
        check("floorKey", 10, new TreeMap<>(Map.of(10, "a", 20, "b")).floorKey(15));
        check("common items", List.of(2, 3), common(List.of(1, 2, 3), List.of(3, 2, 9)));
        check("last item, Java 21", 3, List.of(1, 2, 3).getLast());

        Stream<Integer> used = Stream.of(1); used.count();
        check("stream used twice", "IllegalStateException", thrown(used::count));
        check("partitioningBy keeps the empty side", 2, Stream.of(1, 3).collect(Collectors.partitioningBy(x -> x % 2 == 0)).size());
        check("takeWhile stops", List.of(1, 2), Stream.of(1, 2, 9, 1).takeWhile(x -> x < 5).toList());
        check("iterate with a limit", List.of(1, 2, 4, 8), Stream.iterate(1, x -> x < 10, x -> x * 2).toList());

        System.out.println("All " + checks + " checks passed.");
    }
}
