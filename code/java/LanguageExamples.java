import java.io.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Small programs behind the "tested" answers on the Java language basics page.
 * Run: java LanguageExamples.java (Java 21+)
 */
public class LanguageExamples {

    static class Parent {
        String name = "parent";
        static String who() { return "parent"; }
        String hello() { return "parent"; }
        Parent() { fromConstructor = hello(); }
        String fromConstructor;
    }
    static class Child extends Parent {
        String name = "child";
        String greeting = "child";
        static String who() { return "child"; }
        @Override String hello() { return greeting; }     // null while Parent's constructor runs
    }

    static String over(Object o) { return "Object"; }
    static String over(String s) { return "String"; }
    static String num(long x) { return "long"; }
    static String num(Integer x) { return "Integer"; }
    static String num(int... x) { return "varargs"; }

    static void change(StringBuilder sb) { sb.append("!"); sb = new StringBuilder("new"); }

    static class Account implements Serializable {
        private static final long serialVersionUID = 1L;
        static String bank = "A";
        String user = "ann";
        transient String password = "secret";
    }
    static class Broken implements Serializable {
        private static final long serialVersionUID = 1L;
        Object part = new Object();                        // Object is not Serializable
    }

    static byte[] write(Object o) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(o); }
        return bytes.toByteArray();
    }
    static Object read(byte[] b) throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(b))) { return in.readObject(); }
    }

    /** PECS: read from "extends", write to "super". */
    static <T> void copy(List<? extends T> from, List<? super T> to) { for (T t : from) to.add(t); }

    sealed interface Shape permits Circle, Square { }
    record Circle(double r) implements Shape { }
    record Square(double side) implements Shape { }
    static double area(Shape s) {
        return switch (s) {                                // no default needed: every case is covered
            case Circle c -> Math.PI * c.r() * c.r();
            case Square q -> q.side() * q.side();
        };
    }

    record Range(int low, int high) {
        Range { if (low > high) throw new IllegalArgumentException("low > high"); }
    }

    interface Job { void run() throws Exception; }
    static String thrown(Job j) {
        try { j.run(); return "nothing"; } catch (Exception e) { return e.getClass().getSimpleName(); }
    }

    static int checks;
    static void check(String name, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(name + ": expected " + expected + " but got " + actual);
        checks++;
    }

    public static void main(String[] args) throws Exception {
        check("octal", 8, 010);
        check("binary and hex", 0b1010, 0xA);
        check("narrowing", (byte) -126, (byte) 130);
        check("cast cuts", 2, (int) 2.99);
        check("emoji length", 2, "\uD83D\uDE00".length());
        int zero = 0;
        check("int / 0", "ArithmeticException", thrown(() -> System.out.println(1 / zero)));
        check("1.0 / 0", Double.POSITIVE_INFINITY, 1.0 / zero);
        check("0.0 / 0 is NaN", true, Double.isNaN(0.0 / zero));
        check("-7 % 3", -1, -7 % 3);
        check("floorMod", 2, Math.floorMod(-7, 3));
        check("~5", -6, ~5);
        check("37 negative", "11011011", Integer.toBinaryString(-37).substring(24));
        int i = 5; i = i++;
        check("i = i++", 5, i);
        Integer none = null;
        check("unboxing null", "NullPointerException", thrown(() -> { int x = none; }));
        String nothing = null;
        check("switch on null", "NullPointerException", thrown(() -> { switch (nothing) { case "a" -> { } default -> { } } }));

        Parent p = new Child();
        check("fields are not polymorphic", "parent", p.name);
        check("methods are", "child", p.hello());
        check("static methods are hidden", "parent child", Parent.who() + " " + Child.who());
        check("constructor saw an unset field", null, p.fromConstructor);
        check("null picks the most specific", "String", over(null));
        check("widening before boxing", "long", num(5));
        StringBuilder sb = new StringBuilder("hi"); change(sb);
        check("pass by value", "hi!", sb.toString());

        check("erasure", true, new ArrayList<String>().getClass() == new ArrayList<Integer>().getClass());
        Object[] arr = new String[1];
        check("arrays fail late", "ArrayStoreException", thrown(() -> arr[0] = 1));
        List<Object> target = new ArrayList<>(); copy(List.of(1, 2), target);
        check("PECS", List.of(1, 2), target);

        byte[] saved = write(new Account());
        Account.bank = "B";
        Account back = (Account) read(saved);
        check("normal field kept", "ann", back.user);
        check("transient field lost", null, back.password);
        check("static is not in the data", "B", Account.bank);
        check("not serializable", "NotSerializableException", thrown(() -> write(new Broken())));

        check("sealed switch", 9.0, area(new Square(3)));
        check("record equality", new Range(1, 2), new Range(1, 2));
        check("record check", "IllegalArgumentException", thrown(() -> new Range(3, 1)));
        Pattern user = Pattern.compile("^[a-z][a-z0-9_]{2,14}$");
        check("regex ok", true, user.matcher("ann_01").matches());
        check("regex too short", false, user.matcher("an").matches());
        check("try-with-resources closes in reverse", "ba", closeOrder());

        System.out.println("All " + checks + " checks passed.");
    }

    static String closeOrder() {
        StringBuilder log = new StringBuilder();
        try (Closeable a = () -> log.append('a'); Closeable b = () -> log.append('b')) { log.append(""); }
        catch (IOException e) { throw new UncheckedIOException(e); }
        return log.toString();
    }
}
