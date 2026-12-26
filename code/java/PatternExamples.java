import java.util.*;
import java.util.function.*;

/**
 * Small versions of the design patterns asked most often.
 * Run: java PatternExamples.java (Java 17+)
 */
public class PatternExamples {

    // ---------- Builder ----------

    static final class Email {
        final String to, subject; final List<String> cc;
        private Email(Builder b) { to = b.to; subject = b.subject; cc = List.copyOf(b.cc); }
        static Builder to(String address) { return new Builder(address); }
        static final class Builder {
            private final String to; private String subject = "(no subject)"; private final List<String> cc = new ArrayList<>();
            private Builder(String to) { this.to = to; }
            Builder subject(String s) { subject = s; return this; }
            Builder cc(String address) { cc.add(address); return this; }
            Email build() {
                if (!to.contains("@")) throw new IllegalStateException("bad address: " + to);
                return new Email(this);
            }
        }
    }

    // ---------- Strategy: a map replaces the if chain ----------

    static final Map<String, IntUnaryOperator> FEES = Map.of(
            "CARD", cents -> cents * 2 / 100,
            "BANK", cents -> 25,
            "CASH", cents -> 0);
    static int fee(String method, int cents) {
        IntUnaryOperator rule = FEES.get(method);
        if (rule == null) throw new IllegalArgumentException("unknown method: " + method);
        return rule.applyAsInt(cents);
    }

    // ---------- Observer ----------

    static final class Topic<T> {
        private final List<Consumer<? super T>> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();
        /** Returns a handle that removes the listener again; forgetting this is a classic memory leak. */
        Runnable subscribe(Consumer<? super T> l) { listeners.add(l); return () -> listeners.remove(l); }
        void publish(T event) { listeners.forEach(l -> l.accept(event)); }
    }

    // ---------- Decorator ----------

    interface PriceSource { int price(String item); }
    static final class CachedPrices implements PriceSource {
        private final PriceSource inner; private final Map<String, Integer> cache = new HashMap<>();
        CachedPrices(PriceSource inner) { this.inner = inner; }
        @Override public int price(String item) { return cache.computeIfAbsent(item, inner::price); }
    }

    // ---------- State ----------

    enum OrderState {
        NEW, PAID, SHIPPED;
        private static final Map<OrderState, Set<OrderState>> NEXT = Map.of(NEW, Set.of(PAID), PAID, Set.of(SHIPPED), SHIPPED, Set.of());
        OrderState moveTo(OrderState next) {
            if (!NEXT.get(this).contains(next)) throw new IllegalStateException(this + " -> " + next);
            return next;
        }
    }

    // ---------- Chain of responsibility ----------

    static Optional<String> firstError(String password, List<Function<String, Optional<String>>> rules) {
        return rules.stream().map(r -> r.apply(password)).flatMap(Optional::stream).findFirst();
    }
    static Function<String, Optional<String>> rule(Predicate<String> ok, String message) {
        return s -> ok.test(s) ? Optional.empty() : Optional.of(message);
    }

    static int checks;
    static void check(String name, Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(name + ": expected " + expected + " but got " + actual);
        checks++;
    }
    static boolean fails(Runnable r) { try { r.run(); return false; } catch (RuntimeException e) { return true; } }

    public static void main(String[] args) {
        Email mail = Email.to("ann@example.com").cc("bob@example.com").build();
        check("builder default", "(no subject)", mail.subject);
        check("builder list", List.of("bob@example.com"), mail.cc);
        check("builder validates", true, fails(() -> Email.to("nobody").build()));

        check("card fee", 20, fee("CARD", 1000));
        check("unknown strategy", true, fails(() -> fee("GOLD", 1)));

        List<String> got = new ArrayList<>(); Topic<String> topic = new Topic<>();
        Runnable stop = topic.subscribe(got::add);
        topic.publish("one"); stop.run(); topic.publish("two");
        check("observer stops", List.of("one"), got);

        int[] calls = {0};
        PriceSource prices = new CachedPrices(item -> { calls[0]++; return item.length(); });
        prices.price("book"); prices.price("book");
        check("decorator caches", 1, calls[0]);

        check("state", OrderState.SHIPPED, OrderState.NEW.moveTo(OrderState.PAID).moveTo(OrderState.SHIPPED));
        check("state forbids a jump", true, fails(() -> OrderState.NEW.moveTo(OrderState.SHIPPED)));

        var rules = List.of(rule(s -> s.length() >= 8, "too short"), rule(s -> s.matches(".*\\d.*"), "needs a digit"));
        check("chain, first error", Optional.of("too short"), firstError("abc", rules));
        check("chain, second rule", Optional.of("needs a digit"), firstError("abcdefgh", rules));
        check("chain passes", Optional.empty(), firstError("abcdefg1", rules));
        System.out.println("All " + checks + " checks passed.");
    }
}
