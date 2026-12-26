# What is covered

This site was built from a large folder of study notes. This page says how each source was used, so that you know its limits. Answers are written fresh, not copied.

"Questions" is an automatic count of the questions found, so it is approximate. Many appear in several sources and are answered once here.

## Question lists

I worked from the question titles in these lists, found automatically, so a few may have been missed. Repeated and out-of-date ones were merged or skipped.

| Source | Questions | Where it went | Left out |
|---|---|---|---|
| Questions from real interviews | 200 | All topic pages | Questions about one project |
| Core Java, Core Java 2, Java Basics | 110 | [Language basics](../topics/java-basics.md), [core Java](../topics/core-java.md) | – |
| Java interview list (about 2000) | 340 | Language basics, [JDBC and networking](../topics/jdbc-networking.md) | AWT, Swing, applets, RMI, CORBA |
| Collections, Java asked questions | 60 | [Collections](../topics/collections-concurrency.md), [coding problems](coding-problems.md) | – |
| Java 8 | 30 | [Java 8 and streams](../topics/java8-streams.md) | – |
| Two multithreading lists | 130 | [Multithreading](../topics/multithreading.md) | – |
| Three Spring lists | 140 | [Spring](../topics/spring.md), [REST APIs](../topics/rest-apis.md) | JSF, Struts, HibernateDaoSupport, XML set-up |
| Two Hibernate lists | 85 | [Hibernate](../topics/hibernate.md) | JMX, JNDI binding, `.hbm.xml` files |
| Microservices list | 15 | [Microservices](../topics/microservices-kafka.md) | – |
| Angular list | 275 | [Angular](../topics/angular.md) | View Engine, Bazel, schematics, zone details |
| Four servlet and JSP lists | 200 | [Servlets and JSP](../topics/servlets-jsp.md) | Applet plug-in, RowSet, thread-safe JSP directive |

## Notes and slides

These were used by heading or in part. Some details in them may be missing here.

| Source | How it was read |
|---|---|
| System design slides, PL/SQL cheat sheet | Mostly read |
| PL/SQL course slides | Scanned pages, read with text recognition |
| Multithreading course, microservices courses, design patterns and SOLID notes | Headings and samples |
| AWS notes, storage, database and network slides | Headings; answers written from general AWS knowledge |
| Docker, GitLab, GitHub Actions, Jenkins notes | Read in part |
| Serialization, language fundamentals, data structures | Headings and main points |
| 100+ Java programs | Titles only; [new programs](basic-programs.md) written on the same topics |
| Multithreading code, Spring code | Titles only; new samples written for threads, and Spring Batch is covered as a question |

## Not used

- **Books**: about 45, under copyright. See the [reading list](reading-list.md).
- **Practice exams**: often wrong, and not allowed to be shared.
- **Not on this site's subject**: Flutter, .NET, English vocabulary.

## What was tested

- The seven Java programs run on every change to this site: 184 checks.
- Every question has an "Example and explanation". About 580 of these examples run on every change, and their output is compared with the text: Java 25, Spring Boot 4.2, Hibernate 7.4 on H2, Tomcat 11, JavaScript in Node, and Git.
- The SQL examples run on H2 in Oracle mode, which is close to Oracle but not the same.
- 72 Angular examples were built and tested on version 22.3, but not on every change, and Hibernate behaviour marked *(tested)* on version 7.1 or 7.4. The Hibernate and JPA examples use the Jakarta Persistence 3.2 API and run on Hibernate 7.4 with Spring Boot 4.2.
- The Oracle scripts ran on Oracle Free 23ai.
- **Not** run: Kafka, Spring Cloud, React, TypeScript, JSP, PL/SQL examples in the question pages, Docker, Kubernetes, Jenkins and AWS samples, and every block that starts with "not run".
- The sample answers for behavioural questions are invented. Use your own stories.
