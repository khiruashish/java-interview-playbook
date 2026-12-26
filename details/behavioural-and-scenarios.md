### Introduce yourself (90 seconds)
> "I am a Java full-stack developer with six years of experience, mostly in payments. At the moment I work in a team of five on a service that handles about 40,000 card payments a day, with Spring Boot, Kafka and Angular. I am responsible for the refund part, from the database to the screen. Last year our refund page took eight seconds to load. I found that it ran one query per line, changed that, and it now loads in under a second. Support calls about it have stopped. I like finding out why something is slow or breaks, and your team's work on high load is what interested me in this role."

This is an example. The numbers and the project are invented, so put your own in. Look at the order: who I am, what I do now, one proof, why here. It has one story with a before and an after, and the interviewer will ask about it, so choose one you know in every detail. Leave out school, family and a list of twenty tools. Practise it aloud with a clock, and learn the order, not the words.

### How do you handle a critical production issue?
> **Situation:** "On a Friday evening, payments began to fail for about a third of our customers."
> **Task:** "I was on call, so it was mine to get it working again."
> **Action:** "I told the support team within five minutes. The errors had begun ten minutes after a release, so I rolled back first, without knowing the cause. After that I compared the two versions and found a new HTTP client without a timeout. One slow bank had used up all our threads."
> **Result:** "We were back after 22 minutes. We added timeouts to all clients, a test for a slow partner, and an alert on busy threads. It has not come back."

An invented example that shows the pattern. The strongest sentence in it is "I rolled back first, without knowing the cause": customers come before curiosity. Say "I" for what you did and "we" for the team. Do not blame a colleague, not even in passing. Follow-up questions you should expect: "Why did the tests not find it?" and "What would you do differently?"

### You cannot fix it within the agreed time. What do you tell the client?
> "Good afternoon. The export will not be ready at 4 p.m. as agreed. **What is affected:** only the monthly export; payments and reports work normally. **What we know:** the file is created, but rows with special characters are missing. **For now:** we can send you today's file by hand within the hour. **Next:** I expect a fix between tomorrow noon and the evening, and I will write to you at 10 a.m. in any case, even if there is nothing new."

Four parts: what, why, what now, when next. The message goes out **before** 4 p.m., because bad news that comes late is two pieces of bad news. "In any case" matters: silence makes people more nervous than a delay. Do not promise a time you only hope for. Do not explain Kafka to someone who wants to know when the file comes. Tell your own manager first, so that the client's call does not surprise them.

### It happens only rarely in production. How do you find it?
```java
int lost = 0;
for (int round = 0; round < 200 && lost == 0; round++) {                      // once is luck, 200 rounds are a test
    var unsafe = new int[1]; var start = new CountDownLatch(1);
    try (var pool = Executors.newFixedThreadPool(8)) { for (int t = 0; t < 8; t++) pool.submit(() -> { start.await(); for (int i = 0; i < 10_000; i++) unsafe[0]++; return null; }); start.countDown(); }
    lost = 80_000 - unsafe[0];
}
System.out.println(lost > 0 ? "reproduced" : "not yet"); // prints reproduced
```
Once you have a suspicion, make the rare case frequent: many threads, many rounds, slow answers on purpose. Before that comes the work of a detective. Write down the last ten cases and look for what they share: always around midnight (time zone, batch job)? only one server (old version)? only customers with many orders? Then add a log line at exactly that place and wait. Say openly that you may not find it at the first try, but that every case leaves you with more information than the last.

### The application hangs. What do you check?
```java
var a = new ReentrantLock(); var b = new ReentrantLock(); var both = new CyclicBarrier(2);
for (var pair : List.of(List.of(a, b), List.of(b, a))) {
    Thread.ofPlatform().daemon().start(() -> { pair.get(0).lock(); try { both.await(); } catch (Exception e) { } pair.get(1).lock(); });
}
var bean = java.lang.management.ManagementFactory.getThreadMXBean(); long[] stuck = null;
for (int i = 0; i < 200 && stuck == null; i++) { Thread.sleep(10); stuck = bean.findDeadlockedThreads(); }
System.out.println("deadlocked threads: " + stuck.length); // prints deadlocked threads: 2
```
Here the program found its own deadlock; `jcmd <pid> Thread.print` writes the same thing at the end of its output. In practice, a real deadlock is rare. More often you see 200 threads with the same line, `HikariPool.getConnection`: all are waiting for a database connection, and one slow query holds them. Take the dumps **before** you restart, since afterwards the proof is gone. Low CPU means waiting; high CPU means a loop or the garbage collector.

### How do you check your code before release?
```java
static int discount(int cents, int percent) {
    if (percent < 0 || percent > 100) throw new IllegalArgumentException("percent " + percent);
    return cents - Math.toIntExact((long) cents * percent / 100);
}
void main() {
    System.out.println(discount(1000, 10) + " " + discount(1000, 0) + " " + discount(1000, 100) + " " + discount(999, 50));   // prints 900 1000 0 500
    System.out.println(discount(2_000_000_000, 50));                                                                          // prints 1000000000
    try { discount(1000, 101); } catch (IllegalArgumentException e) { System.out.println(e.getMessage()); }                  // prints percent 101
}
```
It shows what "I test my code" should mean: not only the normal case, but the edges (0, 100), rounding, very large values and wrong input. Then describe the whole way: "I read my own diff first, as if somebody else had written it, and find half of the mistakes there. Then come the pipeline, the review, the test system, and after the release I watch the dashboard for half an hour. I also know beforehand how I would go back."

### Agile ceremonies?
> "In our stand-up we do not report to the manager; we look at the board from right to left and ask what stops each ticket from being finished. In one retrospective we saw that reviews waited two days on average. We agreed to look at open reviews before starting anything new, and after a month it was half a day."

An invented example. The interviewer knows the definitions; what they want to hear is whether you have lived with them, so tell one thing that changed because of a retrospective. If asked about estimates: points compare tasks with each other ("this is about twice as much as that one"), and they are of no use for comparing two teams. If your company does it badly, you may say so politely, along with what you would try.
