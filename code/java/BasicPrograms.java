import java.math.BigInteger;
import java.util.*;
import java.util.stream.*;

/**
 * Short programs from first-round interviews and written tests.
 * Run: java BasicPrograms.java (Java 17+)
 */
public class BasicPrograms {

    // ---------- Numbers ----------

    static boolean isPrime(int n) {
        if (n < 2) return false;
        for (int i = 2; (long) i * i <= n; i++) if (n % i == 0) return false;   // up to the square root is enough
        return true;
    }

    /** All primes up to n: sieve of Eratosthenes. */
    static List<Integer> primes(int n) {
        boolean[] crossed = new boolean[n + 1];
        List<Integer> out = new ArrayList<>();
        for (int i = 2; i <= n; i++) {
            if (crossed[i]) continue;
            out.add(i);
            for (long j = (long) i * i; j <= n; j += i) crossed[(int) j] = true;
        }
        return out;
    }

    /** BigInteger, because 21! no longer fits in a long. */
    static BigInteger factorial(int n) {
        BigInteger result = BigInteger.ONE;
        for (int i = 2; i <= n; i++) result = result.multiply(BigInteger.valueOf(i));
        return result;
    }

    static List<Integer> fibonacci(int count) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0, a = 0, b = 1; i < count; i++) { out.add(a); int next = a + b; a = b; b = next; }
        return out;
    }

    static int gcd(int a, int b) { return b == 0 ? a : gcd(b, a % b); }

    static int reverseDigits(int n) {
        int out = 0;
        for (; n != 0; n /= 10) out = out * 10 + n % 10;
        return out;
    }

    /** 153 = 1³ + 5³ + 3³ */
    static boolean isArmstrong(int n) {
        int digits = String.valueOf(n).length(), sum = 0;
        for (int x = n; x > 0; x /= 10) sum += (int) Math.round(Math.pow(x % 10, digits));
        return sum == n;
    }

    static String toBinary(int n) {
        if (n == 0) return "0";
        StringBuilder sb = new StringBuilder();
        for (; n > 0; n /= 2) sb.append(n % 2);
        return sb.reverse().toString();
    }

    static List<String> fizzBuzz(int n) {
        return IntStream.rangeClosed(1, n)
                .mapToObj(i -> i % 15 == 0 ? "FizzBuzz" : i % 3 == 0 ? "Fizz" : i % 5 == 0 ? "Buzz" : "" + i).toList();
    }

    // ---------- Strings ----------

    static String reverse(String s) {
        char[] c = s.toCharArray();
        for (int i = 0, j = c.length - 1; i < j; i++, j--) { char t = c[i]; c[i] = c[j]; c[j] = t; }
        return new String(c);
    }

    static String reverseWords(String s) {
        List<String> words = new ArrayList<>(List.of(s.trim().split("\\s+")));
        Collections.reverse(words);
        return String.join(" ", words);
    }

    static int occurrences(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) n++;
        return n;
    }

    static List<String> substrings(String s) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < s.length(); i++) for (int j = i + 1; j <= s.length(); j++) out.add(s.substring(i, j));
        return out;
    }

    static String digitsOnly(String s) { return s.replaceAll("\\D", ""); }

    /** aaabb -> a3b2 */
    static String compress(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0, j; i < s.length(); i = j) {
            for (j = i; j < s.length() && s.charAt(j) == s.charAt(i); ) j++;
            sb.append(s.charAt(i)).append(j - i);
        }
        return sb.toString();
    }

    static List<String> permutations(String s) {
        if (s.length() < 2) return List.of(s);
        Set<String> out = new TreeSet<>();
        for (int i = 0; i < s.length(); i++)
            for (String rest : permutations(s.substring(0, i) + s.substring(i + 1))) out.add(s.charAt(i) + rest);
        return List.copyOf(out);
    }

    // ---------- Arrays and matrices ----------

    static int[][] transpose(int[][] m) {
        int[][] t = new int[m[0].length][m.length];
        for (int r = 0; r < m.length; r++) for (int c = 0; c < m[0].length; c++) t[c][r] = m[r][c];
        return t;
    }

    static int[][] multiply(int[][] a, int[][] b) {
        int[][] out = new int[a.length][b[0].length];
        for (int r = 0; r < a.length; r++)
            for (int c = 0; c < b[0].length; c++)
                for (int k = 0; k < b.length; k++) out[r][c] += a[r][k] * b[k][c];
        return out;
    }

    static int[] bubbleSort(int[] input) {
        int[] a = input.clone();
        boolean swapped = true;
        for (int end = a.length - 1; swapped; end--) {              // stop as soon as a pass changes nothing
            swapped = false;
            for (int i = 0; i < end; i++)
                if (a[i] > a[i + 1]) { int t = a[i]; a[i] = a[i + 1]; a[i + 1] = t; swapped = true; }
        }
        return a;
    }

    static int[] rotateRight(int[] a, int k) {
        int[] out = new int[a.length];
        for (int i = 0; i < a.length; i++) out[(i + k) % a.length] = a[i];
        return out;
    }

    static int[] zerosToEnd(int[] input) {
        int[] out = new int[input.length]; int i = 0;
        for (int x : input) if (x != 0) out[i++] = x;
        return out;
    }

    /** Largest sum of neighbours: Kadane's algorithm. */
    static int maxSubarray(int[] a) {
        int best = a[0], here = a[0];
        for (int i = 1; i < a.length; i++) { here = Math.max(a[i], here + a[i]); best = Math.max(best, here); }
        return best;
    }

    // ---------- Patterns ----------

    static String pyramid(int rows) {
        return IntStream.rangeClosed(1, rows).mapToObj(i -> " ".repeat(rows - i) + "*".repeat(2 * i - 1)).collect(Collectors.joining("\n"));
    }

    static String floyd(int rows) {
        StringBuilder sb = new StringBuilder();
        for (int r = 1, n = 1; r <= rows; r++) {
            for (int c = 1; c <= r; c++) sb.append(n++).append(c < r ? " " : "");
            if (r < rows) sb.append('\n');
        }
        return sb.toString();
    }

    static int checks;
    static void check(String name, Object expected, Object actual) {
        if (!Objects.deepEquals(expected, actual)) throw new AssertionError(name + ": expected " + expected + " but got " + actual);
        checks++;
    }

    public static void main(String[] args) {
        check("prime", true, isPrime(97));
        check("not prime", false, isPrime(91));
        check("largest int is prime", true, isPrime(Integer.MAX_VALUE));
        check("sieve", List.of(2, 3, 5, 7, 11, 13, 17, 19), primes(20));
        check("25!", "15511210043330985984000000", factorial(25).toString());
        check("fibonacci", List.of(0, 1, 1, 2, 3, 5, 8), fibonacci(7));
        check("gcd", 6, gcd(54, 24));
        check("reverse digits", -321, reverseDigits(-123));
        check("armstrong", true, isArmstrong(153));
        check("not armstrong", false, isArmstrong(154));
        check("binary", Integer.toBinaryString(37), toBinary(37));
        check("fizzbuzz", "FizzBuzz", fizzBuzz(15).get(14));
        check("reverse", "avaj", reverse("java"));
        check("reverse words", "world hello", reverseWords("  hello   world "));
        check("occurrences", 2, occurrences("java and javascript", "java"));
        check("substrings", List.of("a", "ab", "abc", "b", "bc", "c"), substrings("abc"));
        check("digits", "123", digitsOnly("a1b2-3"));
        check("compress", "a3b2c1", compress("aaabbc"));
        check("permutations", List.of("aab", "aba", "baa"), permutations("aab"));
        check("transpose", new int[][]{{1, 4}, {2, 5}, {3, 6}}, transpose(new int[][]{{1, 2, 3}, {4, 5, 6}}));
        check("multiply", new int[][]{{19, 22}, {43, 50}}, multiply(new int[][]{{1, 2}, {3, 4}}, new int[][]{{5, 6}, {7, 8}}));
        check("bubble sort", new int[]{1, 2, 5, 9}, bubbleSort(new int[]{5, 1, 9, 2}));
        check("rotate", new int[]{4, 5, 1, 2, 3}, rotateRight(new int[]{1, 2, 3, 4, 5}, 2));
        check("zeros to end", new int[]{1, 3, 0, 0}, zerosToEnd(new int[]{0, 1, 0, 3}));
        check("max subarray", 6, maxSubarray(new int[]{-2, 1, -3, 4, -1, 2, 1, -5, 4}));
        check("max subarray, all negative", -1, maxSubarray(new int[]{-3, -1, -2}));
        check("pyramid", "  *\n ***\n*****", pyramid(3));
        check("floyd", "1\n2 3\n4 5 6", floyd(3));
        System.out.println("All " + checks + " checks passed.");
    }
}
